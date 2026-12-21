/* global console, document, window */
import assert from "node:assert/strict";
import { spawn } from "node:child_process";
import { mkdir, writeFile } from "node:fs/promises";
import { join } from "node:path";
import process from "node:process";
import { json } from "node:stream/consumers";
import { setTimeout as delay } from "node:timers/promises";
import { URL } from "node:url";
import axe from "axe-core";
import { chromium } from "playwright";

const fixture = await json(process.stdin);
const origin = process.env.BOOKING_WEB_ORIGIN ?? "http://127.0.0.1:3175";
const output = process.env.BOOKING_OUTPUT;
const browser = await chromium.launch();
const web = spawn(process.execPath, ["node_modules/next/dist/bin/next", "start", "-H", "127.0.0.1", "-p", new URL(origin).port],
  { stdio: ["ignore", "pipe", "inherit"] });
const button = (page, name) => page.getByRole("button", { name, exact: true }).click();
const text = (page, value) => page.getByText(value, { exact: true }).waitFor();
const fill = (page, label, value) => page.getByLabel(label, { exact: true }).fill(value);
const cashPanel = page => page.getByRole("region", { name: "Cash record" });

async function waitForCash(page, expected) {
  const path = "/api/v1" + new URL(page.url()).pathname.replace(/^\/provider/, "") + "/cash";
  const deadline = Date.now() + 8000;
  let actual;
  do {
    const response = await page.request.get(origin + path, { timeout: 2000 });
    const body = await response.json();
    if (!response.ok()) {
      assert.equal(response.status(), 503);
      assert.equal(body.code, "CASH_RECORD_PENDING");
    }
    actual = body.status ?? body.code;
    if (actual === expected) return;
    await delay(200);
  } while (Date.now() < deadline);
  assert.equal(actual, expected);
}

async function followNotice(page, label, destination, hidden = []) {
  await page.goto(origin + "/notifications");
  const notice = page.getByRole("link", { name: label, exact: true });
  await notice.waitFor();
  assert.equal(await notice.getAttribute("href"), new URL(destination).pathname);
  for (const preview of hidden) assert.equal(await page.getByText(preview, { exact: false }).count(), 0);
  await notice.click();
  await page.waitForURL(destination);
}

async function retryMessage(page, body) {
  const sendPath = "**/api/v1/conversations/*/messages";
  const submissions = [];
  await page.route(sendPath, async route => {
    const request = route.request();
    if (request.method() !== "POST") return route.continue();
    submissions.push({ body: request.postDataJSON(), key: request.headers()["idempotency-key"] });
    if (submissions.length > 1) return route.continue();
    const committed = await route.fetch();
    assert.equal(committed.status(), 201);
    await route.abort("failed");
  });
  await fill(page, "Message", body);
  await button(page, "Send message");
  await page.getByText(/Send failed\./).waitFor();
  await button(page, "Retry send");
  await text(page, "Sent.");
  assert.equal(submissions.length, 2);
  assert.ok(submissions[0].body.clientMessageId);
  assert.ok(submissions[0].key);
  assert.deepEqual(submissions[0], submissions[1]);
  await page.unroute(sendPath);
  await page.reload();
  await text(page, body);
  assert.equal(await page.getByText(body, { exact: true }).count(), 1);
}

async function check(page, name) {
  await page.addScriptTag({ content: axe.source });
  const result = await page.evaluate(async () => ({
    overflow: document.documentElement.scrollWidth > document.documentElement.clientWidth,
    violations: (await window.axe.run()).violations.map(issue => issue.id),
  }));
  assert.deepEqual(result, { overflow: false, violations: [] }, name);
  if (output) {
    await mkdir(output, { recursive: true });
    await page.screenshot({ path: join(output, name + ".png"), fullPage: true });
  }
}

async function checkWorkspace(page, name) {
  const original = page.viewportSize();
  for (const width of [360, 390, 768, 1024, 1440]) {
    await page.setViewportSize({ width, height: 844 });
    await page.evaluate(() => document.fonts.ready);
    await check(page, `${name}-${width}`);
  }
  await page.setViewportSize(original);
}

