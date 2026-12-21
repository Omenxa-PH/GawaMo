"use client";

import { useState } from "react";
import { useSearchParams } from "next/navigation";
import { Button, ChoiceBar, Empty, Feedback, Field } from "../../components/ui/controls";
import { Dialog } from "../../components/ui/dialog";
import { Icon } from "../../components/ui/icon";
import { php } from "../../lib/money";
import { get, Problem, write, type Schema } from "../../lib/api";
import { categoryOptions, cents } from "../catalog/management";
import { fields, useAction, useLoad, value } from "../identity/common";
import { OpenThread } from "../messaging/communication";
import { BookingRows } from "./bookings";
import { AddressSelect, instant, options, range, Reason, ServiceAddress, State, usePager, when } from "./shared";

export function NewRequest() {
  const category = useSearchParams().get("categoryId");
  const data = useLoad(signal => Promise.all([categoryOptions(signal), options("/me/addresses", signal), options("/areas", signal)]));
  const action = useAction();
  if (!data.data) return data.fallback;
  const [categories, addresses, areas] = data.data;
  const active = addresses.filter(address => areas.some(area => area.id === address.areaId));
  return <>
    <h1>Request quotes</h1>
    {!active.length ? <Empty title="Add a service address first"><a href="/account/addresses">Manage addresses</a></Empty> :
      !categories.length ? <Empty title="No service categories available"><a href="/services">Browse services</a></Empty> :
      <form className="panel stack" method="post" onSubmit={event => {
        const data = fields(event);
        const input: Schema["NewJobRequest"] = { categoryId: value(data, "category"), addressId: value(data, "address"),
          description: value(data, "description").trim(), windowStart: instant(value(data, "start")), windowEnd: instant(value(data, "end")) };
        void action.run(async key => {
          if (input.windowEnd <= input.windowStart || Date.parse(input.windowStart) <= Date.now()) throw new Problem("INVALID_INPUT", 400);
          const request = await write("post", "/job-requests", input, { key });
          location.assign("/requests/" + request.id);
        }, input);
      }}>
        <p>Matching providers can offer a price and a time. You decide which quote to accept.</p>
        <Field as="select" id="category" name="category" label="Service category" defaultValue={category ?? ""} required>
          <option value="" disabled>Choose a service</option>
          {categories.map(c => <option key={c.id} value={c.id}>{c.label}</option>)}
        </Field>
        <AddressSelect list={active} areas={areas} />
        <Field as="textarea" id="description" label="Describe the work" name="description" required maxLength={2000}
          hint="Providers can read this description. Leave out your name, contact details and exact address." />
        <p>Choose a future window in Manila time. Allow room for the whole service.</p>
        <div className="two-fields">
          <Field type="datetime-local" id="start" label="Earliest start" name="start" required />
          <Field type="datetime-local" id="end" label="Latest finish" name="end" required />
        </div>
        {action.feedback}
        <Button type="submit" busy={action.busy}>Post request</Button>
      </form>}
  </>;
}

export function ProviderQueue() {
  const [direct, setDirect] = useState(true);
  return <>
    <h1>Job queue</h1>
    <div className="work-switch" role="group" aria-label="Request type">
      <Button aria-pressed={direct} onClick={() => setDirect(true)}><Icon name="calendar" />Direct requests</Button>
      <Button aria-pressed={!direct} onClick={() => setDirect(false)}><Icon name="chat" />Quote requests</Button>
    </div>
    {direct ? <section className="agenda stack">
      <h2>Awaiting your response</h2>
      <BookingRows provider status="PENDING" />
    </section> : <JobList provider />}
  </>;
}

