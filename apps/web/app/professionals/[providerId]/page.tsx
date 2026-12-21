import Image from "next/image";
import Link from "next/link";
import { notFound } from "next/navigation";
import { Problem } from "../../../src/lib/api";
import { isCatalogId, catalog, activeAreas, serviceHref } from "../../../src/features/catalog/public-data";
import { Areas, CatalogError, CatalogPage, ProviderTrust, ServiceList } from "../../../src/features/catalog/public-ui";

export default async function Professional({ params }: { params: Promise<{ providerId: string }> }) {
  const { providerId } = await params;
  if (!isCatalogId(providerId)) notFound();
  const [result, areas] = await Promise.allSettled([catalog("/providers/{id}", {}, providerId), activeAreas()]);
  if (result.status === "rejected") {
    if (result.reason instanceof Problem && [400, 404].includes(result.reason.status)) notFound();
    return <CatalogPage><h1>Provider profile</h1><CatalogError href={"/professionals/" + encodeURIComponent(providerId)} /></CatalogPage>;
  }
  const profile = result.value;
  const areaList = areas.status === "fulfilled" ? areas.value : [];
  return <CatalogPage>
    <Link prefetch={false} href="/services">Browse services</Link>
    <div className="panel stack">
      {profile.profileImageUrl && <Image unoptimized className="catalog-avatar" src={profile.profileImageUrl} alt="" width={96} height={96} />}
      <h1>{profile.publicName}</h1>
      <Areas ids={profile.areaIds} areas={areaList} />
      <p>{profile.bio}</p>
      <ProviderTrust provider={profile} />
    </div>
    <section className="stack">
      <h2>Published services</h2>
      <ServiceList items={profile.offerings} areas={areaList} empty={<p>This provider has no published services.</p>} />
      {profile.offerings.length === 20 && <a href={serviceHref({ providerId })}>Browse all services from this provider</a>}
    </section>
  </CatalogPage>;
}