async function coldMobile() {
  const page = await browser.newPage({ viewport: { width: 390, height: 844 }, isMobile: true, hasTouch: true });
  const session = await page.context().newCDPSession(page);
  await session.send("Network.enable");
  await session.send("Network.setCacheDisabled", { cacheDisabled: true });
  await session.send("Network.emulateNetworkConditions", {
    offline: false, latency: 150, downloadThroughput: 1600000 / 8, uploadThroughput: 750000 / 8,
  });
  await session.send("Emulation.setCPUThrottlingRate", { rate: 4 });
  await page.addInitScript(() => {
    new window.PerformanceObserver(list => {
      window.lastPaint = list.getEntries().at(-1).startTime;
    }).observe({ type: "largest-contentful-paint", buffered: true });
  });
  await page.goto(origin, { waitUntil: "networkidle" });
  await page.waitForFunction(() => window.lastPaint > 0);
  const lcpMs = await page.evaluate(() => window.lastPaint);
  await mkdir(output, { recursive: true });
  await writeFile(join(output, "mobile.json"), JSON.stringify({ browser: browser.version(), lcpMs, targetMs: 2500 }));
  await check(page, "cold-mobile");
  await page.close();
  return lcpMs;
}

async function staffPage(session) {
  const page = await browser.newPage({ viewport: { width: 1440, height: 900 }, timezoneId: "UTC" });
  const separator = session.indexOf("=");
  await page.context().addCookies([{ name: session.slice(0, separator), value: session.slice(separator + 1),
    url: origin, httpOnly: true, sameSite: "Lax" }]);
  return page;
}

async function reviewPrivacy() {
  const operator = await staffPage(fixture.privacy.session);
  const queue = origin + "/admin/privacy-requests";
  const shell = await operator.goto(queue);
  assert.match(shell.headers()["cache-control"], /no-store/);
  const row = operator.getByRole("article").filter({ hasText: fixture.privacy.request.slice(0, 8) });
  await row.waitFor();
  assert.equal(await operator.getByText("Synthetic access request").count(), 0);
  await checkWorkspace(operator, "privacy-queue");
  await row.getByRole("button", { name: "Claim request" }).press("Enter");
  await operator.waitForURL(`${queue}/${fixture.privacy.request}`);
  await text(operator, "Synthetic access request");
  await checkWorkspace(operator, "privacy-detail");
  const outcome = operator.getByLabel("Outcome");
  await outcome.focus();
  await operator.keyboard.type(await outcome.locator('option[value="HANDOFF"]').innerText());
  assert.equal(await outcome.inputValue(), "HANDOFF");
  await operator.keyboard.press("Tab");
  assert.ok(await operator.getByLabel(/Review reason/).evaluate(field => field.matches(":focus")));
  await operator.keyboard.type("Synthetic handoff verified");
  await operator.keyboard.press("Tab");
  await operator.keyboard.press("Space");
  assert.ok(await operator.getByRole("checkbox").isChecked());
  await operator.keyboard.press("Tab");
  assert.ok(await operator.getByRole("button", { name: "Resolve request" }).evaluate(button => button.matches(":focus")));
  await operator.keyboard.press("Enter");
  await text(operator, "Request resolved");
  assert.equal(await operator.getByText("Synthetic access request").count(), 0);
  await operator.close();
}

