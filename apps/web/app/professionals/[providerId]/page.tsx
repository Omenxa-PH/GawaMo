import Link from "next/link";
import { notFound } from "next/navigation";
import { Avatar } from "../../../src/components/ui/service";
import { Icon } from "../../../src/components/ui/icon";
import { Problem } from "../../../src/lib/api";
import { isCatalogId, catalog, activeAreas, serviceHref } from "../../../src/features/catalog/public-data";
import { Areas, CatalogError, CatalogPage, ProviderTrust, ServiceList } from "../../../src/features/catalog/public-ui";

const reviewDate = new Intl.DateTimeFormat("en-PH", { dateStyle: "medium", timeZone: "Asia/Manila" });

export default async function Professional({ params, searchParams }: {
  params: Promise<{ providerId: string }>;
  searchParams: Promise<{ reviews?: string | string[] }>;
}) {
  const { providerId } = await params;
  if (!isCatalogId(providerId)) notFound();
  const { reviews: cursor } = await searchParams;
  const reviewQuery: Record<string, string> = typeof cursor === "string" && cursor ? { cursor } : {};
  const profileHref = `/professionals/${encodeURIComponent(providerId)}`;
  const [result, areas, reviews] = await Promise.allSettled([
    catalog("/providers/{id}", {}, providerId), activeAreas(), catalog("/providers/{id}/reviews", reviewQuery, providerId),
  ]);
  if (result.status === "rejected") {
    if (result.reason instanceof Problem && [400, 404].includes(result.reason.status)) notFound();
    return <CatalogPage><h1>Provider profile</h1><CatalogError href={"/professionals/" + encodeURIComponent(providerId)} /></CatalogPage>;
  }
  const profile = result.value;
  const areaList = areas.status === "fulfilled" ? areas.value : [];
  return <CatalogPage>
    <Link prefetch={false} href="/services">Browse services</Link>
    <div className="catalog-detail profile-header">
      <div className="stack">
        <div className="identity">
          <Avatar name={profile.publicName} src={profile.profileImageUrl ?? undefined} />
          <div><h1>{profile.publicName}</h1><Areas ids={profile.areaIds} areas={areaList} /></div>
        </div>
        <p>{profile.bio}</p>
      </div>
      <div className="stack provider-trust"><ProviderTrust provider={profile} /></div>
    </div>
    <nav className="profile-links" aria-label="Provider profile">
      <a href="#services"><Icon name="list" />Services</a>
      <a href="#reviews"><Icon name="chat" />Reviews</a>
    </nav>
    <section className="stack" id="services">
      <h2>Published services</h2>
      <ServiceList items={profile.offerings} areas={areaList} empty={<p>This provider has no published services.</p>} />
      {profile.offerings.length === 20 && <a href={serviceHref({ providerId })}>Browse all services from this provider</a>}
    </section>
    <section className="stack" id="reviews">
      <h2>Verified reviews</h2>
      {reviews.status === "fulfilled" ? <>
        {!reviews.value.items.length && <p>{reviewQuery.cursor ? "No more reviews on this page." : "No verified reviews yet."}</p>}
        {reviews.value.items.map(review => <article key={review.id} className="review-entry stack">
          <div className="row"><h3>{review.reviewerDisplayName}</h3><strong>{review.rating} / 5</strong></div>
          {review.comment && <p>{review.comment}</p>}
          <time dateTime={review.createdAt}>{reviewDate.format(new Date(review.createdAt))}</time>
        </article>)}
        <div className="row">
          {reviewQuery.cursor && <Link prefetch={false} href={`${profileHref}#reviews`}>First page</Link>}
          {reviews.value.nextCursor && <Link prefetch={false} href={`${profileHref}?${new URLSearchParams({ reviews: reviews.value.nextCursor })}#reviews`}>Next page</Link>}
        </div>
      </> : <CatalogError href={`${profileHref}#reviews`}>GawaMo couldn’t load verified reviews.</CatalogError>}
    </section>
  </CatalogPage>;
}
