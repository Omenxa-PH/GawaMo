"use client";

import { useState } from "react";
import { Button, Empty, Feedback, Field } from "../../components/ui/controls";
import { Dialog } from "../../components/ui/dialog";
import { php, SlotList, Timeline } from "../../components/ui/service";
import { get, Problem, write, type Schema } from "../../lib/api";
import { fields, useAction, useLoad, value } from "../identity/common";
import { AddressSelect, options, range, Reason, ServiceAddress, State, today, usePager, when } from "./shared";

export function BookService({ id }: { id: string }) {
  const [day, setDay] = useState(today);
  const [start, setStart] = useState("");
  const action = useAction();
  const details = useLoad(signal => Promise.all([
    get("/offerings/{id}", { signal, id }), options("/me/addresses", signal), options("/areas", signal),
  ]), id);
  const slots = useLoad(signal => day ? get("/offerings/{id}/slots", { signal, id, query: { from: day, to: day } })
    : Promise.resolve({ timeZone: "Asia/Manila" as const, items: [] }), id + day);
  if (!details.data) return details.fallback;
  const [offer, addresses, areas] = details.data;
  if (offer.priceMode !== "FIXED" || offer.fixedPriceCentavos === null)
    return <a href={"/requests/new?categoryId=" + offer.categoryId}>Request quotes for this service</a>;
  const list = addresses.filter(a => offer.areaIds.includes(a.areaId));
  const selected = slots.data?.items.find(slot => slot.startAt === start);
  return <>
    <h1>Request a booking</h1>
    <section className="panel stack">
      <div className="row"><h2>{offer.title}</h2><strong>{php(offer.fixedPriceCentavos)}</strong></div>
      <p>{offer.provider.publicName} · {offer.durationMinutes} minutes</p>
      <p>{offer.description}</p>
    </section>
    {!list.length ? <Empty title="Add a service address">
      <p>Choose an address in {areas.filter(a => offer.areaIds.includes(a.id)).map(a => a.label).join(", ")}.</p>
      <a href="/account/addresses">Manage addresses</a>
    </Empty> : <form method="post" className="panel stack" onSubmit={event => {
      const data = fields(event);
      if (!selected) return;
      const input: Schema["NewBooking"] = { offeringId: id, addressId: value(data, "address"), startAt: selected.startAt,
        offerVersion: offer.version, notes: value(data, "notes").trim() || undefined };
      void action.run(async key => {
        try {
          const booking = await write("post", "/bookings", input, { key });
          location.assign("/bookings/" + booking.id);
        } catch (error) {
          if (error instanceof Problem && error.status === 409) {
            setStart("");
            slots.reload();
            if (error.code === "STALE_VERSION") details.reload();
          }
          throw error;
        }
      }, input);
    }}>
      <Field id="day" type="date" label="Service date in Manila" min={today()} required value={day}
        onChange={e => { setDay(e.target.value); setStart(""); }} />
      {slots.data ? <SlotList instants={slots.data.items.map(item => item.startAt)}
        name="slot" value={start} onChange={setStart} /> : slots.fallback}
      <AddressSelect list={list} areas={areas} />
      <Field as="textarea" label="Notes (optional)" id="notes" name="notes" maxLength={2000}
        hint="Your provider can read these after confirmation." />
      {selected && <strong>{range(selected.startAt, selected.endAt)} · {php(offer.fixedPriceCentavos)}</strong>}
      <p>The provider must accept before the time is reserved.</p>
      {action.feedback}
      <Button type="submit" disabled={!selected} busy={action.busy}>Send booking request</Button>
    </form>}
  </>;
}

export function BookingRows({ provider, status, compact = false }: { provider: boolean; status: string; compact?: boolean }) {
  const pager = usePager();
  const params: Record<string, string> = { as: provider ? "provider" : "customer", ...pager.query };
  if (status) params.status = status;
  const result = useLoad(signal => get("/bookings", { signal, query: params }), JSON.stringify(params));
  if (!result.data) return result.fallback;
  const rows = result.data.items;
  if (!rows.length) return <p>No {status.toLowerCase()} bookings here. {!provider && <a href="/services">Find a service</a>}</p>;
  return <>
    {rows.map(row => <article key={row.id} className="entry">
      <div className="row"><h3><a href={(provider ? "/provider" : "") + "/bookings/" + row.id}>{row.serviceTitle}</a></h3>
        <State status={row.status} /></div>
      <p>{range(row.startAt, row.endAt)}</p>
      <strong>{provider ? row.customerDisplayName : row.providerName} · {php(row.priceCentavos)}</strong>
      {!compact && row.expiresAt && <small>Respond by {when(row.expiresAt)} Manila</small>}
    </article>)}
    {pager.links(result.data.nextCursor)}
  </>;
}

