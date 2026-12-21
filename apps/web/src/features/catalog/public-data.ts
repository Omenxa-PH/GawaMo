import type { Schema } from "../../lib/api";
import { Problem } from "../../lib/api";

type Responses = {
  "/areas": Schema["AreaPage"];
  "/categories": Schema["CatalogCategoryPage"];
  "/offerings": Schema["PublicOfferingPage"];
  "/offerings/{id}": Schema["PublicOffering"];
  "/providers/{id}": Schema["CatalogProvider"];
  "/providers/{id}/reviews": Schema["ReviewPage"];
};

export async function catalog<P extends keyof Responses>(path: P, query: Record<string, string> = {}, id?: string) {
  const origin = process.env.APP_INTERNAL_API_URL ?? "http://127.0.0.1:8080";
  const url = new URL("/api/v1" + path.replace("{id}", encodeURIComponent(id ?? "")), origin);
  url.search = new URLSearchParams(query).toString();
  const response = await fetch(url, { cache: "no-store", redirect: "error", signal: AbortSignal.timeout(5000) });
  if (!response.ok) {
    const body: Schema["Problem"] | null = await response.json().catch(() => null);
    throw new Problem(body?.code ?? "DEPENDENCY_UNAVAILABLE", response.status);
  }
  return response.json() as Promise<Responses[P]>;
}

async function references<T>(load: (query: Record<string, string>) => Promise<{ items: T[]; nextCursor: string | null }>) {
  const items: T[] = [];
  let cursor = "";
  do {
    const query: Record<string, string> = cursor ? { cursor, limit: "50" } : { limit: "50" };
    const page = await load(query);
    items.push(...page.items);
    cursor = page.nextCursor ?? "";
  } while (cursor);
  return items;
}

export const activeAreas = () => references(query => catalog("/areas", query));
export const activeCategories = () => references(query => catalog("/categories", query));

export function isCatalogId(value: string) {
  return /^[0-9a-f]{8}(?:-[0-9a-f]{4}){3}-[0-9a-f]{12}$/i.test(value);
}

export function serviceHref(filters: Record<string, string> = {}) {
  const query = new URLSearchParams(filters).toString();
  return "/services" + (query ? "?" + query : "");
}
