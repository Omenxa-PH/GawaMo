import { useState, useSyncExternalStore } from "react";
import { Area } from "../../src/components/layout/brand";
import { Badge, Button, Empty, Feedback, Field, LoadMore, Skeleton } from "../../src/components/ui/controls";
import { Dialog } from "../../src/components/ui/dialog";
import { Icon } from "../../src/components/ui/icon";
import { Avatar, MessageRow, ProviderCard, ServiceTile, SlotList, Timeline, php } from "../../src/components/ui/service";

const samples = [
  { name: "Studio A", service: "Home cleaning", image: "/sweeping.webp", price: php(95000), mode: "Fixed" },
  { name: "Studio B", service: "Plumbing", image: "/6419128.webp", price: "Quote required", mode: "Quote" },
  { name: "Studio C", service: "Deep cleaning", image: "/6195275.webp", price: php(155000), mode: "Fixed" },
];
const query = new URLSearchParams(location.search);
const search = query.get("q") ?? "";
const mode = query.get("mode") ?? "";
const selected = samples.find(item => item.service === search) ?? samples[0]!;
const fixed = selected.mode === "Fixed" ? selected : samples[0]!;
const profile = (service: string) => "/professionals/sample?q=" + encodeURIComponent(service);

function SearchForm() {
  return (
    <form className="search" action="/services" role="search">
      <Field id="query" type="search" name="q" label="What do you need?" defaultValue={search} />
      <Field id="area" as="select" label="Service area"><option>Cabuyao, Laguna</option></Field>
      {mode && <input type="hidden" name="mode" value={mode} />}
      <Button type="submit"><Icon name="search" />Find services</Button>
    </form>
  );
}

export function Explore() {
  return (
    <>
      <section className="finder stack">
        <h1>Find a service</h1>
        <SearchForm />
      </section>
      <h2>Browse by service</h2>
      <div className="tiles">
        {samples.map(item => <ServiceTile key={item.service} label={item.service} src={item.image}
          href={"/services?q=" + encodeURIComponent(item.service)} />)}
      </div>
      <h2>Professionals in Cabuyao</h2>
      <div className="results">
        {samples.slice(0, 2).map(item => <ProviderCard key={item.name} {...item} area="Cabuyao" href={profile(item.service)} />)}
      </div>
    </>
  );
}

const desktop = window.matchMedia("(min-width: 1024px)");
function watchWidth(update: () => void) {
  desktop.addEventListener("change", update);
  return () => desktop.removeEventListener("change", update);
}

function Filters() {
  return <form action="/services" className="stack">
    <input type="hidden" name="q" value={search} />
    <Field id="mode" as="select" label="Pricing" name="mode" defaultValue={mode}>
      <option value="">All prices</option><option>Fixed</option><option>Quote</option>
    </Field>
    <Button type="submit" variant="secondary">Apply filters</Button>
    <a href="/services">Reset search</a>
  </form>;
}

export function Search() {
  const [more, setMore] = useState(false);
  const results = samples.filter(item => item.service.toLowerCase().includes(search.trim().toLowerCase())
    && (!mode || item.mode === mode));
  const wide = useSyncExternalStore(watchWidth, () => desktop.matches);
  return (
    <>
      <h1>Services in Cabuyao</h1>
      <SearchForm />
      <div className="browse">
        <aside>
          {wide ? <Filters /> :
            <Dialog drawer title="Filter services" trigger={<><Icon name="filter" /> Filters</>}><Filters /></Dialog>}
        </aside>
        <div className="stack">
          {results.length ? <>
            <h2>{search ? "Results for “" + search + "”" : "All services"}</h2>
            <div className="results">
              {results.slice(0, more ? results.length : 2).map(item =>
                <ProviderCard key={item.name} {...item} area="Cabuyao" href={profile(item.service)} />)}
            </div>
            {results.length > 2 && !more && <LoadMore busy={false} onClick={() => setMore(true)} />}
          </> : <Empty title="No matching services"><a href="/services">Clear search and filters</a></Empty>}
        </div>
      </div>
    </>
  );
}

export function Professional() {
  return (
    <>
      <a href="/services">All services</a>
      <div className="columns">
        <div className="stack">
          <img className="feature" src={selected.image} alt="" />
          <div className="identity">
            <Avatar name={selected.name} />
            <div><h1>{selected.name}</h1><Area>Cabuyao, Laguna</Area></div>
          </div>
          <p>Residential {selected.service.toLowerCase()} in Cabuyao.</p>
        </div>
        <aside className="panel stack summary">
          <h2>{selected.service}</h2>
          <strong>{selected.price}</strong>
          {selected.mode === "Fixed" ? <>
            <p>Two hours · Cash paid directly to the provider</p>
            <a className="button" href={"/book/sample?q=" + encodeURIComponent(selected.service)}>Choose a time</a>
          </> : <a href="/requests/sample">Compare sample quotes</a>}
        </aside>
      </div>
    </>
  );
}

