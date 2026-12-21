import type { paths } from "@gawamo/api-client";
import { renderToStaticMarkup } from "react-dom/server";
import { expect, expectTypeOf, test } from "vitest";
import Home from "../app/page";

test("the web baseline identifies GawaMo without booking actions", () => {
  const html = renderToStaticMarkup(<Home />);
  expect(html).toContain(">GawaMo</span>");
  expect(html).toContain("<h1>Home services <br/>in Cabuyao</h1>");
  expect(html).toContain("Bookings aren’t open yet.");
  expect([...html.matchAll(/<a [^>]*href="([^"]+)"/g)].map(match => match[1]))
    .toEqual(["#content", "/login", "#pilot"]);
  expect(html).not.toMatch(/preview|provider\/|admin\/|requests\//);
  expect(html).not.toMatch(/<(button|form)\b/);
});

test("the generated public client has no internal health operations", () => {
  expectTypeOf<paths["/actuator/health" & keyof paths]>().toBeNever();
});
