import assert from "node:assert/strict";
import { execFileSync, spawn } from "node:child_process";
import { once } from "node:events";
import { createServer } from "node:net";
import { setTimeout as delay } from "node:timers/promises";

const root = "http://127.0.0.1";
const services = [];
const webPort = Number(process.env.SMOKE_WEB_PORT || 3000);
const apiPort = Number(process.env.SERVER_PORT || 8080);
const probePort = Number(process.env.MANAGEMENT_SERVER_PORT || 8081);

async function checkPort(port) {
  const server = createServer();
  server.listen(port, "127.0.0.1");
  await once(server, "listening");
  server.close();
  await once(server, "close");
}

async function waitFor(url) {
  const deadline = Date.now() + 60000;
  while (Date.now() < deadline) {
    if (services.some((child) => child.exitCode !== null || child.signalCode)) {
      throw new Error("A smoke service exited during startup");
    }
    const response = await fetch(url, { signal: AbortSignal.timeout(4000) })
      .catch(() => undefined);
    if (response?.ok) return response;
    await delay(500);
  }
  throw new Error("Timeout waiting for " + url);
}

for (const port of [webPort, apiPort, probePort]) await checkPort(port);

try {
  services.push(spawn("infra/scripts/api.sh", [], { stdio: "inherit" }));
  services.push(spawn(process.execPath, [
    "node_modules/next/dist/bin/next", "start", "-H", "127.0.0.1", "-p", String(webPort),
  ], { cwd: "apps/web", stdio: "inherit" }));

  await waitFor(root + ":" + probePort + "/actuator/health/readiness");
  const page = await waitFor(root + ":" + webPort + "/");
  const html = await page.text();
  assert.match(html, />GawaMo<\/span>/);
  assert.match(html, /<h1>Home services in Cabuyao<\/h1>/);
  assert.match(html, /action="\/services"/);
  const catalog = await waitFor(root + ":" + webPort + "/api/v1/offerings?limit=1");
  assert.match(catalog.headers.get("cache-control"), /no-store/);
  assert.ok(Array.isArray((await catalog.json()).items));
  const account = await waitFor(root + ":" + webPort + "/account");
  assert.match(account.headers.get("cache-control"), /no-store/);
  const csrf = await waitFor(root + ":" + webPort + "/api/v1/auth/csrf");
  assert.match(csrf.headers.get("cache-control"), /no-store/);
  assert.match(csrf.headers.get("set-cookie"), /HttpOnly/);
  assert.equal((await csrf.json()).csrfToken.length, 43);
  for (const probe of ["readiness", "liveness"]) {
    const health = await waitFor(root + ":" + probePort + "/actuator/health/" + probe);
    assert.deepEqual(await health.json(), { status: "UP" });
  }
  const missing = await fetch(root + ":" + apiPort + "/actuator/health");
  assert.equal(missing.status, 404);
  const problem = await missing.json();
  assert.equal(problem.code, "NOT_FOUND");
  assert.equal(problem.requestId, missing.headers.get("x-request-id"));

  const migrated = execFileSync("docker", [
    "compose", "exec", "-T", "db", "psql", "-U", "postgres", "-d", "gawamo", "-Atc",
    `SELECT EXISTS (SELECT FROM foundation.flyway_schema_history WHERE version = '1' AND success)
       AND EXISTS (SELECT FROM foundation.flyway_schema_history WHERE version = '2' AND success)
       AND EXISTS (SELECT FROM foundation.flyway_schema_history WHERE version = '3' AND success)
       AND EXISTS (SELECT FROM foundation.flyway_schema_history WHERE version = '4' AND success)
       AND EXISTS (SELECT FROM foundation.flyway_schema_history WHERE version = '5' AND success)
        AND EXISTS (SELECT FROM foundation.flyway_schema_history WHERE version = '6' AND success)
        AND EXISTS (SELECT FROM foundation.flyway_schema_history WHERE version = '7' AND success)
        AND EXISTS (SELECT FROM foundation.flyway_schema_history WHERE version = '8' AND success)
        AND EXISTS (SELECT FROM foundation.flyway_schema_history WHERE version = '9' AND success)
        AND EXISTS (SELECT FROM foundation.flyway_schema_history WHERE version = '10' AND success)
        AND EXISTS (SELECT FROM foundation.flyway_schema_history WHERE version = '11' AND success)
        AND EXISTS (SELECT FROM foundation.flyway_schema_history WHERE version = '12' AND success)
       AND EXISTS (SELECT FROM pg_extension WHERE extname = 'btree_gist'
                   AND pg_get_userbyid(extowner) = 'gawamo_migration')
       AND postgis_lib_version() = '3.7.0'
       AND current_setting('server_version_num') = '180007'`,
  ], { encoding: "utf8" });
  assert.equal(migrated.trim(), "t");
  console.log("PASS: web, private probes, request ID, migration and extensions");
} finally {
  for (const child of services) {
    if (child.exitCode === null && !child.signalCode) child.kill("SIGTERM");
  }
}
