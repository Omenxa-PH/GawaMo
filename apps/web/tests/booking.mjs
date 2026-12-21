/* global console, document, window */
import assert from "node:assert/strict";
import { spawn } from "node:child_process";
import { mkdir } from "node:fs/promises";
import { join } from "node:path";
import process from "node:process";
import { json } from "node:stream/consumers";
import axe from "axe-core";
import { chromium } from "playwright";

const fixture = await json(process.stdin);
const origin = "http://127.0.0.1:3175";
const output = process.env.BOOKING_OUTPUT;
const browser = await chromium.launch();
const web = spawn(process.execPath, ["node_modules/next/dist/bin/next", "start", "-H", "127.0.0.1", "-p", "3175"],
  { stdio: ["ignore", "pipe", "inherit"] });
const button = (page, name) => page.getByRole("button", { name, exact: true }).click();
const text = (page, value) => page.getByText(value, { exact: true }).waitFor();
const fill = (page, label, value) => page.getByLabel(label, { exact: true }).fill(value);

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

try {
  await new Promise((resolve, reject) => {
    web.once("exit", () => reject(new Error("Next exited before startup")));
    web.stdout.on("data", data => { if (/ready in/i.test(data.toString())) resolve(); });
  });
  const customer = await login("customer", 360);
  const provider = await login("provider", 1024);
  await fill(customer, "Service date in Manila", fixture.day);
  await customer.locator(`input[value="${fixture.day}T01:00:00Z"]`).check();
  await fill(customer, "Notes (optional)", "Private entry marker");
  await text(customer, "Private street marker");
  await check(customer, "direct");
  await button(customer, "Send booking request");
  await text(customer, "Pending");
  await provider.goto(origin + "/provider");
  await text(provider, "Original title");
  await provider.getByRole("link", { name: "Open job queue" }).click();
  await text(provider, "Original title");
  await check(provider, "queue");
  await provider.getByRole("link", { name: "Original title" }).click();
  await text(provider, "Address available after confirmation.");
  assert.equal(await provider.getByText(/Private (street|entry) marker/).count(), 0);
  await button(provider, "Accept booking");
  await button(provider, "Confirm booking");
  await text(provider, "Confirmed");
  await text(provider, "Private entry marker");
  await provider.getByText(/Private street marker/).waitFor();
  await provider.goto(origin + "/provider/calendar");
  await text(provider, "Original title");
  await provider.setViewportSize({ width: 390, height: 844 });
  await check(provider, "calendar");
  await provider.getByRole("group", { name: "Exception 1" }).getByRole("button", { name: "Remove hours" }).click();
  await button(provider, "Save schedule");
  await provider.getByText(/exclude a confirmed booking/).waitFor();
  await button(customer, "Refresh booking");
  await text(customer, "Confirmed");
  await button(customer, "Cancel booking");
  await fill(customer, "Reason", "Change of plans");
  await button(customer, "Confirm cancellation");
  await text(customer, "Cancelled");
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
  await check(customer, "quotes-mobile");
  await customer.setViewportSize({ width: 1440, height: 900 });
  await check(customer, "quotes-desktop");
  await customer.getByRole("article").filter({ hasText: "Windows and frames" }).getByRole("button", { name: "Accept quote" }).click();
  await button(customer, "Confirm booking");
  await text(customer, "Confirmed");
  await text(customer, "Windows and frames");
  await check(customer, "quote-confirmed");
  await button(alternative, "Refresh quotes");
  await text(alternative, "Rejected");
  assert.equal(await alternative.getByText(/Private street marker/).count(), 0);
  console.log("PASS direct, redaction, conflict, cancellation, calendar, quote comparison and confirmation");
} finally {
  await browser.close();
  web.kill("SIGTERM");
}