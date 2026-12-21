import { useState } from "react";
import { Badge, Button, Field, Feedback } from "../../src/components/ui/controls";
import { Dialog } from "../../src/components/ui/dialog";
import { SlotList, php } from "../../src/components/ui/service";

const appointments = [
  ["2 Feb · 9 AM", "Home cleaning", "Customer A", php(95000), "Pending"],
  ["2 Feb · 1 PM", "Deep cleaning", "Customer B", php(155000), "Confirmed"],
  ["3 Feb · 9 AM", "Home cleaning", "Customer C", php(95000), "Pending"],
];
const applications = [
  ["Application A", "Home cleaning", "1 Feb · 10 AM", "Submitted"],
  ["Application B", "Plumbing", "1 Feb · 11 AM", "Approved"],
  ["Application C", "Deep cleaning", "1 Feb · 1 PM", "Submitted"],
];

export function Queue({ admin = false }: { admin?: boolean }) {
  const rows = admin ? applications : appointments;
  const labels = admin ? ["Application", "Service", "Received", "Status"] :
    ["Start", "Service", "Customer", "Price", "Status"];
  const options = admin ? ["Submitted", "Approved"] : ["Pending", "Confirmed"];
  const [filter, setFilter] = useState("");
  return (
    <>
      <div className="row">
        <h1>{admin ? "Verifications" : "Booking requests"}</h1>
        <Field id="status" label="Status" as="select" value={filter} onChange={e => setFilter(e.target.value)}>
          <option value="">All statuses</option>
          {options.map(value => <option key={value}>{value}</option>)}
        </Field>
      </div>
      <p>Cabuyao, Laguna · February 2027 · Manila time</p>
      <div className={admin ? "queue applications" : "queue"}>
        <div className="queue-head" aria-hidden="true">
          {labels.map(label => <span key={label}>{label}</span>)}<span>Details</span>
        </div>
        {rows.filter(row => !filter || row.at(-1) === filter).map(row => (
          <article key={row[0]} aria-label={row[0]} className="queue-row">
            <dl>
              {row.map((value, i) => <div key={labels[i]}>
                <dt>{labels[i]}</dt>
                <dd>{i === row.length - 1 ?
                  <Badge tone={value === "Confirmed" || value === "Approved" ? "success" : "warning"}>{value}</Badge> : value}</dd>
              </div>)}
            </dl>
            {admin ? <a href={"/admin/verifications/" + row[0]?.slice(-1)}>View {row[0]}</a> :
              <Dialog trigger="View request" title={row[1]!}>
                <p>{row[0]} · Cabuyao · {row[3]}</p>
                <p>{row[2]} · {row[4]}</p>
                {row[4] === "Pending" && <Feedback>The exact address is private until confirmation.</Feedback>}
              </Dialog>}
          </article>
        ))}
      </div>
    </>
  );
}

export function Review() {
  const item = applications.find(row => row[0]?.endsWith(location.pathname.split("/").at(-1)!)) ?? applications[0]!;
  return (
    <>
      <a href="/admin/verifications">All verifications</a>
      <div className="row"><h1>{item[0]}</h1><Badge tone="warning">{item[3]}</Badge></div>
      <div className="columns">
        <section className="panel stack">
          <h2>Application details</h2>
          <dl className="facts">
            <dt>Service</dt><dd>{item[1]}</dd>
            <dt>Received</dt><dd>{item[2]} Manila</dd>
          </dl>
          <Feedback>Private documents are excluded from this preview.</Feedback>
        </section>
        <section className="panel stack">
          <h2>Review notes</h2>
          <Field id="reason" label="Reason for decision" hint="Explain what needs attention." as="textarea" />
          <p>Preview only. No decision will be saved.</p>
        </section>
      </div>
    </>
  );
}

export function Calendar() {
  const [date, setDate] = useState("2027-02-02");
  const [slot, setSlot] = useState("");
  return (
    <>
      <h1>Calendar</h1>
      <div className="columns">
        <section className="panel stack">
          <h2>Daily availability</h2>
          <Field id="date" type="date" label="Date" value={date} onChange={e => {
            setDate(e.target.value); setSlot("");
          }} />
          <SlotList name="slot" value={slot} onChange={setSlot}
            instants={date === "2027-02-02" ? ["2027-02-02T01:00:00Z", "2027-02-02T08:00:00Z"] : []} />
          {date !== "2027-02-02" && <Button variant="secondary" onClick={() => setDate("2027-02-02")}>Return to 2 February</Button>}
        </section>
        <section className="panel stack">
          <h2>On the schedule</h2>
          {date === "2027-02-02" ? <>
            <Badge tone="success">Confirmed</Badge>
            <strong>1–3 PM · Deep cleaning</strong><p>Cabuyao · Customer B</p>
          </> : <p>No bookings for this date.</p>}
        </section>
      </div>
    </>
  );
}
