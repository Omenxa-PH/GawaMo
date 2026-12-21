import Link from "next/link";
import { Problem } from "../../src/lib/api";
import { catalog, activeAreas, activeCategories, serviceHref } from "../../src/features/catalog/public-data";
import { CatalogError, CatalogPage, SearchFields, ServiceList } from "../../src/features/catalog/public-ui";

const keys = ["q", "areaId", "categoryId", "providerId", "priceMode", "cursor"] as const;

export default async function Services({ searchParams }: {
  searchParams: Promise<Record<string, string | string[] | undefined>>;
}) {
  const params = await searchParams;
  const filters: Record<string, string> = {};
  for (const key of keys) {
    const value = params[key];
    if (typeof value === "string" && value.trim()) filters[key] = value.trim();
  }
  const [areas, categories, results] = await Promise.allSettled([
    activeAreas(), activeCategories(), catalog("/offerings", filters),
  ]);
  const reset = { ...filters };
  delete reset.cursor;
  return <CatalogPage>
    <h1>Find services</h1>
    <div className="catalog-search">
      {areas.status === "fulfilled" && categories.status === "fulfilled" ?
        <SearchFields areas={areas.value} categories={categories.value} filters={filters} /> :
        <CatalogError href={serviceHref(reset)}>Service filters are temporarily unavailable.</CatalogError>}
      <section className="stack">
        <h2>{filters.providerId ? "Services from this provider" : "Service results"}</h2>
        {results.status === "fulfilled" ? <>
          <ServiceList items={results.value.items} areas={areas.status === "fulfilled" ? areas.value : []}
            empty={<p>Try a different search, area, category or price mode.</p>} />
          <div className="row">
            {filters.cursor && <a className="button secondary" href={serviceHref(reset)}>First page</a>}
            {results.value.nextCursor && <a className="button secondary" href={serviceHref({ ...reset, cursor: results.value.nextCursor })}>Next page</a>}
          </div>
        </> : results.reason instanceof Problem && results.reason.status === 400
          ? <div className="panel stack"><p>These search filters could not be used.</p><Link prefetch={false} href="/services">Reset search</Link></div>
          : <CatalogError href={serviceHref(filters)} />}
      </section>
    </div>
  </CatalogPage>;
}