async function auditReview() {
  const auditor = await staffPage(fixture.auditor);
  await auditor.goto(origin + "/admin");
  await auditor.getByRole("link", { name: "Search audit log" }).press("Enter");
  await auditor.waitForURL(origin + "/admin/audit");
  const results = auditor.getByRole("region", { name: "Audit results" });
  await results.getByRole("article").first().waitFor();
  const action = auditor.getByLabel("Action code");
  await action.focus();
  await auditor.keyboard.type("PRIVACY_RESOLVED");
  await auditor.keyboard.press("Tab");
  await auditor.keyboard.type(fixture.privacy.request);
  await auditor.keyboard.press("Enter");
  await text(auditor, "1 event on this page");
  await results.getByText("PRIVACY_RESOLVED", { exact: true }).waitFor();
  const resultText = await results.innerText();
  assert.ok(!resultText.includes(fixture.privacy.request));
  assert.doesNotMatch(resultText, /Synthetic (access request|handoff verified)/);
  assert.equal(new URL(auditor.url()).search, "");
  await checkWorkspace(auditor, "audit");
  await fill(auditor, "From (Manila)", "2026-01-02T08:00");
  await fill(auditor, "Before (Manila)", "2026-01-01T08:00");
  await button(auditor, "Search");
  await auditor.getByRole("alert").filter({ hasText: "Choose an end time after the start time." }).waitFor();
  assert.ok(await auditor.getByLabel("Before (Manila)").evaluate(field => field.matches(":focus")));
  await fill(auditor, "From (Manila)", "2025-12-31T08:00");
  const search = auditor.waitForResponse(response => new URL(response.url()).searchParams.get("from") === "2025-12-31T00:00:00.000Z");
  await button(auditor, "Search");
  assert.match((await search).headers()["cache-control"], /no-store/);
  await text(auditor, "No matching events.");
  await button(auditor, "Clear filters");
  assert.equal(await action.inputValue(), "");
  await button(auditor, "Next page");
  await button(auditor, "First page");
  await results.getByRole("article").first().waitFor();
  await auditor.close();
}

async function discovery() {
  const page = await browser.newPage({ viewport: { width: 360, height: 844 }, hasTouch: true, isMobile: true, reducedMotion: "reduce" });
  page.setDefaultTimeout(8000);
  await page.goto(origin);
  const pricing = page.getByRole("navigation", { name: "Pricing" });
  const tops = await pricing.getByRole("link").evaluateAll(links => links.map(link => link.getBoundingClientRect().top));
  assert.equal(new Set(tops).size, 1);
  await check(page, "discovery-mobile");
  await button(page, "Menu");
  await page.getByRole("dialog", { name: "Menu" }).waitFor();
  await page.keyboard.press("Escape");
  const search = page.getByRole("searchbox");
  await search.focus();
  const suggestions = page.getByRole("group", { name: "Search suggestions" });
  await suggestions.waitFor();
  await search.press("ArrowDown");
  assert.ok(await suggestions.getByRole("link").first().evaluate(link => link === document.activeElement));
  await page.keyboard.press("Escape");
  assert.ok(await search.evaluate(input => input === document.activeElement));
  await search.fill("Original");
  await suggestions.waitFor();
  assert.equal(await suggestions.getByRole("link", { name: /Original title/ }).count(), 1);
  await page.getByRole("button", { name: "Find services", exact: true }).tap();
  await page.getByRole("link", { name: "Remove Original" }).waitFor();
  await button(page, "Search and filters");
  const drawer = page.getByRole("dialog", { name: "Search and filters" });
  await drawer.getByRole("radio", { name: "Fixed price" }).check();
  await check(page, "filters-mobile");
  await button(drawer, "Find services");
  const remove = page.getByRole("link", { name: "Remove Fixed price" });
  await remove.waitFor();
  const quick = page.getByRole("button", { name: "Quick view" }).first();
  await quick.click();
  await page.getByRole("dialog").getByRole("link", { name: "Choose a time" }).waitFor();
  await check(page, "quick-view-mobile");
  await page.keyboard.press("Escape");
  assert.ok(await quick.evaluate(trigger => trigger === document.activeElement));
  await remove.click();
  await remove.waitFor({ state: "hidden" });
  assert.equal(new URL(page.url()).searchParams.has("priceMode"), false);
  await page.close();
}

