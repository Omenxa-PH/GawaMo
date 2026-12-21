"use client";

import { useState } from "react";
import { Button, ChoiceBar, Field } from "../../components/ui/controls";
import { Icon } from "../../components/ui/icon";
import { get, Problem, write } from "../../lib/api";
import { State, usePager, when } from "../booking/shared";
import { fields, useAction, useLoad, value } from "../identity/common";

export function DisputeQueue() {
  const [status, setStatus] = useState("OPEN");
  const pager = usePager();
  const rows = useLoad(signal => get("/admin/disputes", { signal, query: { ...pager.query, ...(status ? { status } : {}) } }),
    status + ":" + pager.cursor);
  return <>
    <h1>Booking disputes</h1>
    <ChoiceBar label="Case status" value={status} onChange={value => { setStatus(value); pager.first(); }}
      options={[["", "All"], ["OPEN", "Open"], ["IN_REVIEW", "In review"], ["RESOLVED", "Resolved"]]} />
    <section className="stack queue-list">
      {rows.data ? <>
        {!rows.data.items.length && <p>No matching disputes.</p>}
        {rows.data.items.map(item => <article key={item.id} className="entry">
          <div className="row"><h2><a href={`/admin/disputes/${item.id}`}>{item.reason}</a></h2><State status={item.status} /></div>
          <p className="identity"><Icon name="clock" />Opened {when(item.createdAt)} Manila</p>
        </article>)}
        {pager.links(rows.data.nextCursor)}
      </> : rows.fallback}
    </section>
  </>;
}

export function DisputeDetail({ id }: { id: string }) {
  const result = useLoad(signal => get("/admin/disputes/{id}", { id, signal }), id);
  const action = useAction();
  if (!result.data) return result.fallback;
  const { dispute, booking } = result.data;
  const expectedVersion = dispute.version;
  function update(resolution?: string) {
    void action.run(async key => {
      try {
        if (resolution === undefined) await write("post", "/admin/disputes/{id}/start-review", { expectedVersion }, { id });
        else await write("post", "/admin/disputes/{id}/resolve", { expectedVersion, resolution }, { id, key });
        result.reload();
        return resolution === undefined ? "Review started." : "Case resolved and booking hold cleared.";
      } catch (error) {
        if (error instanceof Problem && error.code === "STALE_VERSION") result.reload();
        throw error;
      }
    }, { id, expectedVersion, resolution });
  }
  return <>
    <a href="/admin/disputes">All disputes</a>
    <div className="row"><h1>{dispute.reason}</h1><State status={dispute.status} /></div>
    <section className="case-file stack">
      <h2>Case details</h2>
      <p>{dispute.details}</p>
      <dl>
        <div><dt>Opened</dt><dd>{when(dispute.createdAt)} Manila</dd></div>
        <div><dt>Booking</dt><dd>{dispute.bookingId}</dd></div>
        <div><dt>Booking status</dt><dd className="identity"><State status={booking.status} /><strong>{booking.holdFlag ? "On hold" : "No hold"}</strong></dd></div>
      </dl>
      {dispute.resolution && <p><strong>Resolution:</strong> {dispute.resolution}</p>}
      {action.feedback}
      {dispute.status === "OPEN" && <Button busy={action.busy} onClick={() => update()}>Start review</Button>}
      {dispute.status === "IN_REVIEW" && <form method="post" className="stack" onSubmit={event => {
        const resolution = value(fields(event), "resolution").trim();
        if (resolution) update(resolution);
      }}>
        <Field as="textarea" id="resolution" name="resolution" label="Resolution" maxLength={500} required />
        <Button type="submit" busy={action.busy}>Resolve dispute</Button>
      </form>}
    </section>
  </>;
}