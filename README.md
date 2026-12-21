# GawaMo

GawaMo is a mobile-first home-services marketplace for Cabuyao, Laguna. The public catalog starts empty. Local Operations staff can activate synthetic categories and eligible test providers can publish synthetic offers. Local tests cover direct and quoted bookings through confirmation and cancellation. Real publication and bookings remain closed. See the [local identity guide](docs/P03-identity.md), [booking decisions](docs/02-decisions.md#p05-booking-decisions) and [gate results](tracking/STATUS.md#p05-booking-handoff).

## First run

Use a POSIX shell with OpenSSL, Docker Engine 29.2.1 with the containerd image store, Buildx, Docker Compose, Node 26.15.1 and Corretto 21.0.13.1.2. Set `JAVA_HOME` and put that JDK’s `bin` on `PATH`. Docker Desktop on Apple Silicon needs amd64 emulation. Maven downloads through the checked-in wrapper. Install pnpm 12.30.1 with `npm install --global pnpm@12.30.1` if needed.

Run from the repository root containing `package.json` and `compose.yaml`.

```sh
pnpm install --frozen-lockfile
pnpm env:init
pnpm db:build
pnpm identity:build
pnpm contract:check
pnpm api:verify
pnpm lint
pnpm typecheck
pnpm test
pnpm build
pnpm smoke
pnpm db:stop
```

`env:init` creates a private, ignored `.env` with random local passwords and preserves an existing file. Keep it with its database volume. Postgres applies the bootstrap roles on first initialization. Changing the file alone cannot rotate an initialized role's password.

Run `pnpm db:build` before the first integration test or database start and whenever the image pin changes. It builds the [PostGIS image](infra/compose/Dockerfile) locally and verifies the digest in [compose.yaml](compose.yaml). Both Compose and Testcontainers use that digest with remote pulling disabled for this image. The build downloads public inputs and sends only the Dockerfile to BuildKit. Tested with Buildx 0.31.1 and Compose 5.0.2.

**Existing Debian volumes** stay separate. The Alpine service initializes `gawamo_db-alpine-data` on its first start. It leaves `gawamo_db-data` untouched. Existing records require a separate logical dump and restore if needed. Keep the old volume and its credentials.

`smoke` starts the Compose database and both packaged applications, verifies the web page, probes, typed 404, migration and extension owner, then stops the two application processes. The database stays available until `db:stop`. All published ports bind to loopback.

## Run interactively

Start the database with `pnpm db:up` and the private upload services with `pnpm identity:up`. Wait for ClamAV to load its signatures. Then run `pnpm api:start` and `pnpm web:dev` in separate terminals. The API uses the JAR produced by `pnpm api:verify`. Use `pnpm web:start` to serve a production build. Stop each foreground process with Ctrl+C, then run `pnpm identity:stop` and `pnpm db:stop`. Open the web origin exactly as configured. Use synthetic data only.

| Service | Local address |
|---|---|
| Web | http://127.0.0.1:3000/ |
| API listener | http://127.0.0.1:8080 |
| Private process liveness | http://127.0.0.1:8081/actuator/health/liveness |
| Private database readiness | http://127.0.0.1:8081/actuator/health/readiness |
| PostgreSQL | `127.0.0.1:55432/gawamo` |

### Try the local catalog

Use the [staff enrollment and review walkthrough](docs/P03-identity.md#supervised-staff-check) with separate synthetic staff identities. In Categories, Operations can create and activate a synthetic category for the local test. Use a category without a credential rule to test publication. Use the approved provider’s Offerings page to create fixed or quote drafts, publish, edit or unpublish. To exercise public images, attach a synthetic JPEG or PNG and consent to serving the sanitized copy. Use a separate browser session to open Services and filter by the active area, category and price mode.

### Try local booking

Use only synthetic accounts and addresses. On an approved test provider, open Schedule, set Manila hours and save. Date exceptions replace an entire day. In a different customer's session, add an address in the service area and choose a time on a fixed service. The provider must accept the pending request in Job queue before it reserves time. For a custom job, post a request, submit a quote from an eligible provider, then compare and explicitly accept a quote as the customer. Either participant can cancel an unheld confirmation with a reason before work begins. Work start, completion, cash and reviews are not enabled.

For a repeatable test without local staff enrollment, install the pinned Playwright Chromium shell as below, build the images and web app, then stop foreground API and web processes. Run `pnpm api:verify -Dbooking.browser.port=8080` with ports 8080 and 3175 free. This uses isolated Testcontainers data only. Set `BOOKING_OUTPUT` to a private absolute directory for synthetic screenshots. See [P05 testing](docs/11-testing.md#p05-verification-scope).

## Design preview

After the frozen install, run `pnpm --filter @gawamo/web preview:design` to inspect the [local samples](http://127.0.0.1:4172/). Stop it before the browser checks. To regenerate the [gallery](tracking/p02/index.html) run the following from the repository root with ports 3172 and 4172 free.

```sh
pnpm --filter @gawamo/web exec playwright install chromium --only-shell
pnpm build
pnpm --filter @gawamo/web test:design
```

Set `DESIGN_PREVIEW_PORT` if 4172 is in use. Set `DESIGN_OUTPUT` to an absolute directory to compare a new run without replacing evidence. The script starts loopback-only servers and checks the packaged site separately from the test fixtures. Browser checks run locally.

## Command manifest

| Command | Checks or output |
|---|---|
| `pnpm env:init` | Create local settings from [.env.example](.env.example) |
| `docker compose config --quiet` | Validate Compose configuration without printing passwords |
| `pnpm db:build` | [Build and verify](infra/scripts/build-db.sh) the local amd64 database image. A different digest fails the build. |
| `pnpm db:up` / `pnpm db:stop` | Wait for database health / stop with volume retained |
| `pnpm identity:build` | Build and check pinned local RustFS and ClamAV images before API verification |
| `pnpm identity:up` / `pnpm identity:stop` | Run / stop loopback upload services, retaining objects |
| `pnpm scan:identity` | Trivy high and critical findings in both pinned upload service images |
| `pnpm --filter @gawamo/web test:identity` | Packaged browser journey and accessibility checks after Playwright installation, builds, DB and upload service startup |
| `pnpm api:test` | Startup configuration, clock and ArchUnit module boundaries |
| `pnpm api:verify` | Clean build, unit tests and Testcontainers integration tests including Flyway, privileges, GiST, probes and request IDs |
| `pnpm api:verify -Dbooking.browser.port=8080` | Full verification plus the [booking browser journey](apps/web/tests/booking.mjs) after `pnpm build` |
| `pnpm contract:lint` | Lint [OpenAPI](contracts/openapi.yaml) with Redocly |
| `pnpm contract:generate` | Regenerate [client declarations](packages/api-client/index.d.ts) |
| `pnpm contract:check` | Lint, reject stale declarations, test an in-memory operation and check for internal probe paths |
| `pnpm lint` / `pnpm typecheck` | ESLint including Next rules / strict TypeScript with generated route types |
| `pnpm test` / `pnpm build` | Vitest / Next.js production build |
| `pnpm smoke` | Packaged services with a local Compose database. Set `SMOKE_WEB_PORT` to override 3000 |
| `actionlint .github/workflows/foundation.yml` | Validate workflow syntax with actionlint 1.7.12 |
| `pnpm scan` / `pnpm scan:image` | npm advisories and Trivy 0.77.0 workspace checks / high and critical findings in the local database image after `db:up` |

Test reports are under `apps/api/target/surefire-reports` and `apps/api/target/failsafe-reports`. [CI](.github/workflows/foundation.yml) runs the foundation checks on pull requests and pushes to main.

For each new public operation, update the specification, regenerate the client and check both changes together. P05 defines 69 operations under `/api/v1`. The service management port stays private. The web workspace uses TypeScript 6.0.3. Only the generator workspace uses 5.9.3 to satisfy its peer dependency.

## Repository map

| File | Responsibility |
|---|---|
| [AGENTS.md](AGENTS.md) | Persistent repository-wide guardrails and source-of-truth policy |
| [PLANS.md](PLANS.md) | Phase DAG, exit gates and estimated sequencing |
| [Product](docs/01-product.md) | Personas, scope, requirements, non-goals and pilot economics |
| [Decisions](docs/02-decisions.md) | Approved baseline, open decisions and ADR protocol |
| [UX/UI](docs/03-design.md) | Art direction, tokens, wireframes, interaction and accessibility |
| [Routes](docs/04-screens.md) | Screen inventory, states, responsive layout and roles |
| [System](docs/05-architecture.md) | Infrastructure, modules, code organization, integration patterns |
| [Data](docs/06-data.md) | PostgreSQL schema, invariants, indexes and migration rules |
| [Domain](docs/07-domain.md) | Rules, state machines, scheduling, permissions and events |
| [REST contract](docs/08-api.md) | Endpoints, payloads, authorization, error and pagination contracts |
| [Security](docs/09-security.md) | Threat model, privacy, uploads, identity and sensitive data |
| [Payment](docs/10-payments.md) | Cash-first pilot and gated PSP integration |
| [Quality](docs/11-testing.md) | Traceability, scenarios, test strategy and quality gates |
| [Ops](docs/12-deployment.md) | CI/CD, environment topology, recovery and launch checklist |
| [References](docs/13-references.md) | Official docs, verification rules and dated research |
| [Progress](tracking/STATUS.md) | Only current phase, approval, evidence, handoff and blockers |
| [Traceability](tracking/TRACEABILITY.md) | Requirement → phase → tests → evidence |
| [Prompt index](prompts/00-workflows.md) | All linked phase files, repeatable review/recovery prompts |

## Boundaries
- No requirement is implemented simply because it appears in a future phase. Scope is controlled by the active prompt.
- No invented API/provider, payment event, dependency version, successful test, legal compliance claim, or fictitious provider profile.
- Live integrations are not prerequisites to building the MVP. Sandbox adapters and synthetic development datasets must be isolated from production.
- To launch publicly, obtain real provider consent, verify credentials and policies, undertake privacy review, review business/payment model, and meet operational gates.
