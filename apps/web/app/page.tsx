import Link from "next/link";
import Image from "next/image";
import { Icon } from "../src/components/ui/icon";
import { catalog, activeAreas, serviceHref } from "../src/features/catalog/public-data";
import { CatalogHeader } from "../src/features/catalog/catalog-header";
import { CatalogError, CatalogFooter, ServiceList } from "../src/features/catalog/public-ui";
import { ServiceSearch } from "../src/features/catalog/service-search";

export const dynamic = "force-dynamic";

export default async function Home({ searchParams }: { searchParams: Promise<{ priceMode?: string }> }) {
  const { priceMode } = await searchParams;
  const mode = priceMode === "FIXED" || priceMode === "QUOTE" ? priceMode : "";
  const [areas, categories, offerings] = await Promise.allSettled([
    activeAreas(), catalog("/categories"), catalog("/offerings", { limit: "6", ...(mode ? { priceMode: mode } : {}) }),
  ]);
  const areaList = areas.status === "fulfilled" ? areas.value : [];
  const categoryList = categories.status === "fulfilled" ? categories.value.items : [];
  const services = offerings.status === "fulfilled" ? offerings.value.items : [];
  return <>
    <CatalogHeader />
    <main id="content" tabIndex={-1}>
      <div className="catalog-hero">
        <Image className="discovery-photo" src="/sweeping.webp" alt="" width={1200} height={900} unoptimized preload />
        <div className="wrap discovery">
          <h1>Home services in Cabuyao</h1>
          <ServiceSearch areas={areaList} categories={categoryList} services={services.map(({ id, title, areaIds }) => ({ id, title, areaIds }))} />
        </div>
      </div>
      {categoryList.length > 0 && <div className="category-band">
        <nav className="wrap catalog-categories" aria-label="Service categories">
          <Link prefetch={false} href="/services"><Icon name="list" />All services</Link>
          {categoryList.map(category => <Link prefetch={false} key={category.id} href={serviceHref({ categoryId: category.id })}>
            {category.label}<Icon name="arrow" />
          </Link>)}
        </nav>
      </div>}
      <section className="wrap frame stack catalog-main" id="latest">
        <div className="row discovery-heading">
          <h2>Latest services</h2>
          <nav aria-label="Pricing" className="mode-picker">
            {[["", "All"], ["FIXED", "Fixed price"], ["QUOTE", "By quote"]].map(([value, name]) =>
              <Link key={value} prefetch={false} href={value ? `/?priceMode=${value}#latest` : "/#latest"}
                scroll={false} aria-current={value === mode ? "page" : undefined}>{name}</Link>)}
          </nav>
        </div>
        {(areas.status === "rejected" || categories.status === "rejected") && <CatalogError href="/">Some search options are unavailable.</CatalogError>}
        {categories.status === "fulfilled" && !categoryList.length && <p>No active categories yet.</p>}
        {offerings.status === "fulfilled" ? <ServiceList items={services} areas={areaList} empty={<>
          <p>{mode ? "No matching services are published yet." : "There are no published services in Cabuyao yet."}</p>
          <Link href={mode ? "/#latest" : "/help"} prefetch={false}>{mode ? "Show all prices" : "Booking help"}</Link>
        </>} /> : <CatalogError href="/" />}
        {offerings.status === "fulfilled" && offerings.value.nextCursor && <Link className="browse-more" prefetch={false}
          href={serviceHref(mode ? { priceMode: mode } : {})}>Browse all services <Icon name="arrow" /></Link>}
      </section>
    </main>
    <CatalogFooter />
  </>;
}
