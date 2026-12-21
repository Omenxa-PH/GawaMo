/* global console, fetch, document, window, Buffer */
import assert from "node:assert/strict";
import { spawn } from "node:child_process";
import { randomUUID } from "node:crypto";
import { mkdir, readFile, readdir } from "node:fs/promises";
import { homedir } from "node:os";
import { join } from "node:path";
import process from "node:process";
import { setTimeout as delay } from "node:timers/promises";
import { chromium } from "playwright";
import axe from "axe-core";

// Only the local API runner and private local mailbox are used. Never accept an external URL.
const origin = "http://127.0.0.1:3173";
const probePort = Number(process.env.MANAGEMENT_SERVER_PORT || 8081);
const mailbox = join(process.env.GAWAMO_LOCAL_DIR || join(homedir(), ".gawamo-local"), "mail");
const email = randomUUID() + "@example.test";
const password = randomUUID();
const report = process.env.IDENTITY_OUTPUT;
const services = [];
const browser = await chromium.launch();
const page = await browser.newPage({ viewport: { width: 390, height: 844 }, timezoneId: "Asia/Manila" });
page.setDefaultTimeout(8000);
page.on("dialog", dialog => dialog.accept());
const button = name => page.getByRole("button", { name, exact: true }).click();
const link = name => page.getByRole("link", { name, exact: true }).filter({ visible: true }).click();
const fill = (label, input) => page.getByLabel(label, { exact: true }).fill(input);
async function check(name) {
  await page.addScriptTag({ content: axe.source });
  const result = await page.evaluate(async () => ({
    overflow: document.documentElement.scrollWidth > document.documentElement.clientWidth,
    violations: (await window.axe.run()).violations.map(v => v.id),
  }));
  assert.deepEqual(result, { overflow: false, violations: [] }, name);
  if (report) {
    await mkdir(report, { recursive: true });
    await page.screenshot({ path: join(report, name + ".png"), fullPage: true });
  }
}
async function openMail(route) {
  for (let i = 0; i < 40; i++) {
    for (const file of await readdir(mailbox).catch(() => [])) {
      if (!file.endsWith(".eml")) continue;
      const contents = await readFile(join(mailbox, file), "utf8");
      if (!contents.startsWith("To: " + email + "\n")) continue;
      const url = contents.trim().split("\n").at(-1);
      if (!url.startsWith(origin + route + "#token=")) continue;
      try {
        await page.goto(url);
        await page.waitForURL(origin + route);
      } catch {
        throw new Error("Local account link could not be opened and cleared");
      }
      return;
    }
    await delay(300);
  }
  throw new Error("Local delivery did not arrive");
}
try {
  const api = spawn("infra/scripts/api.sh", [], { cwd: "../..", stdio: "inherit",
    env: { ...process.env, APP_PUBLIC_BASE_URL: origin } });
  const web = spawn(process.execPath, ["node_modules/next/dist/bin/next", "start", "-H", "127.0.0.1", "-p", "3173"],
    { stdio: "inherit" });
  services.push(api, web);
  for (let i = 0; i < 100; i++) {
    if (services.some(s => s.exitCode !== null)) throw new Error("Local service exited");
    if ((await fetch(`http://127.0.0.1:${probePort}/actuator/health/readiness`).catch(() => null))?.ok) break;
    await delay(300);
  }
  assert.ok(services.every(s => s.exitCode === null));
  await page.goto(origin + "/login");
  await fill("Email", email);
  await fill("Password", password);
  await button("Log in");
  await page.getByText(/couldn’t log you in/).waitFor();
  await check("login-error");
  await link("Create account");
  await fill("Name", "Local sample");
  await fill("Email", email);
  await fill("Password", password);
  await page.getByRole("checkbox").check();
  await button("Create account");
  await page.getByText(/If this email is eligible, .*local test mailbox.*\.eml/).waitFor();
  await openMail("/verify-email");
  await button("Verify email");
  await page.getByText(/Your email is verified/).waitFor();
  await link("Back to log in");
  await fill("Email", email);
  await fill("Password", password);
  await button("Log in");
  await page.getByText(/Verified email/).waitFor();
  await check("account");
  await page.getByText("Personal details", { exact: true }).click();
  assert.equal(await page.getByLabel("Name", { exact: true }).inputValue(), "Local sample");
  await page.getByText("Personal details", { exact: true }).click();
  for (const route of ["/account", "/account/addresses", "/provider/apply", "/admin/verifications"]) {
    const shell = await page.request.get(origin + route);
    assert.equal(shell.status(), 200);
    assert.match(shell.headers()["cache-control"] || "", /no-store/);
    const html = await shell.text();
    assert.equal(html.includes(email), false);
    assert.match(html, /name="robots" content="noindex/);
  }
  const me = await page.request.get(origin + "/api/v1/me");
  assert.match(me.headers()["cache-control"] || "", /no-store/);
  assert.equal(await page.getByRole("link", { name: "Verification" }).count(), 0);
  await page.getByText("Privacy requests", { exact: true }).click();
  await page.getByLabel("What do you need?").selectOption("DEACTIVATION");
  await button("Send request");
  await page.getByText("Request submitted for review.").waitFor();
  await button("Menu");
  await page.getByRole("dialog", { name: "More options" }).waitFor();
  await link("Addresses");
  await fill("Address label", "Sample address");
  await fill("House number and street", "Synthetic test street");
  await button("Save address");
  await page.getByText("Sample address").waitFor();
  await check("addresses");
  await button("Menu");
  await link("Apply");
  await fill("Provider name", "Synthetic test profile");
  await fill("About your services", "Test only. No services offered.");
  await page.getByRole("checkbox").check();
  await button("Create profile and continue");
  await page.getByLabel("Test document", { exact: true }).waitFor();
  await check("application");
  const pixel = await page.evaluate(() => {
    const canvas = document.createElement("canvas");
    canvas.width = canvas.height = 32;
    return canvas.toDataURL().split(",")[1];
  });
  await page.getByLabel("Test document", { exact: true }).setInputFiles({
    name: "sample.png", mimeType: "image/png", buffer: Buffer.from(pixel, "base64"),
  });
  await fill("Document expiry date", "2038-01-01");
  await button("Save draft");
  await button("Submit saved application");
  await page.getByText(/A verifier will review/).waitFor();
  await page.setViewportSize({ width: 1024, height: 820 });
  await check("submitted");
  await link("Provider");
  await page.getByText("Your application is with a verifier.").waitFor();
  await page.goto(origin + "/admin/verifications");
  await page.getByText("Access unavailable").waitFor();
  await check("forbidden");
  await page.goto(origin + "/forgot-password");
  await fill("Email", email);
  await button("Send reset link");
  await page.getByText(/If this email is eligible, .*local test mailbox.*\.eml/).waitFor();
  await openMail("/reset-password");
  await fill("New password", randomUUID());
  await button("Save new password");
  await page.getByText(/Your password was changed/).waitFor();
  assert.equal((await page.request.get(origin + "/api/v1/me")).status(), 401);
  console.log("PASS registration, email, login, privacy, address, application, role navigation, denial and reset");
} finally {
  await browser.close();
  for (const child of services) if (child.exitCode === null) child.kill("SIGTERM");
}
