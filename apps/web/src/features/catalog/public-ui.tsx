import Image from "next/image";
import Link from "next/link";
import type { ReactNode } from "react";
import type { Schema } from "../../lib/api";
import { Area } from "../../components/layout/brand";
import { Icon } from "../../components/ui/icon";
import { Dialog } from "../../components/ui/dialog";
import { Avatar } from "../../components/ui/service";
import { Badge, Empty, Field } from "../../components/ui/controls";
import { php } from "../../lib/money";
import { CatalogHeader } from "./catalog-header";

export function CatalogFooter() {
  return <footer className="catalog-footer"><div className="wrap row">
    <Area>Cabuyao, Laguna</Area>
    <Link prefetch={false} href="/help"><Icon name="info" />Help</Link>
  </div></footer>;
}

type SearchOptions = {
  areas: Schema["Area"][];
  categories: Schema["CatalogCategory"][];
  filters: Record<string, string>;
};

export function SearchFields(props: SearchOptions) {
  return <div key={JSON.stringify(props.filters)}>
    <div className="filter-sidebar stack"><h2><Icon name="filter" />Filters</h2><FilterForm {...props} prefix="filter" /></div>
    <div className="filter-mobile"><Dialog drawer trigger={<><Icon name="filter" />Search and filters</>} title="Search and filters">
      <FilterForm {...props} prefix="drawer" />
    </Dialog></div>
  </div>;
}

function FilterForm({ areas, categories, filters, prefix }: SearchOptions & { prefix: string }) {
  return <form className="stack" action="/services" method="get" aria-label="Find services">
    {filters.providerId && <input type="hidden" name="providerId" value={filters.providerId} />}
    <Field id={`${prefix}-q`} name="q" label="What do you need?" type="search" maxLength={100} defaultValue={filters.q} />
    <Field as="select" id={`${prefix}-area`} name="areaId" label="Service area" defaultValue={filters.areaId ?? ""}>
      <option value="">All active areas</option>
      {areas.map(area => <option key={area.id} value={area.id}>{area.label}, {area.province}</option>)}
    </Field>
    <Field as="select" id={`${prefix}-category`} name="categoryId" label="Category" defaultValue={filters.categoryId ?? ""}>
      <option value="">All categories</option>
      {categories.map(category => <option key={category.id} value={category.id}>{category.label}</option>)}
    </Field>
    <fieldset className="price-options"><legend>Price mode</legend>
      {[["", "All prices"], ["FIXED", "Fixed price"], ["QUOTE", "Quote required"]].map(([mode, label]) =>
        <label key={mode}><input type="radio" name="priceMode" value={mode} defaultChecked={(filters.priceMode ?? "") === mode} />{label}</label>)}
    </fieldset>
    <button className="button primary" type="submit"><Icon name="search" />Find services</button>
    <Link href="/services" prefetch={false}>Reset search</Link>
  </form>;
}

export function Areas({ ids, areas }: { ids: string[]; areas: Schema["Area"][] }) {
  const names = areas.filter(area => ids.includes(area.id)).map(area => area.label + ", " + area.province);
  return names.length ? <Area>{names.join(" · ")}</Area> : null;
}

export function ServicePrice({ item }: { item: Pick<Schema["PublicOffering"], "fixedPriceCentavos" | "durationMinutes"> }) {
  return <div className="row service-price">
    <strong>{item.fixedPriceCentavos === null ? "Quote required" : php(item.fixedPriceCentavos)}</strong>
    {item.durationMinutes && <span><Icon name="clock" />{item.durationMinutes} min</span>}
  </div>;
}

export function ProviderLink({ provider }: { provider: Schema["CatalogProviderSummary"] }) {
  return <Link className="provider-link" href={`/professionals/${provider.id}`} prefetch={false}>
    <Avatar name={provider.publicName} src={provider.profileImageUrl ?? undefined} />
    {provider.publicName}
  </Link>;
}

export function BookingLink({ item }: { item: Schema["PublicOffering"] }) {
  const fixed = item.priceMode === "FIXED";
  return <Link className="button" prefetch={false} href={fixed ? `/book/${item.id}` : `/requests/new?categoryId=${item.categoryId}`}>
    <Icon name={fixed ? "calendar" : "chat"} />{fixed ? "Choose a time" : "Request quotes"}
  </Link>;
}

function ServicePhoto({ src }: { src: Schema["PublicOffering"]["imageUrl"] }) {
  return src ? <Image unoptimized className="catalog-photo" src={src} alt="" width={480} height={270} loading="lazy" /> : null;
}

export function ServiceList({ items, areas, empty }: {
  items: Schema["PublicOffering"][]; areas: Schema["Area"][]; empty: ReactNode;
}) {
  if (!items.length) return <Empty title="No services found">{empty}</Empty>;
  return <div className="catalog-list">
    {items.map(item => <article className="catalog-card" key={item.id}>
      <ServicePhoto src={item.imageUrl} />
      <div className="card-body">
        <ProviderLink provider={item.provider} />
        <h3><Link prefetch={false} href={`/services/${item.id}`}>{item.title}<Icon name="arrow" /></Link></h3>
        <p className="card-description">{item.description}</p>
        <Areas ids={item.areaIds} areas={areas} />
      </div>
      <div className="card-actions">
        <ServicePrice item={item} />
        <Dialog title={item.title} trigger="Quick view">
          <ServicePhoto src={item.imageUrl} />
          <ProviderLink provider={item.provider} />
          <p>{item.description}</p>
          <Areas ids={item.areaIds} areas={areas} />
          <ServicePrice item={item} />
          <BookingLink item={item} />
          <Link prefetch={false} href={`/services/${item.id}`}>Full service details</Link>
        </Dialog>
      </div>
    </article>)}
  </div>;
}

export function ProviderTrust({ provider }: { provider: Schema["CatalogProvider"] }) {
  return <>
    <Badge tone="success">Test identity reviewed</Badge>
    <p>GawaMo reviewed this profile’s synthetic identity evidence.</p>
    {provider.reviewCount > 0 && provider.averageRating !== null ?
      <a href="#reviews">{new Intl.NumberFormat("en-PH", { maximumFractionDigits: 1 }).format(provider.averageRating)} / 5 · {provider.reviewCount} {provider.reviewCount === 1 ? "review" : "reviews"}</a>
      : <p>No reviews yet.</p>}
  </>;
}

export function CatalogPage({ children }: { children: ReactNode }) {
  return <><CatalogHeader /><main className="wrap frame stack catalog-main" id="content" tabIndex={-1}>{children}</main>
    <CatalogFooter /></>;
}

export function CatalogError({ href, children }: { href: string; children?: ReactNode }) {
  return <div className="notice danger" role="alert"><div className="stack">
    <p>{children ?? "GawaMo couldn’t load the catalog. Try again in a moment."}</p>
    <a href={href}>Try again</a>
  </div></div>;
}
