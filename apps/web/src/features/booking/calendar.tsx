"use client";

import { useState } from "react";
import { Button, Feedback, Field } from "../../components/ui/controls";
import { Icon } from "../../components/ui/icon";
import { get, Problem, write, type Schema } from "../../lib/api";
import { useAction, useLoad } from "../identity/common";
import { BookingRows } from "./bookings";
import { today } from "./shared";

const weekdays = ["Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday"];
type Interval = Schema["LocalInterval"];
const hours = { startLocal: "09:00", endLocal: "17:00" };

function ordered<T extends Interval>(rows: T[]) {
  return rows.toSorted((left, right) => left.startLocal.localeCompare(right.startLocal));
}

function Hours({ name, rows, change }: { name: string; rows: Interval[]; change: (next: Interval[]) => void }) {
  return <>
    {rows.map((span, index) => <div className="row" key={index}>
      {(["startLocal", "endLocal"] as const).map(field => <Field key={field} id={`${name}-${index}-${field}`}
        label={field === "startLocal" ? "From" : "Until"} type="time" required value={span[field]}
        onChange={event => change(rows.with(index, { ...span, [field]: event.target.value }))} />)}
      <Button variant="secondary" onClick={() => change(rows.filter((_, position) => position !== index))}>Remove hours</Button>
    </div>)}
    <div className="row">{!rows.length && <span>Closed</span>}
      <Button variant="secondary" onClick={() => change([...rows, hours])}>Add hours</Button>
    </div>
  </>;
}

function Editor({ initial, reload, refreshBookings }: {
  initial: Schema["Schedule"]; reload: () => void; refreshBookings: () => void;
}) {
  const [saved, setSaved] = useState(initial);
  const [weekly, setWeekly] = useState(initial.weekly);
  const [dates, setDates] = useState(initial.overrides);
  const action = useAction();
  const dirty = weekly !== saved.weekly || dates !== saved.overrides;
  const stale = action.error instanceof Problem && action.error.code === "STALE_VERSION";
  const conflict = action.error instanceof Problem && action.error.code === "SLOT_UNAVAILABLE";
  return <form method="post" className="stack" onSubmit={event => {
    event.preventDefault();
    const input: Schema["EditSchedule"] = { expectedVersion: saved.version, weekly: ordered(weekly),
      overrides: dates.map(day => ({ ...day, intervals: ordered(day.intervals) })) };
    void action.run(async () => {
      const schedule = await write("put", "/providers/me/schedule", input).finally(refreshBookings);
      setSaved(schedule);
      setWeekly(schedule.weekly);
      setDates(schedule.overrides);
      return "Schedule saved.";
    }, input);
  }}>
    <section className="agenda stack">
      <h2>Weekly hours</h2>
      <p>Manila time. Hours must not overlap or run overnight.</p>
      <div className="weekly-hours">{weekdays.map((label, index) => {
        const dayOfWeek = index + 1;
        const intervals = weekly.filter(span => span.dayOfWeek === dayOfWeek);
        return <details key={label} onInvalidCapture={event => { event.currentTarget.open = true; }}>
          <summary><span>{label}</span>
            <small>{intervals.length ? intervals.map(span => `${span.startLocal.slice(0, 5)} - ${span.endLocal.slice(0, 5)}`).join(", ") : "Closed"}</small>
            <Icon name="plus" />
          </summary>
          <fieldset className="entry" aria-label={label} disabled={action.busy}>
            <Hours name={label} rows={intervals}
              change={rows => setWeekly([...weekly.filter(span => span.dayOfWeek !== dayOfWeek),
                ...rows.map(span => ({ ...span, dayOfWeek }))])} />
          </fieldset>
        </details>;
      })}</div>
    </section>
    <section className="panel stack">
      <h2>Date exceptions</h2>
      <p>These hours replace the weekly schedule for the whole day.</p>
      {dates.map((day, index) => {
        const past = saved.overrides.includes(day) && day.localDate < today();
        return <fieldset key={index} className="entry" disabled={past || action.busy}>
          <legend>Exception {index + 1}</legend>
          <Field id={`date-${index}`} label="Date" type="date" required min={today()} value={day.localDate}
            onChange={event => setDates(dates.with(index, { ...day, localDate: event.target.value }))} />
          <Hours name={`exception-${index}`} rows={day.intervals}
            change={intervals => setDates(dates.with(index, { ...day, intervals, closed: !intervals.length }))} />
          <Button variant="secondary" onClick={() => setDates(dates.filter((_, position) => position !== index))}>Remove exception</Button>
        </fieldset>;
      })}
      <Button variant="secondary" disabled={action.busy} onClick={() => setDates([...dates,
        { localDate: "", closed: true, intervals: [] }])}>Add date exception</Button>
    </section>
    {stale ? <Feedback tone="warning">The schedule changed elsewhere. <Button variant="secondary" onClick={reload}>
      Discard edits and reload</Button></Feedback> : conflict ?
      <Feedback tone="danger">These hours exclude a confirmed booking. Keep the reserved time open.</Feedback> :
      (action.error || !dirty) ? action.feedback : null}
    <Button type="submit" disabled={!dirty || stale} busy={action.busy}>Save schedule</Button>
  </form>;
}

export function Calendar() {
  const result = useLoad(signal => get("/providers/me/schedule", { signal }));
  const [revision, setRevision] = useState(0);
  if (!result.data) return result.fallback;
  return <>
    <h1>Schedule</h1>
    <section className="agenda stack">
      <h2>Confirmed bookings</h2>
      <BookingRows key={revision} provider status="CONFIRMED" compact />
    </section>
    <Editor initial={result.data} reload={result.reload} refreshBookings={() => setRevision(current => current + 1)} />
  </>;
}