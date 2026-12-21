import type { paths } from "@gawamo/api-client";
import { renderToStaticMarkup } from "react-dom/server";
import { afterEach, expect, expectTypeOf, test, vi } from "vitest";
import Home from "../app/page";
import Services from "../app/services/page";

afterEach(() => vi.unstubAllGlobals());

test("home renders current catalog empty states and links to discovery", async () => {
  const paths: string[] = [];
  vi.stubGlobal("fetch", async (url: URL) => {
    paths.push(url.pathname);
    const items = url.pathname.endsWith("/areas") ?
      [{ id: "pilot", slug: "cabuyao-laguna", label: "Cabuyao", municipality: "Cabuyao", province: "Laguna" }] : [];
    return Response.json({ items, nextCursor: null });
  });
  const html = renderToStaticMarkup(await Home({ searchParams: Promise.resolve({}) }));
  expect(paths.sort()).toEqual(["/api/v1/areas", "/api/v1/categories", "/api/v1/offerings"]);
  expect(html).toContain(">GawaMo</span>");
  expect(html).toContain("Home services in Cabuyao");
  expect(html).toContain("Cabuyao, Laguna");
  expect(html).toContain("No active categories yet");
  expect(html).toContain("No services found");
  expect(html).toContain('action="/services"');
  expect(html).not.toMatch(/href="\/(book|requests|preview|admin)\//);
});

test("pricing shortcuts filter the server catalog and reflect the selected mode", async () => {
  const prices: (string | null)[] = [];
  vi.stubGlobal("fetch", async (url: URL) => {
    if (url.pathname.endsWith("/offerings")) prices.push(url.searchParams.get("priceMode"));
    return Response.json({ items: [], nextCursor: null });
  });
  for (const priceMode of ["FIXED", "QUOTE", "invalid"]) {
    const html = renderToStaticMarkup(await Home({ searchParams: Promise.resolve({ priceMode }) }));
    const label = priceMode === "FIXED" ? "Fixed price" : priceMode === "QUOTE" ? "By quote" : "All";
    expect(html).toMatch(new RegExp(`aria-current="page"[^>]*>${label}</a>`));
  }
  expect(prices).toEqual(["FIXED", "QUOTE", null]);
});

test("removing a search filter preserves other filters but resets pagination", async () => {
  vi.stubGlobal("fetch", async () => Response.json({ items: [], nextCursor: null }));
  const searchParams = Promise.resolve({ q: "a & b", priceMode: "FIXED", cursor: "next-page" });
  const html = renderToStaticMarkup(await Services({ searchParams }));
  expect(html).toContain('aria-label="Remove Fixed price"');
  expect(html).toContain('href="/services?q=a+%26+b"');
  expect(html).toContain('href="/services?priceMode=FIXED"');
  expect(html).not.toContain("next-page");
});

test("the generated public client has no internal health operations", () => {
  expectTypeOf<paths["/actuator/health" & keyof paths]>().toBeNever();
});
