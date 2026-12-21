/* global document, window, console, fetch */
import assert from "node:assert/strict";
import { spawn } from "node:child_process";
import { mkdir, writeFile } from "node:fs/promises";
import { setTimeout as delay } from "node:timers/promises";
import process from "node:process";
import axe from "axe-core";
import { chromium } from "playwright";
import { createServer } from "vite";

const sizes = [[360, 800], [390, 844], [768, 1024], [1024, 768], [1440, 900]];
const production = "http://127.0.0.1:3172";
const previewPort = Number(process.env.DESIGN_PREVIEW_PORT || 4172);
const preview = "http://127.0.0.1:" + previewPort;
const stories = {
  home: "/", missing: "/not-a-page", explore: "/", search: "/services",
  professional: "/professionals/sample", login: "/login", booking: "/book/sample",
  conflict: "/book/sample?conflict", quotes: "/requests/sample", messages: "/messages/sample",
  requests: "/provider/requests", calendar: "/provider/calendar",
  verifications: "/admin/verifications", application: "/admin/verifications/A", states: "/states",
};
const output = process.env.DESIGN_OUTPUT || "../../tracking/p02";
const failures = [];
const browser = await chromium.launch();
const page = await browser.newPage({ locale: "en-PH", timezoneId: "Asia/Manila", reducedMotion: "reduce" });
page.setDefaultTimeout(5000);
page.on("pageerror", error => failures.push(error.message));

async function load(url, target = page) {
  await target.goto(url);
  await target.locator("h1").waitFor();
  await target.evaluate(async () => {
    await document.fonts.ready;
    await Promise.all([...document.images].map(img => img.decode()));
  });
}

async function checkLayout(label, target = page) {
  const overflow = await target.evaluate(() => {
    const problem = [...document.querySelectorAll("body, main, header, nav, .panel, .row, .queue-row, .field, form, article")]
      .filter(el => el.scrollWidth > el.clientWidth + 1);
    return problem.map(el => el.className || el.tagName);
  });
  if (overflow.length) failures.push([label, "horizontal overflow", overflow]);
}

async function nativeZoom() {
  const context = await chromium.launchPersistentContext("", {
    channel: "chrome", headless: true, viewport: null, locale: "en-PH", timezoneId: "Asia/Manila",
    reducedMotion: "reduce", args: ["--window-size=1440,900", "--disable-background-networking"],
  });
  try {
    const settings = context.pages()[0];
    const target = await context.newPage();
    const session = await context.newCDPSession(target);
    target.setDefaultTimeout(5000);
    target.on("pageerror", error => failures.push(error.message));
    const measure = () => target.evaluate(() => ({
      windowWidth: window.outerWidth, cssWidth: window.innerWidth, cssHeight: window.innerHeight,
      pixelRatio: window.devicePixelRatio, visualScale: window.visualViewport.scale,
    }));
    await load(production, target);
    const before = await measure();
    await settings.goto("chrome://settings/appearance");
    await settings.locator("#zoomLevel").selectOption({ label: "200%" }, { timeout: 5000 });
    await settings.close();
    const views = {};
    for (const [name, route] of Object.entries(stories)) {
      await load((["home", "missing"].includes(name) ? production : preview) + route, target);
      const after = await measure();
      assert.equal(after.windowWidth, before.windowWidth);
      assert.equal(after.cssWidth * 2, before.cssWidth);
      assert.equal(after.pixelRatio, before.pixelRatio * 2);
      assert.equal(after.visualScale, 1);
      await checkLayout(name + " 200%", target);
      await target.addScriptTag({ content: axe.source });
      const violations = await target.evaluate(async () => (await window.axe.run()).violations.map(issue => issue.id));
      assert.deepEqual(violations, [], name);
      const { contentSize, cssVisualViewport } = await session.send("Page.getLayoutMetrics");
      assert.equal(cssVisualViewport.zoom, 2);
      assert.equal(contentSize.width, before.windowWidth);
      const image = await session.send("Page.captureScreenshot", {
        format: "jpeg", quality: 89, captureBeyondViewport: true, clip: { ...contentSize, scale: 1 },
      });
      views[name] = { ...after, zoom: cssVisualViewport.zoom, imageWidth: contentSize.width, imageHeight: contentSize.height };
      await writeFile(`${output}/${name}-zoom.jpg`, image.data, "base64");
    }
    assert.deepEqual(failures, []);
    const report = { browser: context.browser().version(), zoom: "200%", before, views };
    await writeFile(output + "/zoom.json", JSON.stringify(report, null, 2) + "\n");
    console.log("PASS native 200% zoom", Object.keys(views).length, "views", report.browser);
  } finally {
    await context.close();
  }
}

async function capture() {
  await mkdir(output, { recursive: true });
  for (const [width, height] of sizes) {
    await page.setViewportSize({ width, height });
    for (const [name, route] of Object.entries(stories)) {
      const origin = ["home", "missing"].includes(name) ? production : preview;
      await load(origin + route);
      const id = name + "-" + width;
      await checkLayout(id);
      await page.addScriptTag({ content: axe.source });
      const violations = await page.evaluate(async () => {
        const { violations } = await window.axe.run();
        return violations.map(v => [v.id, v.impact, v.nodes.map(n => n.target)]);
      });
      if (violations.length) failures.push([id, violations]);
      await page.screenshot({ path: output + "/" + id + ".jpg", quality: 89, fullPage: true });
    }
    console.log(width, "px checked", failures.length, "findings");
  }
  // Equivalent CSS viewport for a 1440 x 900 window at 200% zoom.
  await page.setViewportSize({ width: 720, height: 450 });
  for (const [name, route] of Object.entries(stories)) {
    await load((["home", "missing"].includes(name) ? production : preview) + route);
    await checkLayout(name + " reflow");
  }
}

