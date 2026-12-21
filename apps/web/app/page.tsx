import Link from "next/link";
import Image from "next/image";
import { Empty } from "../src/components/ui/controls";
import { catalog, activeAreas, serviceHref } from "../src/features/catalog/public-data";
import { CatalogError, CatalogHeader, SearchFields, ServiceList } from "../src/features/catalog/public-ui";

export const dynamic = "force-dynamic";

export default async function Home() {
  const [areas, categories, offerings] = await Promise.allSettled([
    activeAreas(), catalog("/categories"), catalog("/offerings", { limit: "6" }),
  ]);
  const ready = areas.status === "fulfilled" && categories.status === "fulfilled" && offerings.status === "fulfilled";
  return <>
    <CatalogHeader />
    <main id="content" tabIndex={-1}>
      <div className="wrap hero catalog-hero">
        <div className="intro">
          <h1>Home services in Cabuyao</h1>
          {areas.status === "fulfilled" ? <SearchFields areas={areas.value} /> : <Link className="button" prefetch={false} href="/services">Find services</Link>}
        </div>
        <Image className="hero-photo" src="/sweeping.webp" alt="Sweeping a wooden floor with a brush and dustpan"
          width={1200} height={900} unoptimized preload />
      </div>
      <div className="wrap frame stack catalog-main">
        {!ready ? <CatalogError href="/" /> : <>
          <section className="stack">
            <h2>Service categories</h2>
            {categories.value.items.length ? <ul className="catalog-categories">
              {categories.value.items.map(category => <li key={category.id}>
                <a className="panel" href={serviceHref({ categoryId: category.id })}>{category.label}</a>
              </li>)}
            </ul> : <Empty title="No active categories yet"><Link prefetch={false} href="/services">Browse the catalog</Link></Empty>}
          </section>
          <section className="stack">
            <h2>Latest services</h2>
            <ServiceList items={offerings.value.items} areas={areas.value} empty={<p>Check again when providers have published services.</p>} />
          </section>
        </>}
      </div>
    </main>
  </>;
}
