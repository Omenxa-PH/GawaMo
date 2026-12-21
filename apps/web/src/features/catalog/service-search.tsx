"use client";

import Link from "next/link";
import { useState } from "react";
import { Icon } from "../../components/ui/icon";
import type { Schema } from "../../lib/api";
import { serviceHref } from "./public-data";

export function ServiceSearch({ areas, categories, services }: {
  areas: Schema["Area"][];
  categories: Schema["CatalogCategory"][];
  services: Pick<Schema["PublicOffering"], "id" | "title" | "areaIds">[];
}) {
  const [query, setQuery] = useState("");
  const [area, setArea] = useState("");
  const [open, setOpen] = useState(false);
  const term = query.trim().toLowerCase();
  const matches = categories.filter(category => category.label.toLowerCase().includes(term)).slice(0, 4);
  const serviceMatches = services.filter(item => (!area || item.areaIds.includes(area)) && item.title.toLowerCase().includes(term));
  const suggestions = Object.values(Object.groupBy(serviceMatches, item => item.title.trim().toLowerCase())).slice(0, 3);

  return <form action="/services" method="get" className="service-search" role="search" aria-label="Find services"
    onBlur={event => { if (!event.currentTarget.contains(event.relatedTarget)) setOpen(false); }}>
    <div className="search-query" onKeyDown={event => {
      if (!open) {
        if (event.key === "ArrowDown") setOpen(true);
        return;
      }
      if (event.key === "ArrowDown" || event.key === "ArrowUp") {
        const options = Array.from(event.currentTarget.querySelectorAll<HTMLElement>("input, a"));
        if (options.length < 2) return;
        event.preventDefault();
        const step = event.key === "ArrowDown" ? 1 : -1;
        const index = options.indexOf(event.target as HTMLElement);
        options[(index + step + options.length) % options.length]?.focus();
      }
      if (event.key === "Escape") {
        event.preventDefault();
        event.currentTarget.querySelector("input")?.focus();
        setOpen(false);
      }
    }}>
      <label className="search-control">
        <Icon name="search" />
        <span>Service</span>
        <input type="search" name="q" maxLength={100} autoComplete="off" placeholder="What do you need?"
          value={query} onFocus={() => setOpen(true)} onChange={event => { setQuery(event.target.value); setOpen(true); }} />
      </label>
      {open && (matches.length > 0 || suggestions.length > 0) && <div className="search-suggestions" role="group" aria-label="Search suggestions">
        {matches.map(item => <Link prefetch={false} key={item.id} href={serviceHref({ categoryId: item.id, ...(area ? { areaId: area } : {}) })}>
          <Icon name="list" />{item.label}<small>Category</small>
        </Link>)}
        {suggestions.map(group => {
          const item = group?.[0];
          if (!item) return null;
          const multiple = group.length > 1;
          const href = multiple ? serviceHref({ q: item.title, ...(area ? { areaId: area } : {}) }) : `/services/${item.id}`;
          return <Link prefetch={false} key={item.id} href={href}>
            <Icon name="arrow" />{item.title}<small>{multiple ? "All matches" : "Service"}</small>
          </Link>;
        })}
      </div>}
    </div>
    <label className="search-control search-area">
      <Icon name="pin" /><span>Service area</span>
      <select name="areaId" value={area} onChange={event => setArea(event.target.value)}>
        <option value="">All areas</option>
        {areas.map(item => <option value={item.id} key={item.id}>{item.label}, {item.province}</option>)}
      </select>
    </label>
    <button className="button" type="submit">Find services <Icon name="arrow" /></button>
  </form>;
}