export function JobList({ provider = false }: { provider?: boolean }) {
  const pager = usePager();
  const jobs = useLoad(signal => Promise.all([
    get("/job-requests", { signal, query: { ...pager.query, as: provider ? "provider" : "customer" } }),
    options("/areas", signal), categoryOptions(signal),
  ]), pager.cursor);
  if (!jobs.data) return jobs.fallback;
  const [page, areas, categories] = jobs.data;
  return <>
    {!provider && <div className="row"><h1>My requests</h1><a className="button" href="/requests/new">Request quotes</a></div>}
    <section className="agenda stack">
      <h2>{provider ? "Open requests in your area" : "Quote requests"}</h2>
      {!page.items.length && <p>{provider ? "No matching jobs. Check your published quote services and service areas." :
        "You haven’t posted any requests yet."}</p>}
      {page.items.map(job => <article key={job.id} className="request-entry stack">
        <div className="row"><h3><a href={(provider ? "/provider" : "") + "/requests/" + job.id}>
          {categories.find(c => c.id === job.categoryId)?.label ?? "Service request"} · {areas.find(a => a.id === job.areaId)?.label ?? "Service area"}
        </a></h3><State status={job.status} /></div>
        <p>{job.description}</p>
        <p className="identity"><Icon name="calendar" />{range(job.windowStart, job.windowEnd)}</p>
        {job.quoteCount !== undefined && <strong>{job.quoteCount} {job.quoteCount === 1 ? "quote" : "quotes"}</strong>}
        {job.status === "OPEN" && <small>Expires {when(job.expiresAt)} Manila</small>}
      </article>)}
      {pager.links(page.nextCursor)}
    </section>
  </>;
}

function QuoteForm({ job, reload }: { job: Schema["JobRequest"]; reload: () => void }) {
  const service = useLoad(signal => options("/providers/me/offerings", signal));
  const action = useAction();
  if (!service.data) return service.fallback;
  const eligible = service.data.filter(o => o.status === "PUBLISHED" && o.priceMode === "QUOTE"
    && o.categoryId === job.categoryId && o.areaIds.includes(job.areaId));
  if (!eligible.length) return <Feedback>There’s no matching published service. <a href="/provider/offerings">Check offerings</a></Feedback>;
  return <form className="panel stack" method="post" onSubmit={event => {
    const data = fields(event);
    const values = Object.fromEntries(data);
    void action.run(async key => {
      const input: Schema["NewQuote"] = { offeringId: value(data, "offering"), amountCentavos: cents(value(data, "price")),
        scope: value(data, "scope").trim(), startAt: instant(value(data, "start")), endAt: instant(value(data, "end")) };
      await write("post", "/job-requests/{id}/quotes", input, { id: job.id, key });
      reload();
    }, values);
  }}>
    <h2>Offer a quote</h2>
    <Field as="select" id="offering" name="offering" label="Service" required>
      {eligible.map(o => <option key={o.id} value={o.id}>{o.title}</option>)}
    </Field>
    <Field id="price" name="price" label="Quote amount (PHP)" type="number" min="0.01" max="100000" step="0.01" required />
    <Field as="textarea" id="scope" name="scope" label="What’s included" maxLength={2000} required />
    <p>Use your available hours in Manila. Start on the hour or half-hour and finish the same day in 15-minute increments.</p>
    <div className="two-fields">
      <Field type="datetime-local" id="start" label="Start time" name="start" step={1800} required />
      <Field type="datetime-local" id="end" label="Finish time" name="end" step={900} required />
    </div>
    {action.feedback}
    <Button type="submit" busy={action.busy}>Send quote</Button>
  </form>;
}

