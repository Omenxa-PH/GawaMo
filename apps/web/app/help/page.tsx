import Link from "next/link";
import { CatalogPage } from "../../src/features/catalog/public-ui";

export default function Help() {
  return <CatalogPage>
    <h1>Help and safety</h1>
    <section className="panel stack">
      <h2>Booking or cash concern</h2>
      <p>Open the relevant booking to report a dispute. Support reviews the case; opening one does not issue a refund.</p>
      <div className="row"><Link prefetch={false} href="/bookings">Customer bookings</Link><Link prefetch={false} href="/provider/bookings">Provider bookings</Link></div>
    </section>
    <section className="panel stack">
      <h2>Immediate safety concern</h2>
      <p>GawaMo is not an emergency service. Contact local emergency services if someone is in immediate danger.</p>
    </section>
  </CatalogPage>;
}