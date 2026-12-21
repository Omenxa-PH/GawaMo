import Image from "next/image";
import type { ReactNode } from "react";
import type { Schema } from "../../lib/api";
import { Masthead, Area } from "../../components/layout/brand";
import { Badge, Empty, Field } from "../../components/ui/controls";
import { php } from "../../lib/money";

export function CatalogHeader() {
  return <Masthead><nav className="row" aria-label="Public navigation">
    <a href="/">Home</a><a href="/services">Find services</a><a href="/login">Log in</a>
  </nav></Masthead>;
}

export function SearchFields({ areas, categories, filters = {} }: {
  areas: Schema["Area"][];
  categories?: Schema["CatalogCategory"][];
  filters?: Record<string, string>;
}) {
  return <form className="panel stack" action="/services" method="get" aria-label="Find services">
    {filters.providerId && <input type="hidden" name="providerId" value={filters.providerId} />}
    <Field id="q" name="q" label="What do you need?" type="search" maxLength={100} defaultValue={filters.q} />
    <Field as="select" id="areaId" name="areaId" label="Service area" defaultValue={filters.areaId ?? ""}>
      <option value="">All active areas</option>
      {areas.map(area => <option key={area.id} value={area.id}>{area.label}, {area.province}</option>)}
    </Field>
    {categories && <>
      <Field as="select" id="categoryId" name="categoryId" label="Category" defaultValue={filters.categoryId ?? ""}>
        <option value="">All categories</option>
        {categories.map(category => <option key={category.id} value={category.id}>{category.label}</option>)}
      </Field>
      <Field as="select" id="priceMode" name="priceMode" label="Price mode" defaultValue={filters.priceMode ?? ""}>
        <option value="">All price modes</option>
        <option value="FIXED">Fixed price</option><option value="QUOTE">Quote required</option>
      </Field>
    </>}
    <button className="button primary" type="submit">Find services</button>
    {categories && <a href="/services">Clear filters</a>}
  </form>;
}

export function Areas({ ids, areas }: { ids: string[]; areas: Schema["Area"][] }) {
  const names = areas.filter(area => ids.includes(area.id)).map(area => area.label + ", " + area.province);
  return names.length ? <Area>{names.join(" · ")}</Area> : null;
}

export function ServicePrice({ item }: { item: Pick<Schema["PublicOffering"], "fixedPriceCentavos" | "durationMinutes"> }) {
  return <div className="row">
    <strong>{item.fixedPriceCentavos === null ? "Quote required" : php(item.fixedPriceCentavos)}</strong>
    {item.durationMinutes && <span>{item.durationMinutes} min</span>}
  </div>;
}

export function ServiceList({ items, areas, empty }: {
  items: Schema["PublicOffering"][]; areas: Schema["Area"][]; empty: ReactNode;
}) {
  if (!items.length) return <Empty title="No services found">{empty}</Empty>;
  return <div className="catalog-list">
    {items.map(item => <article className="panel stack catalog-card" key={item.id}>
      {item.imageUrl && <Image unoptimized className="catalog-photo" src={item.imageUrl} alt="" width={480} height={270} loading="lazy" />}
      <h3><a href={"/services/" + item.id}>{item.title}</a></h3>
      <p><a href={"/professionals/" + item.provider.id}>{item.provider.publicName}</a></p>
      <Areas ids={item.areaIds} areas={areas} />
      <ServicePrice item={item} />
    </article>)}
  </div>;
}

export function ProviderTrust({ provider }: { provider: Schema["CatalogProvider"] }) {
  return <>
    <Badge tone="success">Test identity reviewed</Badge>
    <p>GawaMo reviewed this profile’s synthetic identity evidence.</p>
    {provider.reviewCount > 0 && provider.averageRating !== null ?
      <p>{new Intl.NumberFormat("en-PH", { maximumFractionDigits: 1 }).format(provider.averageRating)} / 5 · {provider.reviewCount} reviews</p>
      : <p>No reviews yet.</p>}
  </>;
}

export function CatalogPage({ children }: { children: ReactNode }) {
  return <><CatalogHeader /><main className="wrap frame stack catalog-main" id="content" tabIndex={-1}>{children}</main></>;
}

export function CatalogError({ href, children }: { href: string; children?: ReactNode }) {
  return <div className="notice danger" role="alert"><div className="stack">
    <p>{children ?? "GawaMo couldn’t load the catalog. Try again in a moment."}</p>
    <a href={href}>Try again</a>
  </div></div>;
}