export function JobDetail({ id, provider }: { id: string; provider: boolean }) {
  const action = useAction();
  const pager = usePager();
  const [sort, setSort] = useState("");
  const result = useLoad(async signal => {
    const job = await get("/job-requests/{id}", { id, signal }).catch(error => {
      if (provider && error instanceof Problem && error.status === 404) return undefined;
      throw error;
    });
    const [quotes, areas, categories] = await Promise.all([
      get("/job-requests/{id}/quotes", { id, signal, query: pager.query }), options("/areas", signal), categoryOptions(signal),
    ]);
    return { job, quotes, areas, categories };
  }, id + pager.cursor);
  if (!result.data) return result.fallback;
  const { job, quotes, areas, categories } = result.data;
  const ordered = sort === "price" ? quotes.items.toSorted((first, second) => first.amountCentavos - second.amountCentavos) :
    sort === "time" ? quotes.items.toSorted((first, second) => Date.parse(first.startAt) - Date.parse(second.startAt)) : quotes.items;
  if (provider && job?.address) return <a href={"/requests/" + id}>Open your own customer request</a>;
  const reload = () => { pager.first(); result.reload(); };
  function decide(q: Schema["Quote"], accept: boolean) {
    void action.run(async key => {
      const options = { id: q.id, key };
      try {
        if (accept && job) {
          const booking = await write("post", "/quotes/{id}/accept",
            { expectedVersion: q.version, requestVersion: job.version }, options);
          location.assign("/bookings/" + booking.id);
        } else if (!accept) {
          await write("post", "/quotes/{id}/withdraw", { expectedVersion: q.version }, options);
          reload();
        }
      } catch (error) {
        if (error instanceof Problem && error.status === 409) reload();
        throw error;
      }
    }, { id: q.id, version: q.version, request: job?.version, accept });
  }
  return <>
    <a href={provider ? "/provider/requests" : "/requests"}>{provider ? "Back to job queue" : "My requests"}</a>
    <h1>{provider ? "Quote request" : "Compare quotes"}</h1>
    {job ? <section className="panel stack">
      <div className="row"><h2>{categories.find(c => c.id === job.categoryId)?.label ?? "Service request"}</h2>
        <State status={job.status} /></div>
      <p>{areas.find(a => a.id === job.areaId)?.label} · {range(job.windowStart, job.windowEnd)}</p>
      <strong>{job.description}</strong>
      {job.address && <ServiceAddress address={job.address} />}
      {job.status === "OPEN" && <small>Request expires {when(job.expiresAt)} Manila</small>}
      {job.status === "BOOKED" && <a href="/bookings">View my bookings</a>}
      {job.allowedActions.includes("CLOSE") && <Reason label="Close request" busy={action.busy} submit={reason => {
        const body = { expectedVersion: job.version, reason };
        void action.run(async key => {
          await write("post", "/job-requests/{id}/close", body, { id, key });
          reload();
        }, body);
      }} />}
    </section> : <Feedback>Request details are no longer available. You can still view your own quotes.</Feedback>}
    {action.feedback}
    {provider && job?.allowedActions.includes("SUBMIT_QUOTE") && <QuoteForm job={job} reload={reload} />}
    <section className="stack">
      <div className="row"><h2>{provider ? "Your quotes" : "Provider quotes"}</h2>
        <Button variant="secondary" disabled={action.busy} onClick={reload}>Refresh quotes</Button></div>
      {!quotes.items.length && <p>No quotes yet.</p>}
      {!provider && quotes.items.length > 1 && <ChoiceBar label="Sort quotes on this page" value={sort} onChange={setSort}
        options={[["", "Default"], ["price", "Lowest price"], ["time", "Earliest start"]]} />}
      <div className="quote-grid">
        {ordered.map(q => <article key={q.id} className="panel stack">
          <div className="row"><h3>{q.provider.publicName}</h3><State status={q.status} /></div>
          <strong className="quote-price">{php(q.amountCentavos)}</strong>
          <p>{range(q.startAt, q.endAt)}</p>
          <p>{q.scope}</p>
          {q.status === "SUBMITTED" && <small>Quote expires {when(q.expiresAt)} Manila</small>}
          {job?.status === "OPEN" && q.status === "SUBMITTED" && <OpenThread target={{ requestId: id, providerId: q.provider.id }} />}
          {q.status === "SUBMITTED" && !q.allowedActions.length && <p>Currently unavailable. Refresh to check again.</p>}
          {!action.busy && q.allowedActions.includes("WITHDRAW") && <Dialog trigger="Withdraw quote" title="Withdraw this quote?"
            confirm={{ label: "Confirm withdrawal", action: () => decide(q, false) }}><p>You may submit a new quote while the request is open.</p></Dialog>}
          {!action.busy && job && q.allowedActions.includes("ACCEPT") && <Dialog trigger="Accept quote" title="Confirm this booking?"
            confirm={{ label: "Confirm booking", action: () => decide(q, true) }}>
            <strong>{q.provider.publicName} · {php(q.amountCentavos)}</strong>
            <p>{range(q.startAt, q.endAt)}</p>
            <p>This reserves the time, shares your address with this provider and rejects other open quotes.</p>
          </Dialog>}
        </article>)}
      </div>
      {pager.links(quotes.nextCursor)}
    </section>
  </>;
}
