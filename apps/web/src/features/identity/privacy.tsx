"use client";

import { useState } from "react";
import { Button, Field } from "../../components/ui/controls";
import { get, write } from "../../lib/api";
import { State, usePager, when } from "../booking/shared";
import { fields, useAction, useLoad, value } from "./common";

const queue = "/admin/privacy-requests";
const outcomes = {
  ACCESS: ["Data access", "HANDOFF", "Secure access handoff recorded"],
  CORRECTION: ["Correction", "HANDOFF", "Secure correction handoff recorded"],
  DELETION: ["Deletion", "PRESERVED", "Records preserved, no deletion"],
  DEACTIVATION: ["Deactivation", "DEACTIVATED", "Disable account and end sessions"],
} as const;

export function PrivacyQueue() {
  const pager = usePager();
  const action = useAction();
  const rows = useLoad(signal => get(queue, { signal, query: pager.query }), pager.cursor);
  return <>
    <div className="row workspace-heading"><h1>Privacy requests</h1>
      <Button variant="secondary" onClick={rows.reload} disabled={action.busy}>Refresh</Button>
    </div>
    {action.feedback}
    <section className="stack queue-list">
      {rows.data ? <>
        {!rows.data.items.length && <p>No requests awaiting review.</p>}
        {rows.data.items.map(item => <article key={item.id} className="entry">
          <div className="row"><h2>{outcomes[item.kind][0]} {item.id.slice(0, 8)}</h2><State status={item.status} /></div>
          <div className="row"><time dateTime={item.createdAt}>{when(item.createdAt)} Manila</time>
            {item.status === "OPEN" ? <Button variant="secondary" disabled={action.busy} onClick={() => {
              void action.run(async key => {
                await write("post", "/admin/privacy-requests/{id}/claim", { expectedVersion: item.version }, { id: item.id, key });
                location.assign(`${queue}/${item.id}`);
              }, item);
            }}>Claim request</Button> : <a href={`${queue}/${item.id}`}>Continue review</a>}
          </div>
        </article>)}
        {pager.links(rows.data.nextCursor)}
      </> : rows.fallback}
    </section>
  </>;
}

export function PrivacyReview({ id }: { id: string }) {
  const detail = useLoad(signal => get("/admin/privacy-requests/{id}", { id, signal }), id);
  const action = useAction();
  const [closed, setClosed] = useState(false);
  const back = <a href={queue}>All privacy requests</a>;
  if (closed) return <>{back}<h1>Request resolved</h1></>;
  if (!detail.data) return <>{back}{detail.fallback}</>;
  const { request, description } = detail.data;
  const [title, approved, label] = outcomes[request.kind];
  return <>
    {back}
    <h1>{title} {id.slice(0, 8)}</h1>
    <section className="case-file stack">
      <h2>Request details</h2>
      <time dateTime={request.createdAt}>{when(request.createdAt)} Manila</time>
      <p>{description || "No additional details."}</p>
      <form method="post" className="stack" onSubmit={event => {
        const data = fields(event);
        const outcome = value(data, "outcome") === approved ? approved : "REFUSED";
        const body = { expectedVersion: request.version, outcome, reason: value(data, "reason").trim() } as const;
        if (outcome === "DEACTIVATED" && !window.confirm("Disable this account and sign it out on every device?")) return;
        void action.run(async key => {
          await write("post", "/admin/privacy-requests/{id}/resolve", body, { id, key });
          setClosed(true);
        }, body);
      }}>
        <Field as="select" id="outcome" name="outcome" label="Outcome" required defaultValue="">
          <option value="" disabled>Choose an outcome</option>
          <option value={approved}>{label}</option>
          <option value="REFUSED">Refuse request</option>
        </Field>
        <Field as="textarea" id="reason" name="reason" label="Review reason (no personal details)" required maxLength={500} />
        <label><input type="checkbox" required /> Requester identity and preservation obligations reviewed</label>
        {action.feedback}
        <Button type="submit" busy={action.busy}>Resolve request</Button>
      </form>
    </section>
  </>;
}