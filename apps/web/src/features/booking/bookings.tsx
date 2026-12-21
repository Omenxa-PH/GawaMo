"use client";

import { useState } from "react";
import { Button, Empty, Feedback, Field } from "../../components/ui/controls";
import { Dialog } from "../../components/ui/dialog";
import { Icon } from "../../components/ui/icon";
import { php, SlotList, Timeline } from "../../components/ui/service";
import { get, Problem, write, type Schema } from "../../lib/api";
import { fields, useAction, useLoad, value } from "../identity/common";
import { OpenThread } from "../messaging/communication";
import { AddressSelect, options, range, Reason, ServiceAddress, State, stateLabel, today, usePager, when } from "./shared";

const weekday = new Intl.DateTimeFormat("en-PH", { weekday: "short", timeZone: "UTC" });
const monthYear = new Intl.DateTimeFormat("en-PH", { month: "long", year: "numeric", timeZone: "UTC" });

function BookingDate({ day, onChange }: { day: string; onChange: (value: string) => void }) {
  const first = today();
  return <div className="booking-date">
    <Field id="day" type="date" label="Service date in Manila" min={first} required value={day}
      onChange={event => onChange(event.target.value)} />
    <div className="booking-week" role="group" aria-label="Next seven days in Manila">
      {Array.from({ length: 7 }, (_, offset) => {
        const date = new Date(first);
        date.setUTCDate(date.getUTCDate() + offset);
        const value = date.toISOString().slice(0, 10);
        const label = offset === 0 ? "Today" : weekday.format(date);
        return <button key={value} type="button" aria-pressed={value === day}
          aria-label={`${label} ${date.getUTCDate()} ${monthYear.format(date)}`}
          onClick={() => onChange(value)}>
          <span>{label}</span>{" "}<strong>{date.getUTCDate()}</strong>
        </button>;
      })}
    </div>
  </div>;
}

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
    <section className="booking-service stack">
      <div className="row"><h2>{offer.title}</h2><strong>{php(offer.fixedPriceCentavos)}</strong></div>
      <p className="identity"><Icon name="clock" />{offer.durationMinutes} minutes · {offer.provider.publicName}</p>
      <p>{offer.description}</p>
    </section>
    {!list.length ? <Empty title="Add a service address">
      <p>Choose an address in {areas.filter(a => offer.areaIds.includes(a.id)).map(a => a.label).join(", ")}.</p>
      <a href="/account/addresses">Manage addresses</a>
    </Empty> : <form method="post" className="panel stack booking-form" onSubmit={event => {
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
      <h2>Schedule</h2>
      <BookingDate day={day} onChange={value => {
        if (value !== day) { setDay(value); setStart(""); }
      }} />
      {slots.data ? <SlotList instants={slots.data.items.map(item => item.startAt)}
        name="slot" value={start} onChange={setStart} /> : slots.fallback}
      <h2>Service details</h2>
      <AddressSelect list={list} areas={areas} />
      <Field as="textarea" label="Notes (optional)" id="notes" name="notes" maxLength={2000}
        hint="Your provider can read these after confirmation." />
      <div className="booking-total" aria-live="polite">
        {selected && <div className="row"><strong>{range(selected.startAt, selected.endAt)}</strong><strong>{php(offer.fixedPriceCentavos)}</strong></div>}
        <p>The provider must accept before the time is reserved.</p>
      </div>
      {action.feedback}
      <Button type="submit" disabled={!selected} busy={action.busy}>Send booking request</Button>
    </form>}
  </>;
}

const month = new Intl.DateTimeFormat("en-PH", { timeZone: "Asia/Manila", month: "short" });
const monthDay = new Intl.DateTimeFormat("en-PH", { timeZone: "Asia/Manila", day: "numeric" });

export function BookingRows({ provider, status, compact = false, heading: Heading = "h3" }: {
  provider: boolean; status: string; compact?: boolean; heading?: "h2" | "h3";
}) {
  const pager = usePager();
  const params: Record<string, string> = { as: provider ? "provider" : "customer", ...pager.query };
  if (status) params.status = status;
  const result = useLoad(signal => get("/bookings", { signal, query: params }), JSON.stringify(params));
  if (!result.data) return result.fallback;
  const rows = result.data.items;
  if (!rows.length) return <p className="booking-empty">No {status ? `${stateLabel(status).toLowerCase()} ` : ""}bookings here. {!provider && <a href="/services">Find a service</a>}</p>;
  return <>
    {rows.map(row => <article key={row.id} className="booking-entry">
      <div className="booking-stamp" aria-hidden="true">
        {month.format(new Date(row.startAt))}<strong>{monthDay.format(new Date(row.startAt))}</strong>
      </div>
      <div className="booking-info">
        <div className="row"><Heading><a href={(provider ? "/provider" : "") + "/bookings/" + row.id}>{row.serviceTitle}<Icon name="arrow" /></a></Heading>
          <State status={row.status} /></div>
        <p>{range(row.startAt, row.endAt)}</p>
        <div className="row"><span>{provider ? row.customerDisplayName : row.providerName}</span><strong>{php(row.priceCentavos)}</strong></div>
        {!compact && row.expiresAt && <small className="identity"><Icon name="clock" />{provider ? "Respond by" : "Expires"} {when(row.expiresAt)} Manila</small>}
      </div>
    </article>)}
    {pager.links(result.data.nextCursor)}
  </>;
}

export function BookingList({ provider = false }: { provider?: boolean }) {
  const [status, setStatus] = useState("");
  return <>
    <div className="row workspace-heading">
      <h1>{provider ? "Provider bookings" : "My bookings"}</h1>
      <Field as="select" id="booking-filter" label="Booking status" value={status} onChange={e => setStatus(e.target.value)}>
        <option value="">All bookings</option>
        {["PENDING", "CONFIRMED", "IN_PROGRESS", "COMPLETION_REQUESTED", "COMPLETED", "DECLINED", "CANCELLED", "EXPIRED"]
          .map(status => <option key={status} value={status}>{stateLabel(status)}</option>)}
      </Field>
    </div>
    <section className="agenda stack" aria-label="Bookings">
      <BookingRows key={status} provider={provider} status={status} heading="h2" />
    </section>
  </>;
}

const cashLabels: Record<Schema["CashRecord"]["status"], string> = {
  CASH_DUE: "Cash due",
  CASH_REPORTED: "Cash reported",
  CASH_CONFIRMED: "Cash acknowledged",
  CASH_DISPUTED: "Cash disputed",
  CASH_VOID: "Cash record voided",
};

function BookingSettlement({ row, provider, reloadBooking }: { row: Schema["Booking"]; provider: boolean; reloadBooking: () => void }) {
  const { id, status, holdFlag } = row;
  const cancelled = status === "CANCELLED";
  const { data, error, fallback, reload } = useLoad(signal => get("/bookings/{id}/cash", { id, signal }), id);
  const action = useAction();
  const [dispute, setDispute] = useState<"booking" | "cash">();
  const [report, setReport] = useState(false);
  if (cancelled && error instanceof Problem && error.status === 404) return null;
  const pending = error instanceof Problem && error.status === 503 && error.code === "CASH_RECORD_PENDING";
  const workFinished = status === "COMPLETION_REQUESTED" || status === "COMPLETED";
  const canDisputeCash = !holdFlag && workFinished && (data?.status === "CASH_REPORTED" || data?.status === "CASH_CONFIRMED");
  const mismatch = action.error instanceof Problem && action.error.code === "CASH_AMOUNT_MISMATCH";
  function acknowledge(reportedCentavos?: number) {
    if (!data) return;
    const expectedVersion = data.version;
    void action.run(async key => {
      try {
        if (reportedCentavos === undefined) await write("post", "/bookings/{id}/cash/confirm", { expectedVersion }, { id, key });
        else await write("post", "/bookings/{id}/cash/report", { expectedVersion, reportedCentavos }, { id, key });
        setReport(false);
        reload();
      } catch (reason) {
        if (reason instanceof Problem && reason.code === "STALE_VERSION") reload();
        throw reason;
      }
    }, { id, expectedVersion, reportedCentavos });
  }
  return <>
    <section className="panel stack" aria-labelledby="booking-cash-heading">
    <h2 id="booking-cash-heading">Cash record</h2>
    {data ? <>
      <p role="status">{cashLabels[data.status]}</p>
      {data.status === "CASH_VOID" ? <p>No cash is due for this booking.</p> : <strong>{php(data.expectedCentavos)}</strong>}
      {data.status === "CASH_DUE" && <p>Pay provider directly. GawaMo does not collect this payment.</p>}
      {data.reportedCentavos !== undefined && <p>Reported amount: {php(data.reportedCentavos)}</p>}
      {data.status === "CASH_DISPUTED" && <p>The cash record remains disputed. GawaMo has not refunded or collected money.</p>}
      {!holdFlag && workFinished && data.status === "CASH_DUE" && provider && (report ?
        <form className="stack" method="post" onSubmit={event => {
          const [pesos, centavos = ""] = value(fields(event), "received").trim().split(".");
          const amount = Number(pesos) * 100 + Number(centavos.padEnd(2, "0"));
          if (Number.isSafeInteger(amount) && amount > 0) acknowledge(amount);
        }}>
          <Field id="received" name="received" label="Cash received (PHP)" inputMode="decimal" pattern="[0-9]+(\.[0-9]{1,2})?"
            maxLength={9} defaultValue={(data.expectedCentavos / 100).toFixed(2)} required />
          <div className="row">
            <Button variant="secondary" disabled={action.busy} onClick={() => setReport(false)}>Go back</Button>
            <Button type="submit" busy={action.busy}>Save cash report</Button>
          </div>
        </form> : <Button onClick={() => setReport(true)}>Report cash received</Button>)}
      {!provider && !holdFlag && status === "COMPLETED" && data.status === "CASH_REPORTED" && !action.busy &&
        <Dialog trigger="Acknowledge cash" title="Acknowledge this cash report?"
          confirm={{ label: "Confirm cash acknowledgment", action: () => acknowledge() }}>
          <p>Reported amount: {php(data.expectedCentavos)}</p>
        </Dialog>}
      {canDisputeCash && <Button variant="secondary" onClick={() => setDispute("cash")}>Dispute cash report</Button>}
      {action.feedback}
      {mismatch && <a href="#booking-dispute-heading" onClick={() => setDispute("booking")}>Open a booking dispute</a>}
    </> : pending ? <>
      <Feedback tone="warning">Cash record pending.</Feedback>
      <Button variant="secondary" onClick={reload}>Retry cash record</Button>
    </> : fallback}
    </section>
    {!cancelled && <BookingDisputes id={id} held={holdFlag} mode={dispute} setMode={setDispute}
      cashVersion={canDisputeCash ? data?.version : undefined} onOpened={reloadBooking} />}
  </>;
}

function BookingDisputes({ id, held, mode, setMode, cashVersion, onOpened }: {
  id: string; held: boolean; mode?: "booking" | "cash"; setMode: (mode?: "booking" | "cash") => void;
  cashVersion?: number; onOpened: () => void;
}) {
  const pager = usePager();
  const result = useLoad(signal => get("/bookings/{id}/disputes", { id, signal, query: pager.query }), id + pager.cursor);
  const action = useAction();
  return <section className="panel stack" aria-labelledby="booking-dispute-heading">
    <h2 id="booking-dispute-heading">Disputes</h2>
    {result.data ? <>
      {!result.data.items.length && <p>No disputes on this booking.</p>}
      {result.data.items.map(item => <article key={item.id} className="entry">
        <div className="row"><h3>{item.reason}</h3><State status={item.status} /></div>
        <p>{item.details}</p><small>{when(item.createdAt)} Manila</small>
        {item.resolution && <p><strong>Resolution:</strong> {item.resolution}</p>}
      </article>)}
      {pager.links(result.data.nextCursor)}
    </> : result.fallback}
    {!held && (mode && (mode === "booking" || cashVersion !== undefined) ? <form key={mode} className="stack" method="post" onSubmit={event => {
      const form = fields(event);
      const input = { reason: value(form, "dispute-reason").trim(), details: value(form, "dispute-details").trim() };
      if (!input.reason || !input.details) return;
      void action.run(async key => {
        if (mode === "booking") await write("post", "/bookings/{id}/disputes", input, { id, key });
        else if (cashVersion !== undefined) await write("post", "/bookings/{id}/cash/dispute", { ...input, expectedVersion: cashVersion }, { id, key });
        onOpened();
      }, { id, mode, cashVersion, ...input });
    }}>
      <h3>{mode === "cash" ? "Dispute the cash report" : "Open a booking dispute"}</h3>
      <Field id="dispute-reason" name="dispute-reason" label="Dispute reason" maxLength={500} required />
      <Field as="textarea" id="dispute-details" name="dispute-details" label="What happened?" maxLength={2000} required />
      <div className="row">
        <Button variant="secondary" disabled={action.busy} onClick={() => setMode()}>Go back</Button>
        <Button type="submit" busy={action.busy}>Submit dispute</Button>
      </div>
    </form> : <Button variant="secondary" onClick={() => setMode("booking")}>Open booking dispute</Button>)}
    {action.feedback}
  </section>;
}

export function BookingDetail({ id, provider }: { id: string; provider: boolean }) {
  const result = useLoad(signal => get("/bookings/{id}", { id, signal }), id);
  const action = useAction();
  if (!result.data) return result.fallback;
  const row = result.data;
  const expectedVersion = row.version;
  const allowed = row.allowedActions;
  const cancelled = row.status === "CANCELLED";
  const showCash = ["CONFIRMED", "IN_PROGRESS", "COMPLETION_REQUESTED", "COMPLETED"].includes(row.status) || cancelled;
  function respond(type: "accept" | "cancel" | "decline" | "start" | "request-completion" | "confirm-completion", reason?: string) {
    void action.run(async key => {
      try {
        const options = { id, key };
        if (type === "accept" || type === "start" || type === "confirm-completion")
          await write("post", `/bookings/{id}/${type}`, { expectedVersion }, options);
        else if (type === "request-completion")
          await write("post", "/bookings/{id}/request-completion", { expectedVersion, note: reason ?? "" }, options);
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
    <div className="row booking-tools">
      <a href={provider ? "/provider/bookings" : "/bookings"}>All bookings</a>
      <Button variant="secondary" onClick={result.reload} disabled={action.busy}>Refresh booking</Button>
    </div>
    <div className="row"><h1>{row.serviceTitle}</h1><State status={row.status} /></div>
    {row.status === "PENDING" && <Feedback tone="warning">{allowed.includes("DECLINE") ?
      allowed.includes("ACCEPT") ? "This time is still available to other customers." :
        "This request can’t be accepted right now. Check the service and schedule, or decline the request." :
      "Request sent, not confirmed. The time is reserved only after your provider accepts."}</Feedback>}
    {row.holdFlag && <Feedback tone="warning">This booking is on hold while a dispute is open.</Feedback>}
    <section className="booking-overview stack">
      <div className="booking-facts">
        <h2 className="identity"><Icon name="calendar" />{range(row.startAt, row.endAt)}</h2>
        <div><strong>{php(row.priceCentavos)}</strong><small>{row.initiatedVia === "QUOTE" ? "Accepted quote" : "Fixed price"}</small></div>
      </div>
      <p>{row.providerName} · Customer {row.customerDisplayName}</p>
      <p>{row.scope}</p>
      {row.address ? <ServiceAddress address={row.address} /> : row.status === "PENDING" && <p>Address available after confirmation.</p>}
      {row.note && <p>{row.note}</p>}
      {row.expiresAt && <small>Expires {when(row.expiresAt)} Manila</small>}
      {["PENDING", "CONFIRMED", "IN_PROGRESS", "COMPLETION_REQUESTED", "COMPLETED"].includes(row.status) && <OpenThread target={{ bookingId: row.id }} />}
      {action.feedback}
      {allowed.includes("ACCEPT") && !action.busy && <Dialog trigger="Accept booking" title="Reserve this time?"
        confirm={{ label: "Confirm booking", action: () => respond("accept") }}>
        <p>{range(row.startAt, row.endAt)} · {php(row.priceCentavos)}</p>
      </Dialog>}
      {allowed.includes("DECLINE") && <Reason label="Decline booking" busy={action.busy} submit={reason => respond("decline", reason)} />}
      {allowed.includes("CANCEL") && <Reason label="Cancel booking" busy={action.busy} submit={reason => respond("cancel", reason)} />}
      {allowed.includes("START") && <Button busy={action.busy} onClick={() => respond("start")}>Start work</Button>}
      {allowed.includes("REQUEST_COMPLETION") && <form className="stack" method="post" onSubmit={event => {
        const note = value(fields(event), "completion-note").trim();
        if (note) respond("request-completion", note);
      }}>
        <Field as="textarea" id="completion-note" name="completion-note" label="Completion note" maxLength={500} required />
        <Button type="submit" busy={action.busy}>Request completion</Button>
      </form>}
      {allowed.includes("CONFIRM_COMPLETION") && !action.busy && <Dialog trigger="Confirm completion" title="Confirm the work is complete?"
        confirm={{ label: "Confirm completed work", action: () => respond("confirm-completion") }}>
        <p>This confirms the service, not the cash payment.</p>
      </Dialog>}
      {allowed.includes("REVIEW") && <form className="stack" method="post" onSubmit={event => {
        const form = fields(event);
        const rating = Number(value(form, "rating"));
        const comment = value(form, "comment").trim();
        const review = { rating, ...(comment ? { comment } : {}) };
        void action.run(async key => {
          try {
            await write("post", "/bookings/{id}/reviews", review, { id, key });
            result.reload();
            return "Review submitted.";
          } catch (error) {
            if (error instanceof Problem && error.status === 409) result.reload();
            throw error;
          }
        }, { id, review });
      }}>
        <h3>Leave a review</h3>
        <Field as="select" id="review-rating" name="rating" label="Rating" defaultValue="" required>
          <option value="" disabled>Choose a rating</option>
          {[5, 4, 3, 2, 1].map(rating => <option key={rating} value={rating}>{rating} / 5</option>)}
        </Field>
        <Field as="textarea" id="review-comment" name="comment" label="Comment (optional)" maxLength={1000} />
        <Button type="submit" busy={action.busy}>Submit review</Button>
      </form>}
      {!provider && row.offeringId && ["EXPIRED", "CANCELLED", "DECLINED"].includes(row.status) &&
        <a href={"/book/" + row.offeringId}>Choose another time</a>}
    </section>
    {showCash && <BookingSettlement key={`${row.id}:${row.version}`} row={row} provider={provider} reloadBooking={result.reload} />}
    <section className="booking-history stack">
      <h2>Booking history</h2>
      <Timeline events={row.history.map(entry => ({ label: stateLabel(entry.toStatus).toLowerCase(),
        detail: when(entry.occurredAt) + " Manila" + (entry.reason ? " · " + entry.reason : "") }))} />
    </section>
  </>;
}
