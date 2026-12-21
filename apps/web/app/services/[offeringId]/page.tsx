import Image from "next/image";
import Link from "next/link";
import { notFound } from "next/navigation";
import { Problem } from "../../../src/lib/api";
import { isCatalogId, catalog, activeAreas, activeCategories } from "../../../src/features/catalog/public-data";
import { Areas, BookingLink, CatalogError, CatalogPage, ProviderLink, ServicePrice } from "../../../src/features/catalog/public-ui";

export default async function Service({ params }: { params: Promise<{ offeringId: string }> }) {
  const { offeringId } = await params;
  if (!isCatalogId(offeringId)) notFound();
  const [item, areas, categories] = await Promise.allSettled([
    catalog("/offerings/{id}", {}, offeringId), activeAreas(), activeCategories(),
  ]);
  if (item.status === "rejected") {
    if (item.reason instanceof Problem && [400, 404].includes(item.reason.status)) notFound();
    return <CatalogPage><h1>Service details</h1><CatalogError href={"/services/" + encodeURIComponent(offeringId)} /></CatalogPage>;
  }
  const service = item.value;
  const category = categories.status === "fulfilled" ? categories.value.find(c => c.id === service.categoryId) : undefined;
  return <CatalogPage>
    <Link prefetch={false} href="/services">Browse services</Link>
    <div className="catalog-detail">
      <section className="stack">
        {category && <Link prefetch={false} href={`/services?categoryId=${category.id}`}>{category.label}</Link>}
        <h1>{service.title}</h1>
        {service.imageUrl && <Image unoptimized className="catalog-photo" src={service.imageUrl} alt="" width={640} height={360} />}
        <h2>About this service</h2>
        <p>{service.description}</p>
      </section>
      <section className="panel stack booking-summary">
        <h2>Service information</h2>
        <ProviderLink provider={service.provider} />
        <ServicePrice item={service} />
        {areas.status === "fulfilled" && <Areas ids={service.areaIds} areas={areas.value} />}
        <BookingLink item={service} />
      </section>
    </div>
  </CatalogPage>;
}
