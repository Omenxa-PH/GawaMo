"use client";

import { useState } from "react";
import { useSearchParams } from "next/navigation";
import { Badge, Button, Field } from "../../components/ui/controls";
import { Icon } from "../../components/ui/icon";
import { get, write, type Schema } from "../../lib/api";
import { fields, useAction, useLoad, value } from "./common";

const date = new Intl.DateTimeFormat("en-PH", { dateStyle: "medium", timeStyle: "short", timeZone: "Asia/Manila" });

export function AdminHome({ actor }: { actor: Schema["Actor"] }) {
  const queues = useLoad(async signal => {
    const counts: { title: string; count: number; href: string }[] = [];
    for (const role of actor.roles) {
      if (role !== "ADMIN_VERIFIER" && role !== "ADMIN_OPS" && role !== "ADMIN_SUPPORT") continue;
      const verifier = role === "ADMIN_VERIFIER";
      const support = role === "ADMIN_SUPPORT";
      const href = verifier ? "/admin/verifications" : support ? "/admin/disputes" : "/admin/providers";
      let cursor = "";
      let count = 0;
      do {
        const query = { status: verifier ? "SUBMITTED" : support ? "OPEN" : "SUSPENDED", limit: "50", ...(cursor ? { cursor } : {}) };
        const page = await get(href, { signal, query });
        count += page.items.length;
        cursor = page.nextCursor ?? "";
      } while (cursor);
      counts.push({ title: verifier ? "Awaiting verification" : support ? "Open disputes" : "Suspended providers", count,
        href: role === "ADMIN_OPS" ? `${href}?status=SUSPENDED` : href });
    }
    return counts;
  });
  return <>
    <div className="row workspace-heading"><h1>Administration</h1>
      <Button variant="secondary" disabled={!queues.data} onClick={queues.reload}>Refresh queues</Button>
    </div>
    {queues.data ? <section className="agenda stack">
      <h2>Work queues</h2>
      <div className="queue-links">
        {queues.data.map(queue => <a key={queue.href} href={queue.href}>
          <strong>{queue.count}</strong>{queue.title}<Icon name="arrow" />
        </a>)}
      </div>
      <nav className="workspace-shortcuts" aria-label="Administration tools">
        {actor.roles.includes("ADMIN_SUPPORT") && <a href="/admin/reviews"><Icon name="chat" />Review moderation<Icon name="arrow" /></a>}
        {actor.roles.includes("ADMIN_OPS") && <a href="/admin/categories"><Icon name="list" />Manage categories<Icon name="arrow" /></a>}
      </nav>
    </section> : queues.fallback}
  </>;
}

function useQueue(initial: string) {
  const [status, change] = useState(initial);
  const [cursor, move] = useState("");
  const query = { ...(status ? { status } : {}), ...(cursor ? { cursor } : {}) };
  function filter(options: string[]) {
    return <Field as="select" id="status" label="Status" value={status} onChange={e => { change(e.target.value); move(""); }}>
      <option value="">All statuses</option>
      {options.map(item => <option value={item} key={item}>{item.charAt(0) + item.slice(1).toLowerCase()}</option>)}
    </Field>;
  }
  function pages(next: string | null) {
    return <div className="row">
      {cursor && <Button variant="secondary" onClick={() => move("")}>First page</Button>}
      {next && <Button variant="secondary" onClick={() => move(next)}>Next page</Button>}
    </div>;
  }
  return { query, key: JSON.stringify(query), filter, pages };
}

export function Reviews({ id }: { id?: string }) {
  const queue = useQueue("SUBMITTED");
  const page = useLoad(async signal => id ? null : get("/admin/verifications", { signal, query: queue.query }), queue.key);
  if (id) return <Review id={id} />;
  return <>
    <div className="row workspace-heading">
      <h1>Provider verification</h1>
      {queue.filter(["SUBMITTED", "APPROVED", "REJECTED"])}
    </div>
    <section className="stack queue-list">
      {page.data ? <>
        {!page.data.items.length && <p>No applications match this status.</p>}
        {page.data.items.map(item => <article className="entry" key={item.id}>
          <div className="row"><a href={"/admin/verifications/" + item.id}>Application {item.id.slice(0, 8)}</a>
            <Badge>{item.status.toLowerCase()}</Badge></div>
          {item.submittedAt && <time dateTime={item.submittedAt}>{date.format(new Date(item.submittedAt))} · Manila</time>}
        </article>)}
        {queue.pages(page.data.nextCursor)}
      </> : page.fallback}
    </section>
  </>;
}

