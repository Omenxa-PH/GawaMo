import Image from "next/image";
import Link from "next/link";
import { notFound } from "next/navigation";
import { Problem } from "../../../src/lib/api";
import { isCatalogId, catalog, activeAreas, activeCategories } from "../../../src/features/catalog/public-data";
import { Areas, CatalogError, CatalogPage, ServicePrice } from "../../../src/features/catalog/public-ui";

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
    <h1>{service.title}</h1>
    {category && <p>{category.label}</p>}
    <div className="catalog-detail">
      <section className="panel stack">
        {service.imageUrl && <Image unoptimized className="catalog-photo" src={service.imageUrl} alt="" width={640} height={360} />}
        <h2>About this service</h2>
        <p>{service.description}</p>
      </section>
      <section className="panel stack">
        <h2>Service information</h2>
        <ServicePrice item={service} />
        {areas.status === "fulfilled" && <Areas ids={service.areaIds} areas={areas.value} />}
        <a href={"/professionals/" + service.provider.id}>{service.provider.publicName}</a>
        {service.priceMode === "FIXED" ?
          <a className="button" href={"/book/" + service.id}>Choose a time</a> :
          <a className="button" href={"/requests/new?categoryId=" + service.categoryId}>Request quotes</a>}
      </section>
    </div>
  </CatalogPage>;
}