async function login(role, width) {
  const page = await browser.newPage({ viewport: { width, height: 844 }, timezoneId: "UTC" });
  page.setDefaultTimeout(8000);
  if (role === "customer") {
    await page.goto(origin + "/services/" + fixture.fixed);
    await page.getByRole("link", { name: "Choose a time" }).click();
    await page.getByRole("link", { name: "Log in" }).click();
  } else await page.goto(origin + "/login");
  await fill(page, "Email", fixture[role]);
  await fill(page, "Password", fixture.password);
  await button(page, "Log in");
  await page.waitForURL(origin + (role === "customer" ? "/book/" + fixture.fixed : "/account"));
  return page;
}

async function bid(page, amount, scope) {
  await page.goto(origin + "/provider/requests");
  await button(page, "Quote requests");
  await page.getByRole("article").filter({ hasText: "Synthetic window service" }).getByRole("link").click();
  await text(page, "Offer a quote");
  assert.equal(await page.getByText(/Private street marker/).count(), 0);
  await fill(page, "Quote amount (PHP)", amount);
  await fill(page, "What’s included", scope);
  await fill(page, "Start time", fixture.day + "T09:00");
  await fill(page, "Finish time", fixture.day + "T10:00");
  await button(page, "Send quote");
  await text(page, "Submitted");
}

async function renew(page, role) {
  await page.goto(origin + "/login");
  await fill(page, "Email", fixture[role]);
  await fill(page, "Password", fixture.password);
  await button(page, "Log in");
  await page.waitForURL(origin + "/account");
}

async function resolve(support, reason, screenshot) {
  await support.goto(origin + "/admin");
  const open = support.getByRole("link", { name: /Open disputes/ });
  await open.waitFor();
  if (screenshot === "support-case-desktop") await checkWorkspace(support, "admin");
  await open.click();
  await button(support, "In review");
  await text(support, "No matching disputes.");
  await button(support, "Open");
  await support.getByRole("link", { name: reason, exact: true }).click();
  await text(support, "On hold");
  await check(support, screenshot);
  await button(support, "Start review");
  await fill(support, "Resolution", "Participants contacted; no cash correction");
  await button(support, "Resolve dispute");
  await text(support, "Case resolved and booking hold cleared.");
  await text(support, "No hold");
}

async function finishQuote(customer, provider, bookingPath) {
  console.log("Advance to booking start");
  const deadline = Date.now() + 8000;
  let expired;
  do {
    const response = await customer.request.get(origin + "/api/v1/me", { timeout: 2000 });
    expired = response.status() === 401;
    if (!expired) await delay(100);
  } while (!expired && Date.now() < deadline);
  assert.ok(expired, "The synthetic scenario clock moved to the booked time");
  await Promise.all([renew(customer, "customer"), renew(provider, "provider")]);
  const support = await staffPage(fixture.supportSession);

  await provider.goto(origin + "/provider" + bookingPath);
  await button(provider, "Start work");
  await fill(provider, "Completion note", "Windows and frames were cleaned.");
  await button(provider, "Request completion");
  await text(provider, "Completion requested");
  await waitForCash(provider, "CASH_DUE");
  await button(provider, "Report cash received");
  await fill(provider, "Cash received (PHP)", "251.00");
  const rejected = provider.waitForResponse(response => response.url().endsWith("/cash/report") && response.request().method() === "POST");
  await button(provider, "Save cash report");
  assert.equal((await rejected).status(), 409);
  await provider.getByText(/The amount does not match the booking\. No cash report was saved\./).waitFor();
  await provider.getByRole("link", { name: "Open a booking dispute" }).click();
  await fill(provider, "Dispute reason", "Agreed amount disagreement");
  await fill(provider, "What happened?", "The cash received did not match the agreed price.");
  await check(provider, "cash-mismatch-dispute-desktop");
  await button(provider, "Submit dispute");
  await text(provider, "This booking is on hold while a dispute is open.");
  await text(cashPanel(provider), "Cash due");

  await customer.setViewportSize({ width: 390, height: 844 });
  await customer.goto(origin + bookingPath);
  await text(customer, "Agreed amount disagreement");
  assert.equal(await customer.getByRole("button", { name: "Confirm completion", exact: true }).count(), 0);
  await check(customer, "booking-hold-mobile");
  await resolve(support, "Agreed amount disagreement", "support-case-desktop");

  await button(provider, "Refresh booking");
  await button(provider, "Report cash received");
  await button(provider, "Save cash report");
  await text(cashPanel(provider), "Cash reported");
  await button(customer, "Refresh booking");
  await button(customer, "Confirm completion");
  await button(customer, "Confirm completed work");
  await text(customer, "Completed");
  await button(customer, "Acknowledge cash");
  await button(customer, "Confirm cash acknowledgment");
  await text(cashPanel(customer), "Cash acknowledged");

  await button(customer, "Dispute cash report");
  await fill(customer, "Dispute reason", "Cash acknowledgment disagreement");
  await fill(customer, "What happened?", "The customer requested a manual review of the acknowledgment.");
  await button(customer, "Submit dispute");
  await text(cashPanel(customer), "Cash disputed");
  await support.setViewportSize({ width: 390, height: 844 });
  await resolve(support, "Cash acknowledgment disagreement", "support-cash-case-mobile");
  await button(customer, "Refresh booking");
  await text(customer, "Completed");
  await customer.getByRole("article").filter({ hasText: "Cash acknowledgment disagreement" })
    .getByText(/Participants contacted; no cash correction/).waitFor();
  await text(cashPanel(customer), "Cash disputed");
  await check(customer, "cash-disputed-mobile");
  return support;
}