function Review({ id }: { id: string }) {
  const review = useLoad(signal => get("/admin/verifications/{id}", { signal, id }), id);
  const action = useAction();
  if (!review.data) return review.fallback;
  const item = review.data;
  const pending = item.status === "SUBMITTED";
  return <>
    <a href="/admin/verifications">Back to verification</a>
    <h1>Application {id.slice(0, 8)}</h1>
    <form method="post" className="panel stack" onSubmit={event => {
      const data = fields(event);
      const approve = value(data, "decision") === "approve";
      const body = { expectedVersion: item.version, reason: value(data, "reason"),
        documentDecisions: item.documents.map(doc => ({
          documentId: doc.id, decision: value(data, doc.id) as Schema["DocumentDecision"]["decision"],
        })) };
      if (!window.confirm(approve ? "Approve this test application?" : "Reject this application and share the reason?")) return;
      void action.run(async key => {
        await write("post", approve ? "/admin/verifications/{id}/approve" : "/admin/verifications/{id}/reject", body, { id, key });
        review.reload();
        return "Decision recorded.";
      }, [id, approve, body]);
    }}>
      <div className="row"><h2>Identity review</h2><Badge>{item.status.toLowerCase()}</Badge></div>
      <p>Provider reference · {item.providerId}</p>
      {item.documents.map(doc => <fieldset className="stack" key={doc.id}>
        <legend>Synthetic identity document</legend>
        <p>Expires {doc.expiresOn}</p>
        {pending ? <>
          <a href={"/api/v1/assets/" + doc.assetId} download>Download private evidence</a>
          <small>Access is audited. Verify the test identity and expiry before recording your decision.</small>
          <Field as="select" id={doc.id} name={doc.id} label="Document review" required defaultValue="">
            <option value="" disabled>Select review</option>
            <option value="ACCEPTED">Accept document</option><option value="REJECTED">Reject document</option>
          </Field>
        </> : <p>Document {doc.reviewStatus.toLowerCase()}</p>}
      </fieldset>)}
      {pending ? <>
        <Field as="select" id="decision" name="decision" label="Application decision" required defaultValue="">
          <option value="" disabled>Choose a decision</option><option value="approve">Approve</option><option value="reject">Reject</option>
        </Field>
        <Field as="textarea" id="reason" name="reason" label="Reason for the applicant" hint="Leave out private document details." required maxLength={500} />
        <Button type="submit" busy={action.busy}>Record decision</Button>
      </> : <p>{item.reason}</p>}
      {action.feedback}
    </form>
  </>;
}

export function ProviderQueue({ id }: { id?: string }) {
  const params = useSearchParams();
  const queue = useQueue(!id && params.get("status") === "SUSPENDED" ? "SUSPENDED" : "");
  const action = useAction();
  const page = useLoad(async signal => {
    let result = await get("/admin/providers", { signal, query: queue.query });
    while (id && !result.items.some(item => item.id === id) && result.nextCursor) {
      result = await get("/admin/providers", { signal, query: { cursor: result.nextCursor } });
    }
    return result;
  }, queue.key + id);
  const provider = page.data?.items.find(item => item.id === id);
  const suspend = provider?.status === "APPROVED";
  if (id) return <>
    <a href="/admin/providers">Back to providers</a>
    {!page.data ? page.fallback : !provider ? <h1>Provider unavailable</h1> : <>
      <h1>{provider.publicName}</h1>
      <section className="panel stack">
        <Badge>{provider.status.toLowerCase()}</Badge>
        <p>{provider.bio}</p>
        {(suspend || provider.status === "SUSPENDED") &&
          <form method="post" className="stack" onSubmit={event => {
            const body = { expectedVersion: provider.version, reason: value(fields(event), "reason") };
            if (!window.confirm(suspend ? "Suspend this provider and block new work?" : "Reinstate this provider after checking eligibility?")) return;
            void action.run(async key => {
              await write("post", suspend ? "/admin/providers/{id}/suspend" : "/admin/providers/{id}/reinstate", body, { id, key });
              page.reload();
              return "Status updated.";
            }, [id, suspend, body]);
          }}>
            <Field as="textarea" label="Reason for status change" id="reason" name="reason" required maxLength={500} />
            <Button type="submit" variant={suspend ? "danger" : "primary"} busy={action.busy}>
              {suspend ? "Suspend provider" : "Reinstate provider"}</Button>
          </form>}
        {action.feedback}
      </section>
    </>}
  </>;
  return <>
    <div className="row workspace-heading">
      <h1>Providers</h1>
      {queue.filter(["DRAFT", "PENDING", "APPROVED", "REJECTED", "SUSPENDED"])}
    </div>
    <section className="stack queue-list">
      {page.data ? <>
        {!page.data.items.length && <p>No providers match this status.</p>}
        {page.data.items.map(item => <article key={item.id} className="entry">
          <div className="row"><a href={"/admin/providers/" + item.id}>{item.publicName}</a><Badge>{item.status.toLowerCase()}</Badge></div>
        </article>)}
        {queue.pages(page.data.nextCursor)}
      </> : page.fallback}
    </section>
  </>;
}
