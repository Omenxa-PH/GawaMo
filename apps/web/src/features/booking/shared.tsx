"use client";

import { useState } from "react";
import { Badge, Button, Field } from "../../components/ui/controls";
import { get, type Schema } from "../../lib/api";
import { fields, value } from "../identity/common";

const date = new Intl.DateTimeFormat("en-PH", { timeZone: "Asia/Manila", day: "numeric", month: "short", year: "numeric" });
const time = new Intl.DateTimeFormat("en-PH", { timeZone: "Asia/Manila", hour: "numeric", minute: "2-digit", hour12: true });

export function today() {
  return new Intl.DateTimeFormat("sv-SE", { timeZone: "Asia/Manila" }).format(new Date());
}
export function instant(local: string) { return new Date(local + "+08:00").toISOString(); }
export function when(utc: string) {
  const day = new Date(utc);
  return date.format(day) + " · " + time.format(day);
}
export function range(start: string, end: string) {
  const finish = new Date(end);
  return when(start) + " – " + (date.format(new Date(start)) === date.format(finish) ? time.format(finish) : when(end)) + " Manila";
}
export function stateLabel(status: string) { return status[0] + status.slice(1).toLowerCase().replaceAll("_", " "); }

export function State({ status }: { status: string }) {
  return <Badge tone={["CONFIRMED", "BOOKED", "ACCEPTED", "COMPLETED", "RESOLVED"].includes(status) ? "success" : status === "PENDING" ? "warning" : "neutral"}>
    {stateLabel(status)}
  </Badge>;
}
export function ServiceAddress({ address }: { address: Schema["Address"] }) {
  return <p><strong>{address.label}</strong> · {[address.line1, address.line2, address.postalCode].filter(Boolean).join(", ")}</p>;
}

type OptionPath = "/me/addresses" | "/providers/me/offerings" | "/areas";
export function options<P extends OptionPath>(path: P, signal: AbortSignal): Promise<Awaited<ReturnType<typeof get<P>>>["items"]>;
export async function options(path: OptionPath, signal: AbortSignal) {
  const first = await get(path, { signal, query: { limit: "50" } });
  const items = [...first.items];
  let cursor = first.nextCursor;
  while (cursor) {
    const page = await get(path, { signal, query: { limit: "50", cursor } });
    items.push(...page.items);
    cursor = page.nextCursor;
  }
  return items;
}

export function AddressSelect({ list, areas }: { list: Schema["Address"][]; areas: Schema["Area"][] }) {
  const [selected, setSelected] = useState("");
  const address = list.find(item => item.id === selected) ?? list[0];
  if (!address) return <a href="/account/addresses">Add a service address</a>;
  return <div>
    <Field as="select" id="address" name="address" label="Service address" required
      value={address.id} onChange={event => setSelected(event.target.value)}
      hint="Only your confirmed provider gets the exact address.">
      {list.map(item => <option key={item.id} value={item.id}>
        {item.label} · {areas.find(area => area.id === item.areaId)?.label}
      </option>)}
    </Field>
    <p aria-live="polite">{[address.line1, address.line2, address.postalCode].filter(Boolean).join(", ")}</p>
  </div>;
}

export function Reason({ label, busy, submit }: { label: string; busy: boolean; submit: (reason: string) => void }) {
  const [open, setOpen] = useState(false);
  if (!open) return <Button variant="secondary" disabled={busy} onClick={() => setOpen(true)}>{label}</Button>;
  return <form className="stack" method="post" onSubmit={event => {
    const reason = value(fields(event), "reason").trim();
    if (reason) submit(reason);
  }}>
    <Field as="textarea" name="reason" id="reason" label="Reason" maxLength={500} required
      hint="Leave out private addresses and contact details." />
    <div className="row">
      <Button variant="secondary" disabled={busy} onClick={() => setOpen(false)}>Go back</Button>
      <Button type="submit" variant="danger" busy={busy}>{label === "Cancel booking" ? "Confirm cancellation" : label}</Button>
    </div>
  </form>;
}

export function usePager() {
  const [cursor, setCursor] = useState("");
  return {
    cursor, query: cursor ? { cursor } : {} as Record<string, string>, first: () => setCursor(""),
    links: (next: string | null) => (cursor || next) && <div className="row">
      {cursor && <Button variant="secondary" onClick={() => setCursor("")}>First page</Button>}
      {next && <Button variant="secondary" onClick={() => setCursor(next)}>Next page</Button>}
    </div>,
  };
}