async function reserveDirect(customer, provider) {
  await customer.goto(origin + "/book/" + fixture.alternateFixed);
  await fill(customer, "Service date in Manila", fixture.day);
  await customer.locator(`input[value="${fixture.day}T01:00:00Z"]`).check();
  await button(customer, "Send booking request");
  await text(customer, "Pending");
  const path = new URL(customer.url()).pathname;
  await provider.goto(origin + "/provider" + path);
  await button(provider, "Accept booking");
  await button(provider, "Confirm booking");
  await text(provider, "Confirmed");
  return path;
}

async function finishDirectAndReview(customer, provider, support, path) {
  const visitor = await browser.newPage({ viewport: { width: 1440, height: 900 }, timezoneId: "UTC" });
  const profileUrl = origin + "/professionals/" + fixture.alternateProfile;
  const comment = "Arrived on time and completed the agreed work.";
  await visitor.goto(profileUrl);
  await text(visitor, "No verified reviews yet.");
  await renew(provider, "alternative");
  await provider.goto(origin + "/provider" + path);
  await button(provider, "Start work");
  await fill(provider, "Completion note", "The agreed work is complete.");
  await button(provider, "Request completion");
  await text(provider, "Completion requested");
  await customer.goto(origin + path);
  await button(customer, "Confirm completion");
  await button(customer, "Confirm completed work");
  await text(customer, "Completed");
  await check(customer, "booking-review-mobile");
  await customer.getByLabel("Rating", { exact: true }).selectOption("5");
  await fill(customer, "Comment (optional)", comment);
  await button(customer, "Submit review");
  await text(customer, "Review submitted.");
  await customer.getByRole("heading", { name: "Leave a review" }).waitFor({ state: "hidden" });
  await provider.reload();
  await text(provider, "Completed");
  assert.equal(await provider.getByRole("button", { name: "Submit review" }).count(), 0);

  await visitor.reload();
  await text(visitor, comment);
  await text(visitor, "Verified customer");
  await visitor.getByText(/^5 \/ 5 · 1 reviews?$/).waitFor();
  assert.equal(await visitor.getByText(/Private (street|entry) marker/).count(), 0);
  await check(visitor, "public-verified-review-desktop");
  await visitor.setViewportSize({ width: 360, height: 844 });
  await check(visitor, "public-verified-review-mobile");

  await support.goto(origin + "/admin/reviews");
  await text(support, comment);
  await check(support, "review-moderation-mobile");
  await support.getByText("Moderate review", { exact: true }).click();
  await fill(support, "Moderation reason", "Synthetic moderation check");
  await button(support, "Hide review");
  await text(support, "Review hidden.");
  await button(support, "Visible");
  await text(support, "No matching reviews.");
  await visitor.reload();
  await text(visitor, "No verified reviews yet.");
  await text(visitor, "No reviews yet.");

  await support.setViewportSize({ width: 1440, height: 900 });
  await button(support, "Hidden");
  await support.getByText(/Synthetic moderation check/).waitFor();
  await support.getByText("Review restoration", { exact: true }).click();
  await check(support, "review-moderation-desktop");
  await fill(support, "Moderation reason", "Synthetic moderation complete");
  await button(support, "Restore review");
  await text(support, "Review restored.");
  await visitor.reload();
  await text(visitor, comment);
  await visitor.getByText(/^5 \/ 5 · 1 reviews?$/).waitFor();
  assert.equal(await visitor.getByText(/Synthetic moderation/).count(), 0);
  await visitor.getByRole("link", { name: "Help", exact: true }).click();
  await visitor.getByRole("heading", { name: "Help and safety" }).waitFor();
  assert.equal(await visitor.getByRole("link", { name: "Customer bookings" }).getAttribute("href"), "/bookings");
  await check(visitor, "public-help-mobile");
}