async function interactions() {
  await page.setViewportSize({ width: 360, height: 800 });
  await load(production);
  const key = value => page.keyboard.press(value);
  const focused = selector => page.locator(selector + ":focus").waitFor({ state: "attached" });
  await key("Tab");
  await focused(".skip");
  await key("Enter");
  await focused("main");
  await key("Tab");
  await focused('main input[type="search"][name="q"]');
  await page.keyboard.type("cleaning");
  await key("Enter");
  await page.waitForURL(url => url.pathname === "/services" && url.searchParams.get("q") === "cleaning");
  await page.getByRole("heading", { name: "Find services" }).waitFor();
  await load(preview + "/services");
  const filters = page.getByRole("button", { name: "Filters" });
  await filters.focus();
  await key("Enter");
  await focused(".close");
  await key("Tab");
  await focused("#mode");
  await key("Tab");
  await key("Tab");
  await key("Tab");
  // The native modal keeps the underlying page inert, even when focus reaches browser chrome.
  assert.ok(await page.evaluate(() => document.activeElement === document.body ||
    !!document.activeElement.closest("dialog")));
  await key("Escape");
  assert.equal(await filters.evaluate(el => el === document.activeElement), true);
  await page.locator("#query").fill("cleaning");
  await key("Enter");
  await page.waitForURL("**/services?q=cleaning");
  await page.getByText("Studio A").click();
  await page.goBack();
  assert.equal(await page.locator("#query").inputValue(), "cleaning");
  await load(preview + "/book/sample");
  await page.locator("#notes").fill("Bring a mop");
  await key("Tab");
  await key("Enter");
  await focused(".close");
  await key("Tab");
  await key("Tab");
  await key("Enter");
  await focused("#date");
  await page.getByText(/no longer available/).waitFor();
  assert.equal(await page.locator("#notes").inputValue(), "Bring a mop");
  assert.equal(await page.locator(":checked[type=radio]").count(), 0);
  await page.getByRole("radio").first().focus();
  await key("Space");
  await key("ArrowRight");
  assert.equal(await page.locator(":checked[type=radio]").count(), 1);
  await load(preview + "/provider/requests");
  await page.getByRole("button", { name: "Menu" }).click();
  await key("Tab");
  await key("Tab");
  await key("Enter");
  await page.waitForURL("**/provider/calendar");
  await load(preview + "/admin/verifications");
  await page.getByLabel("Status").selectOption("Submitted");
  assert.equal(await page.getByRole("article").count(), 2);
  await load(preview + "/states");
  await page.getByText("Try again").click();
  await page.getByText("Example list restored.").waitFor();
  console.log("PASS keyboard, catalog navigation, filters, history, conflict, menu, queue and retry");
}

const server = await createServer({ server: { port: previewPort }, root: "tests/preview", configFile: "tests/preview/vite.config.mts" });
const next = spawn(process.execPath, ["node_modules/next/dist/bin/next", "start", "-H", "127.0.0.1", "-p", "3172"],
  { stdio: "inherit", env: { ...process.env, NODE_ENV: "production" } });
try {
  await server.listen();
  for (let retry = 0; retry < 50 && !(await fetch(production).catch(() => null)); retry++) await delay(100);
  assert.equal(next.exitCode, null);
  const probes = new Set([...Object.values(stories), "/messages", "/notifications", "/preview", "/admin", "/provider", "/tests/preview", "/6419128.webp",
    "/admin/privacy-requests", "/admin/privacy-requests/sample", "/admin/audit"]);
  probes.delete("/");
  for (const route of probes) {
    const response = await fetch(production + route);
    const implemented = ["/book/sample", "/book/sample?conflict", "/requests/sample", "/provider/requests", "/messages", "/messages/sample", "/notifications",
      "/provider/calendar", "/login", "/services", "/admin", "/provider", "/admin/verifications", "/admin/verifications/A",
      "/admin/privacy-requests", "/admin/privacy-requests/sample", "/admin/audit"];
    assert.equal(response.status, implemented.includes(route) ? 200 : 404, route);
    if (route.startsWith("/admin/")) assert.match(response.headers.get("cache-control") ?? "", /no-store/);
    assert.doesNotMatch(await response.text(), /Design preview|Studio A|Application A/);
  }
  console.log("PASS production isolation", probes.size, "routes", browser.version(), "axe", axe.version);
  await capture();
  if (process.env.DESIGN_NATIVE_ZOOM === "1") await nativeZoom();
  console.log(JSON.stringify(failures));
  await interactions();
  assert.deepEqual(failures, []);
  const gallery = Object.keys(stories).map(name =>
    '<section id="' + name + '"><h2>' + name + '</h2>' + sizes.map(([width]) => {
      const file = name + "-" + width + ".jpg";
      return '<a href="' + file + '">' + width + ' px<img src="' + file + '" alt="' + name + ' at ' + width + ' pixels" loading="lazy"></a>';
    }).join("") + "</section>").join("");
  await writeFile(output + "/index.html", `<!doctype html><html lang="en"><meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1"><title>GawaMo visual review</title>
<style>body{font:16px system-ui;margin:3%;background:#f7f7f3;color:#182a25}section{display:grid;gap:16px;grid-template-columns:repeat(auto-fit,minmax(min(100%,210px),1fr));padding:16px 0;border-top:1px solid #52645d}a{color:#10594c}h2{grid-column:1/-1;text-transform:capitalize}img{display:block;width:100%;margin-top:12px}</style>
<h1>GawaMo visual review</h1><p>Home and missing page are production captures. All other views use isolated samples. Open a capture to see its original size.</p>${gallery}</html>\n`);
} finally {
  next.kill();
  await server.close();
  await browser.close();
}