export function BookingList({ provider = false }: { provider?: boolean }) {
  const [status, setStatus] = useState("");
  return <>
    <h1>{provider ? "Provider bookings" : "My bookings"}</h1>
    <section className="panel stack">
      <Field as="select" id="booking-filter" label="Booking status" value={status} onChange={e => setStatus(e.target.value)}>
        <option value="">All bookings</option>
        {["Pending", "Confirmed", "Declined", "Cancelled", "Expired"].map(s => <option key={s} value={s.toUpperCase()}>{s}</option>)}
      </Field>
      <BookingRows key={status} provider={provider} status={status} />
    </section>
  </>;
}

export function BookingDetail({ id, provider }: { id: string; provider: boolean }) {
  const result = useLoad(signal => get("/bookings/{id}", { id, signal }), id);
  const action = useAction();
  if (!result.data) return result.fallback;
  const row = result.data;
  const expectedVersion = row.version;
  const allowed = row.allowedActions;
  function respond(type: "accept" | "cancel" | "decline", reason?: string) {
    void action.run(async key => {
      try {
        const options = { id, key };
        if (type === "accept") await write("post", "/bookings/{id}/accept", { expectedVersion }, options);
        else await write("post", type === "cancel" ? "/bookings/{id}/cancel" : "/bookings/{id}/decline",
          { expectedVersion, reason: reason ?? "" }, options);
        result.reload();
      } catch (error) {
        if (error instanceof Problem && error.status === 409) result.reload();
        throw error;
      }
    }, { id, type, expectedVersion, reason });
  }
  return <>
    <a href={provider ? "/provider/bookings" : "/bookings"}>All bookings</a>
    <div className="row"><h1>{row.serviceTitle}</h1><State status={row.status} /></div>
    {row.status === "PENDING" && <Feedback tone="warning">{allowed.includes("DECLINE") ?
      allowed.includes("ACCEPT") ? "This time is still available to other customers." :
        "This request can’t be accepted right now. Check the service and schedule, or decline the request." :
      "Request sent, not confirmed. The time is reserved only after your provider accepts."}</Feedback>}
    {row.holdFlag && <Feedback tone="warning">This booking is on hold. Cancellation is unavailable.</Feedback>}
    <section className="panel stack">
      <h2>{range(row.startAt, row.endAt)}</h2>
      <p>{row.providerName} · Customer {row.customerDisplayName}</p>
      <strong>{php(row.priceCentavos)} · {row.initiatedVia === "QUOTE" ? "Accepted quote" : "Fixed price"}</strong>
      <p>{row.scope}</p>
      {row.address ? <ServiceAddress address={row.address} /> : row.status === "PENDING" && <p>Address available after confirmation.</p>}
      {row.note && <p>{row.note}</p>}
      {row.expiresAt && <small>Expires {when(row.expiresAt)} Manila</small>}
      {action.feedback}
      {allowed.includes("ACCEPT") && !action.busy && <Dialog trigger="Accept booking" title="Reserve this time?"
        confirm={{ label: "Confirm booking", action: () => respond("accept") }}>
        <p>{range(row.startAt, row.endAt)} · {php(row.priceCentavos)}</p>
      </Dialog>}
      {allowed.includes("DECLINE") && <Reason label="Decline booking" busy={action.busy} submit={reason => respond("decline", reason)} />}
      {allowed.includes("CANCEL") && <Reason label="Cancel booking" busy={action.busy} submit={reason => respond("cancel", reason)} />}
      {!provider && row.offeringId && ["EXPIRED", "CANCELLED", "DECLINED"].includes(row.status) &&
        <a href={"/book/" + row.offeringId}>Choose another time</a>}
      <Button variant="secondary" onClick={result.reload} disabled={action.busy}>Refresh booking</Button>
    </section>
    <section className="panel stack">
      <h2>Booking history</h2>
      <Timeline events={row.history.map(entry => ({ label: entry.toStatus.toLowerCase(),
        detail: when(entry.occurredAt) + " Manila" + (entry.reason ? " · " + entry.reason : "") }))} />
    </section>
  </>;
}