try {
  await new Promise((resolve, reject) => {
    web.once("exit", () => reject(new Error("Next exited before startup")));
    web.stdout.on("data", data => { if (/ready in/i.test(data.toString())) resolve(); });
  });
  const lcpMs = output ? await coldMobile() : null;
  await reviewPrivacy();
  await auditReview();
  await discovery();
  const customer = await login("customer", 360);
  const receipts = await customer.request.get(origin + "/api/v1/me/privacy-requests");
  assert.match(receipts.headers()["cache-control"], /no-store/);
  assert.deepEqual((await receipts.json()).items, [{ id: fixture.privacy.request, status: "RESOLVED" }]);
  const provider = await login("provider", 1024);
  await provider.getByRole("heading", { name: "My account" }).waitFor();
  await checkWorkspace(provider, "account");
  await button(customer, "Menu");
  const menu = customer.getByRole("dialog", { name: "More options" });
  await menu.getByRole("link", { name: "Addresses" }).waitFor();
  await menu.getByRole("link", { name: "Notifications" }).waitFor();
  await check(customer, "customer-menu-mobile");
  await customer.keyboard.press("Escape");
  await customer.getByRole("link", { name: "GawaMo home" }).click();
  await customer.getByRole("link", { name: "Account", exact: true }).waitFor();
  assert.equal(await customer.getByRole("link", { name: "Log in" }).count(), 0);
  await check(customer, "signed-in-discovery-mobile");
  await customer.goto(origin + "/book/" + fixture.fixed);
  await fill(customer, "Service date in Manila", fixture.day);
  await customer.locator(`input[value="${fixture.day}T01:00:00Z"]`).check();
  const week = customer.getByRole("group", { name: "Next seven days in Manila" });
  assert.equal(await week.getByRole("button").count(), 7);
  await week.getByRole("button", { pressed: false }).first().click();
  assert.notEqual(await customer.getByLabel("Service date in Manila").inputValue(), fixture.day);
  assert.equal(await customer.getByRole("button", { name: "Send booking request" }).isDisabled(), true);
  await fill(customer, "Service date in Manila", fixture.day);
  await customer.locator(`input[value="${fixture.day}T01:00:00Z"]`).check();
  await fill(customer, "Notes (optional)", "Private entry marker");
  await text(customer, "Private street marker");
  await customer.context().setOffline(true);
  const offline = customer.getByText(/You are offline/);
  await offline.waitFor();
  await check(customer, "offline-booking");
  await customer.context().setOffline(false);
  await offline.waitFor({ state: "hidden" });
  assert.equal(await customer.getByLabel("Notes (optional)").inputValue(), "Private entry marker");
  assert.deepEqual(await customer.evaluate(async () => ({
    caches: await window.caches.keys(), workers: (await window.navigator.serviceWorker.getRegistrations()).length,
  })), { caches: [], workers: 0 });
  await check(customer, "direct");
  await button(customer, "Send booking request");
  await text(customer, "Pending");
  assert.equal(await cashPanel(customer).count(), 0);
  const customerBooking = customer.url();
  await button(customer, "Messages");
  await text(customer, "No messages yet.");
  const conversation = customer.url();
  const message = "Synthetic coordination note";
  await retryMessage(customer, message);
  await check(customer, "messages-mobile");
  await customer.goto(origin + "/messages");
  await customer.getByRole("link", { name: /Booking/ }).filter({ has: customer.locator("time") }).first().waitFor();
  await check(customer, "inbox-mobile");
  await customer.goto(origin + "/bookings");
  await text(customer, "Original title");
  await check(customer, "bookings-mobile");
  await customer.getByLabel("Booking status").selectOption("COMPLETED");
  await customer.getByText(/No completed bookings/).waitFor();
  await customer.goto(customerBooking);
  await text(customer, "Pending");
  await provider.goto(origin + "/provider");
  await text(provider, "Original title");
  await checkWorkspace(provider, "provider");
  await provider.getByRole("link", { name: "Open job queue" }).click();
  await text(provider, "Original title");
  await check(provider, "queue");
  await provider.getByRole("link", { name: "Original title" }).click();
  await text(provider, "Address available after confirmation.");
  const providerBooking = provider.url();
  await followNotice(provider, "New booking request", providerBooking, ["Private street marker", "Private entry marker", message]);
  await followNotice(provider, "New message", conversation, [message]);
  await text(provider, message);
  await check(provider, "messages-desktop");
  await provider.goto(providerBooking);
  await text(provider, "Address available after confirmation.");
  assert.equal(await provider.getByText(/Private (street|entry) marker/).count(), 0);
  await button(provider, "Accept booking");
  await button(provider, "Confirm booking");
  await text(provider, "Confirmed");
  await text(provider, "Private entry marker");
  await provider.getByText(/Private street marker/).waitFor();
  await text(cashPanel(provider), "Cash record pending.");
  await check(provider, "cash-pending");
  console.log("Begin cash reconciliation");
  await waitForCash(provider, "CASH_DUE");
  await button(cashPanel(provider), "Retry cash record");
  await text(cashPanel(provider), "Cash due");
  await cashPanel(provider).getByText(/123\.45/).waitFor();
  await text(cashPanel(provider), "Pay provider directly. GawaMo does not collect this payment.");
  assert.equal(await cashPanel(provider).getByRole("button").count(), 0);
  await check(provider, "cash-due-desktop");
  await provider.goto(origin + "/provider/calendar");
  await text(provider, "Original title");
  await provider.setViewportSize({ width: 390, height: 844 });
  assert.ok(await provider.locator(".booking-stamp strong").first().evaluate(day =>
    day.offsetHeight <= Math.ceil(parseFloat(window.getComputedStyle(day).lineHeight))));
  const weekday = provider.locator("details").filter({ has: provider.locator('input[type="time"]') }).first();
  const summary = weekday.locator("summary");
  await summary.click();
  const start = await weekday.getByLabel("From").first().inputValue();
  assert.ok((await summary.innerText()).includes(start.slice(0, 5)));
  await summary.click();
  await summary.click();
  assert.equal(await weekday.getByLabel("From").first().inputValue(), start);
  await check(provider, "weekly-hours-mobile");
  await summary.click();
  await check(provider, "calendar");
  await provider.getByRole("group", { name: "Exception 1" }).getByRole("button", { name: "Remove hours" }).click();
  await button(provider, "Save schedule");
  await provider.getByText(/exclude a confirmed booking/).waitFor();
  await followNotice(customer, "Booking confirmed", customerBooking, [message, "Private street marker"]);
  await button(customer, "Refresh booking");
  await text(customer, "Confirmed");
  await text(cashPanel(customer), "Cash due");
  await check(customer, "cash-due-mobile");
  await button(customer, "Cancel booking");
  await fill(customer, "Reason", "Change of plans");
  await button(customer, "Confirm cancellation");
  await text(customer, "Cancelled");
  await waitForCash(customer, "CASH_VOID");
  await button(customer, "Refresh booking");
  await text(cashPanel(customer), "Cash record voided");
  await text(cashPanel(customer), "No cash is due for this booking.");
  assert.equal(await cashPanel(customer).getByRole("button").count(), 0);
  await check(customer, "cash-void-mobile");
  await customer.goto(conversation);
  await text(customer, "This conversation is read-only.");
  await text(customer, message);
  assert.equal(await customer.getByRole("textbox", { name: "Message", exact: true }).count(), 0);
  await button(provider, "Save schedule");
  await text(provider, "Schedule saved.");
  await provider.getByText(/No confirmed bookings/).waitFor();
  await provider.getByRole("group", { name: "Exception 1" }).getByRole("button", { name: "Add hours" }).click();
  await button(provider, "Save schedule");
  await text(provider, "Schedule saved.");

  await customer.goto(origin + "/requests/new?categoryId=" + fixture.category);
  await fill(customer, "Describe the work", "Synthetic window service");
  await fill(customer, "Earliest start", fixture.day + "T09:00");
  await fill(customer, "Latest finish", fixture.day + "T12:00");
  await button(customer, "Post request");
  await text(customer, "No quotes yet.");
  const alternative = await login("alternative", 768);
  await bid(provider, "250.50", "Windows and frames");
  await bid(alternative, "200", "Glass only");
  await button(customer, "Refresh quotes");
  await text(customer, "Windows and frames");
  await text(customer, "Glass only");
  await button(customer, "Lowest price");
  assert.ok(await customer.getByRole("article").first().getByText("Glass only").isVisible());
  await check(customer, "quotes-mobile");
  await customer.setViewportSize({ width: 1440, height: 900 });
  await check(customer, "quotes-desktop");
  await customer.getByRole("article").filter({ hasText: "Windows and frames" }).getByRole("button", { name: "Accept quote" }).click();
  await button(customer, "Confirm booking");
  await text(customer, "Confirmed");
  await text(customer, "Windows and frames");
  const quoteBookingPath = new URL(customer.url()).pathname;
  await check(customer, "quote-confirmed");
  await button(alternative, "Refresh quotes");
  await text(alternative, "Rejected");
  assert.equal(await alternative.getByText(/Private street marker/).count(), 0);
  const providerRequest = alternative.url();
  await followNotice(alternative, "Another quote was accepted", providerRequest, ["Private street marker"]);
  await text(alternative, "Rejected");
  await check(alternative, "provider-notice-destination");
  const directPath = await reserveDirect(customer, alternative);
  const support = await finishQuote(customer, provider, quoteBookingPath);
  await finishDirectAndReview(customer, alternative, support, directPath);
  console.log("PASS quote completion, cash mismatch, booking hold, acknowledgment, cash dispute and audited support resolution");
  console.log("PASS direct completion, verified review, public rating, hide and restore with accessibility checks");
  console.log("PASS read-only cash pending retry, due and void with accessibility checks");
  console.log("PASS conversation retry, historic read-only state, and customer/provider notice destinations");
  console.log("PASS direct, redaction, conflict, cancellation, calendar, quote comparison and confirmation");
  if (lcpMs !== null) assert.ok(lcpMs <= 2500, `Cold mobile LCP ${lcpMs}ms exceeds 2500ms`);
} finally {
  await browser.close();
  web.kill("SIGTERM");
}