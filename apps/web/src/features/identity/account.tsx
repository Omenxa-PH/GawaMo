"use client";

import { useState } from "react";
import { Button, Field, LoadMore } from "../../components/ui/controls";
import { get, write, type Schema } from "../../lib/api";
import { fields, useAction, useAreas, useLoad, value } from "./common";

export function Account({ actor }: { actor: Schema["Actor"] }) {
  const edit = useAction();
  const [current, setCurrent] = useState(actor);
  const privacy = useAction();
  const [cursor, setCursor] = useState("");
  const requests = useLoad(signal => get("/me/privacy-requests", { signal, query: cursor ? { cursor } : {} }), cursor);
  return <>
    <h1>My account</h1>
    <form method="post" className="panel stack" onSubmit={event => {
      const displayName = value(fields(event), "name");
      void edit.run(async () => {
        setCurrent(await write("patch", "/me", { displayName, expectedVersion: current.version }));
        return "Profile saved.";
      });
    }}>
      <h2>Personal details</h2>
      <p>{actor.email} · Verified email</p>
      <Field label="Name" id="name" name="name" defaultValue={current.displayName} required maxLength={80} autoComplete="name" />
      {edit.feedback}
      <div className="row"><Button type="submit" busy={edit.busy}>Save name</Button>
        <a href="/forgot-password">Reset password</a></div>
    </form>
    <section className="panel stack">
      <h2>Privacy requests</h2>
      <p>Requests go to staff for review. Asking to deactivate your account leaves it active until staff complete the review.</p>
      <form method="post" className="stack" onSubmit={event => {
        const form = event.currentTarget;
        const data = fields(event);
        const kind = value(data, "kind") as Schema["RequestPrivacy"]["kind"];
        const description = value(data, "description") || undefined;
        if (kind === "DEACTIVATION" && !window.confirm("Request a staff review to deactivate your account?")) return;
        const body = { kind, description };
        void privacy.run(async key => {
          await write("post", "/me/privacy-requests", body, { key });
          form.reset();
          setCursor("");
          requests.reload();
          return "Request submitted for review.";
        }, body);
      }}>
        <Field as="select" id="kind" name="kind" label="What do you need?">
          <option value="ACCESS">Access my data</option><option value="CORRECTION">Correct my data</option>
          <option value="DELETION">Request data deletion</option><option value="DEACTIVATION">Deactivate my account</option>
        </Field>
        <Field as="textarea" id="description" name="description" label="Details (optional)" maxLength={2000}
          hint="Leave out identity numbers, passwords and payment information." />
        {privacy.feedback}
        <Button type="submit" busy={privacy.busy}>Send request</Button>
      </form>
      {requests.data ? <>
        {requests.data.items.map(item => <p key={item.id}>Request {item.id.slice(0, 8)} · {item.status.toLowerCase().replace("_"," ")}</p>)}
        {requests.data.nextCursor && <Button variant="secondary" onClick={() => setCursor(requests.data!.nextCursor!)}>Older requests</Button>}
        {cursor && <Button variant="secondary" onClick={() => setCursor("")}>Latest requests</Button>}
      </> : requests.fallback}
    </section>
  </>;
}

export function Addresses() {
  const action = useAction();
  const [editing, setEditing] = useState<Schema["Address"]>();
  const [cursor, setCursor] = useState("");
  const [prior, setPrior] = useState<Schema["Address"][]>([]);
  const page = useLoad(signal => get("/me/addresses", { signal, query: cursor ? { cursor } : {} }), cursor);
  const areas = useAreas();
  const items = prior.concat(page.data?.items ?? []);
  function refresh() { setEditing(undefined); setPrior([]); setCursor(""); page.reload(); }
  return <>
    <h1>Saved addresses</h1>
    <p>Only use made-up addresses for local testing. Exact details are private.</p>
    {action.feedback}
    <section className="panel stack">
      <h2>My addresses</h2>
      {page.data && !items.length && <p>No saved addresses yet. Add one below.</p>}
      {items.map(address => <article className="entry" key={address.id}>
        <h3>{address.label}</h3>
        <p>{[address.line1, address.line2, areas.data?.items.find(a => a.id === address.areaId)?.label,
          address.postalCode].filter(Boolean).join(", ")}</p>
        <div className="row">
          <Button variant="secondary" onClick={() => {
            setEditing(address);
            requestAnimationFrame(() => document.getElementById("label")?.focus());
          }}>Edit</Button>
          <Button variant="danger" busy={action.busy} onClick={() => {
            if (window.confirm("Remove this saved address?")) void action.run(async () => {
              await write("delete", "/me/addresses/{id}", undefined,
                { id: address.id, query: { expectedVersion: String(address.version) } });
              refresh();
              return "Address removed.";
            });
          }}>Remove</Button>
        </div>
      </article>)}
      {!page.data && page.fallback}
      {page.data?.nextCursor && <LoadMore busy={action.busy} onClick={() => { setPrior(items); setCursor(page.data!.nextCursor!); }} />}
    </section>
    {areas.data ? <form method="post" key={editing?.id ?? "new"} className="panel stack" onSubmit={event => {
      const form = event.currentTarget;
      const data = fields(event);
      const body = { label: value(data, "label"), areaId: value(data, "area"), line1: value(data, "line1"),
        line2: value(data, "line2") || undefined, postalCode: value(data, "postal") || undefined };
      void action.run(async () => {
        if (editing) await write("patch", "/me/addresses/{id}", { ...body, expectedVersion: editing.version }, { id: editing.id });
        else await write("post", "/me/addresses", body);
        form.reset();
        refresh();
        return "Address saved.";
      });
    }}>
      <h2>{editing ? "Edit address" : "Add an address"}</h2>
      <Field id="label" name="label" label="Address label" defaultValue={editing?.label} required maxLength={80} />
      <Field as="select" id="area" name="area" label="Service area" defaultValue={editing?.areaId} required>
        {areas.data.items.map(a => <option key={a.id} value={a.id}>{a.label}, {a.province}</option>)}
      </Field>
      <Field id="line1" name="line1" label="House number and street" defaultValue={editing?.line1} required maxLength={200} />
      <Field id="line2" name="line2" label="Unit, subdivision or barangay (optional)" defaultValue={editing?.line2} maxLength={200} />
      <Field id="postal" name="postal" label="Postal code (optional)" defaultValue={editing?.postalCode} inputMode="numeric" maxLength={16} />
      <div className="row"><Button type="submit" busy={action.busy}>Save address</Button>
        {editing && <Button variant="secondary" onClick={() => setEditing(undefined)}>Cancel</Button>}</div>
    </form> : areas.fallback}
  </>;
}
