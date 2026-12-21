"use client";

import type { ReactNode } from "react";
import { Area } from "../layout/brand";
import { Icon } from "./icon";

const pesos = new Intl.NumberFormat("en-PH", { style: "currency", currency: "PHP" });
const localTime = new Intl.DateTimeFormat("en-PH", {
  timeZone: "Asia/Manila", hour: "numeric", minute: "2-digit", hour12: true,
});

export function php(centavos: number) {
  if (!Number.isSafeInteger(centavos)) throw new RangeError("Expected integer centavos");
  return pesos.format(centavos / 100);
}

export function ManilaTime({ instant }: { instant: string }) {
  return <time dateTime={instant}>{localTime.format(new Date(instant))}</time>;
}

export function Avatar({ name, src }: { name: string; src?: string }) {
  return <span aria-hidden="true" className="avatar">
    {name.trim().slice(0, 1)}
    {src && <img src={src} alt="" width="48" height="48" onError={e => { e.currentTarget.hidden = true; }} />}
  </span>;
}

export function ServiceTile({ label, src, href }: { label: string; src: string; href: string }) {
  return <a className="tile" href={href}>
    <img src={src} alt="" width="400" height="250" />
    <span className="row">{label}<Icon name="arrow" /></span>
  </a>;
}

export function ProviderCard({ name, area, service, price, href, photo }: {
  name: string; area: string; service: string; price: string; href: string; photo?: string;
}) {
  return (
    <article className="panel stack">
      <div className="identity">
        <Avatar name={name} src={photo} />
        <div><h3><a href={href}>{name}</a></h3><Area>{area}</Area></div>
      </div>
      <div className="row">{service}<strong>{price}</strong></div>
    </article>
  );
}

export function SlotList({ instants, name, value, onChange }: {
  instants: string[]; name: string; value: string; onChange: (instant: string) => void;
}) {
  return (
    <fieldset>
      <legend>Start time (Manila)</legend>
      {instants.length === 0 && <p>No time slots available. Choose another date.</p>}
      <div className="choices">
        {instants.map(instant => (
          <label key={instant}>
            <input type="radio" name={name} checked={value === instant}
              value={instant} onChange={() => onChange(instant)} />
            <ManilaTime instant={instant} />
          </label>
        ))}
      </div>
    </fieldset>
  );
}

export function Timeline({ events }: { events: { label: string; detail: ReactNode }[] }) {
  return <ol className="timeline">
    {events.map(({ label, detail }) => <li key={label}><strong>{label}</strong><p>{detail}</p></li>)}
  </ol>;
}

export function MessageRow({ sender, status, children }: { sender: string; status: string; children: ReactNode }) {
  return <div className="message"><strong>{sender}</strong><p>{children}</p><small>{status}</small></div>;
}