export function Login() {
  const [invalid, setInvalid] = useState(true);
  return (
    <div className="panel stack narrow">
      <h1>Log in</h1>
      <Feedback tone="danger">We couldn’t log you in. Check your email and password.</Feedback>
      <form className="stack" onSubmit={e => e.preventDefault()}>
        <Field label="Email" id="email" type="email" autoComplete="username" defaultValue="example"
          error={invalid ? "Enter a complete email address." : undefined}
          onChange={event => setInvalid(!event.currentTarget.validity.valid)} required />
        <Field label="Password" id="password" type="password" autoComplete="current-password" required />
        <p>Form preview only. Don’t enter real credentials.</p>
      </form>
    </div>
  );
}

export function Booking({ conflict = false }: { conflict?: boolean }) {
  const [lost, setLost] = useState(conflict ? "2027-02-02T01:00:00Z" : "");
  const [slot, setSlot] = useState(conflict ? "" : "2027-02-02T01:00:00Z");
  const [day, setDay] = useState("2027-02-02");
  const slots = ["01", "03", "06"].map(hour => day + "T" + hour + ":00:00Z").filter(time => time !== lost);
  const [reviewed, setReviewed] = useState(false);
  return (
    <>
      <h1>Request booking</h1>
      <div className="columns">
        <div className="panel stack">
          <Field id="address" label="Service address" as="select" hint="Shared with the provider only after confirmation.">
            <option>Home · Cabuyao</option>
          </Field>
          <Field type="date" label="Date" id="date" value={day} onChange={e => {
            setDay(e.target.value); setSlot(""); setReviewed(false);
          }} />
          {lost && !slot && day === "2027-02-02" && <Feedback tone="warning">That time is no longer available. Choose a different time.</Feedback>}
          <SlotList name="start" value={slot} onChange={value => { setSlot(value); setReviewed(false); }}
            instants={day === "2027-02-02" ? slots : []} />
          <Field id="notes" label="Notes (optional)" as="textarea" defaultValue="Please bring a floor brush." />
        </div>
        <aside className="panel stack summary">
          <h2>{fixed.service}</h2>
          <p>{fixed.name} · Two hours</p>
          <div className="row">Total<strong>{fixed.price}</strong></div>
          <p>Pay the provider directly in cash. The provider must confirm your request.</p>
          {slot && <Dialog title="Review your time" trigger="Review request" confirm={{
            label: "Preview slot conflict", action: () => { setLost(slot); setSlot(""); setReviewed(true); document.getElementById("date")?.focus(); },
          }}>
            <p>2 February 2027 · {new Date(slot).toLocaleTimeString("en-PH", {
              timeZone: "Asia/Manila", hour: "numeric", minute: "2-digit",
            })} Manila · {fixed.price}</p>
            <p>This preview sends no request.</p>
          </Dialog>}
          {reviewed && <small>Your notes are still here. Pick another time to continue.</small>}
        </aside>
      </div>
    </>
  );
}

export function Quotes() {
  return (
    <>
      <h1>Compare quotes</h1>
      <p>Kitchen sink leak · Cabuyao · All times in Manila</p>
      <div className="results">
        {["Studio B", "Studio D"].map((name, index) => (
          <article className="panel stack" key={name}>
            <h2>{name}</h2>
            <dl className="facts">
              <dt>Amount</dt><dd>{php(index ? 120000 : 105000)}</dd>
              <dt>Schedule</dt><dd>2 Feb · {index ? "1–3 PM" : "9–11 AM"}</dd>
              <dt>Scope</dt><dd>{index ? "Replace drain and seal" : "Replace seal only"}</dd>
              <dt>Expires</dt><dd>1 Feb · 6 PM</dd>
            </dl>
            <Dialog trigger="View profile" title={name}><Area>Cabuyao</Area><p>Residential plumbing</p></Dialog>
          </article>
        ))}
      </div>
    </>
  );
}

export function Messages() {
  return (
    <div className="narrow stack">
      <h1>Messages</h1>
      <section className="panel stack">
        <h2>Home cleaning</h2>
        <MessageRow sender="Studio A" status="9:30 AM · Manila">Do you need us to bring a vacuum?</MessageRow>
        <MessageRow sender="You" status="Not sent">Yes, please bring one.</MessageRow>
        <Feedback tone="warning">You’re offline. Nothing will be sent automatically.</Feedback>
        <Field id="reply" as="textarea" label="Message" defaultValue="Yes, please bring one." />
      </section>
    </div>
  );
}

export function States() {
  const [retry, setRetry] = useState(false);
  return (
    <div className="narrow stack">
      <h1>Feedback states</h1>
      <Feedback tone="warning">You’re offline. Check your connection.</Feedback>
      <Skeleton label="Loading services…" />
      <Empty title="No bookings yet"><a href="/">Explore services</a></Empty>
      {retry ? <Feedback toast tone="success">Example list restored.</Feedback> :
        <Feedback tone="danger">Services didn’t load. <Button variant="secondary" onClick={() => setRetry(true)}>Try again</Button></Feedback>}
      <Feedback>Your session expired. <a href="/login">Log in again</a></Feedback>
      <Feedback tone="danger">You don’t have access to this page.</Feedback>
      <div className="row"><Badge tone="warning">Pending</Badge><Button busy>Checking…</Button></div>
      <div className="panel stack"><h2>Booking history</h2>
        <Timeline events={[{ label: "Requested", detail: "1 Feb · 9 AM" }, { label: "Confirmed", detail: "1 Feb · 11 AM" }]} />
      </div>
    </div>
  );
}
