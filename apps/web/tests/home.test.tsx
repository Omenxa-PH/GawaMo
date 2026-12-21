import type { paths } from "@gawamo/api-client";
import { renderToStaticMarkup } from "react-dom/server";
import { afterEach, expect, expectTypeOf, test, vi } from "vitest";
import Home from "../app/page";

afterEach(() => vi.unstubAllGlobals());

test("home renders current catalog empty states and links to discovery", async () => {
  const paths: string[] = [];
  vi.stubGlobal("fetch", async (url: URL) => {
    paths.push(url.pathname);
    const items = url.pathname.endsWith("/areas") ?
      [{ id: "pilot", slug: "cabuyao-laguna", label: "Cabuyao", municipality: "Cabuyao", province: "Laguna" }] : [];
    return Response.json({ items, nextCursor: null });
  });
  const html = renderToStaticMarkup(await Home());
  expect(paths.sort()).toEqual(["/api/v1/areas", "/api/v1/categories", "/api/v1/offerings"]);
  expect(html).toContain(">GawaMo</span>");
  expect(html).toContain("Home services in Cabuyao");
  expect(html).toContain("Cabuyao, Laguna");
  expect(html).toContain("No active categories yet");
  expect(html).toContain("No services found");
  expect(html).toContain('action="/services"');
  expect(html).not.toMatch(/href="\/(book|requests|preview|admin)\//);
});

test("the generated public client has no internal health operations", () => {
  expectTypeOf<paths["/actuator/health" & keyof paths]>().toBeNever();
});
