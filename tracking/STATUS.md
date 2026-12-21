# Execution status — read at every session

**Current phase:** P05 (booking)

**Gate:** BLOCKED

**Owner approval:** P00, [P01](#p01-owner-approval) and [P02](#p02-owner-approval) approved on 2026-12-20. [P03](#p03-owner-approval) and [P04](#p04-owner-approval) approved on 2026-12-21.

The [P05 local booking checks](#p05-booking-handoff) passed. Full scan evidence and hosted CI are outstanding. The [P03 launch blockers](../docs/P03-identity.md#launch-blockers) remain open.

## Phase log
| Phase | State | Commit / evidence | Owner approval |
|---|---|---|---|
| P00 | APPROVED | `e4e557ddf5b95c286559e512b61632094d9a6cae` · [approval and checks](#owner-approval-entry-human-or-authorized-explicit-instruction) | Owner · 2026-12-20 |
| P01 | APPROVED | `0af685df2d5c398f4b9ad8040a9cf9435f7a5dc6` · [approval and checks](#p01-owner-approval) | Owner · 2026-12-20 |
| P02 | APPROVED | `866edf229bc94616a0927717d4738f77038c75f9` · [approval and checks](#p02-owner-approval) | Owner · 2026-12-20 |
| P03 | APPROVED | `482cbf7ef19ea3601bd63ceea6b04a4a54f0f685` · [approval and checks](#p03-owner-approval) | Owner · 2026-12-21 |
| P04 | APPROVED | [`8b1fcae3200f6d9cbdf278184faa230afe1e8f9a`](https://github.com/Omenxa-PH/GawaMo/commit/8b1fcae3200f6d9cbdf278184faa230afe1e8f9a) · [approval and checks](#p04-owner-approval) | Owner · 2026-12-21 |
| P05 | BLOCKED | `ddeeadc` + local implementation diff · [checks and outstanding gates](#p05-booking-handoff) | Pending |
| P06 | NOT_STARTED | — | — |
| P07 | NOT_STARTED | — | — |
| P08 | NOT_STARTED | — | — |
| P09 | NOT_STARTED | — | — |
| P10 | NOT_STARTED | — | — |
| P11 | DEFERRED | — | — |
| P12 | DEFERRED | — | — |

## Approved pins

The [primary-source log](../docs/13-references.md#p00-verification-log--2026-12-20) records the compatibility ranges, release evidence, advisory checks and image digests. P01 applies the pins and verifies the resolved build.

| Component | Approved baseline | Local observation or remaining check |
|---|---|---|
| API | Corretto JDK 21.0.13.1.2, Spring Boot 4.2.1, Maven 3.10.3, Wrapper 3.3.4, managed JUnit Jupiter 6.1.3 | Used the exact approved Corretto patch in an isolated tools directory. Wrapper and backend tests passed. |
| Web | Node 26.15.1 LTS, pnpm 12.30.1, Next.js 16.5.3, React and React DOM 19.3.1, strict TypeScript 6.0.3 | Frozen install, lint, typecheck, tests and production build passed. The isolated generator workspace pins TypeScript 5.9.3 for its ^5.x peer. |
| Data | PostgreSQL 18.7, PostGIS 3.7.0, `btree_gist` | `gawamo-postgis@sha256:a8394ae2ce4763188c8783d61c6d6c6962b3a9a1b2f4449c476d8fc831321d90`. [P04 image verification](#p04-hosted-verification) covers the updated build. |
| Supporting services | Local mailbox, RustFS 1.1.0 and ClamAV 1.5.5 | Both [private service pins](../infra/compose/identity.yaml) passed local and hosted checks. |

## P05 booking handoff

**2026-12-21 · Local scope only.** The predecessor is [P04 approval](#p04-owner-approval) at local `3c0fde2`. Branch `p05-booking` contains contract-first commit `ddeeadc514b204d2e34fce72a007ed91f15d1932` plus uncommitted sources and documentation. Review `git diff 3c0fde2` **and** `git ls-files --others --exclude-standard` for new files. No P05 push, PR, merge or phase approval. The policy decisions in [ADR-019](../docs/02-decisions.md#p05-booking-decisions) are not approval of this implementation.

- R04 scheduling, R05, R06 and R07 through confirmation and cancellation: [OpenAPI 0.4.0](../contracts/openapi.yaml), 17 new operations (69 total), [generated client](../packages/api-client/index.d.ts), [V5](../apps/api/src/main/resources/db/migration/V5__booking.sql), [booking services](../apps/api/src/main/java/com/omnexa/gawamo/booking/internal/), catalog/provider eligibility, identity address snapshots and command checks, shared problems and outbox publication. The calendar row serializes changes; active `[start,end)` reservations have a GiST exclusion. Histories and ID-only events commit with transitions.
- [Web features](../apps/web/src/features/booking/), [private routes](../apps/web/app/%28identity%29/), public service actions, workspace navigation, login return, API feedback and responsive styles. [Test mapping](TRACEABILITY.md#p05-booking-evidence) includes the Java tests, [browser journey](../apps/web/tests/booking.mjs), [design regression](../apps/web/tests/design.mjs) and [smoke](../infra/scripts/smoke.mjs). See the [local guide](../README.md#try-local-booking).

### P05 local checks

Private temporary evidence directory `P05=/tmp/gawamo-p05-check.k1ayBTbt`, Compose project `gawamo-p05-check`, `GAWAMO_LOCAL_DIR=$P05/local`. Do not publish that directory or any local settings. Final verification used Corretto 21.0.13.1.2, pnpm 12.30.1 and PostgreSQL 18.7. Earlier focused runs also used the installed 21.0.13.0.11 JDK. No dependency or build tool changes.

| Command | Actual result and proof |
|---|---|
| `pnpm db:build`, `pnpm identity:build`, `pnpm db:up`, `pnpm identity:up` | PASS 0 each in the interrupted run; `results`, `baseline-db-build.log`, `baseline-identity-build.log`, `db-up.log`, `identity-up.log`. Reused the running test stack. |
| `pnpm install --frozen-lockfile`, `docker compose config --quiet`, `actionlint .github/workflows/foundation.yml` | PASS 0 each. `install.log`, unchanged lockfile, valid local config and workflow. |
| `pnpm contract:lint`, `pnpm contract:generate`, `pnpm contract:check` | PASS 0 each. `contract-lint.log`, `contract-generate.log`, `final-contract.log`. Drift check and one extension test passed. |
| `apps/api/mvnw -f apps/api/pom.xml -ntp -Dit.test=IdentityIT#competingCustomers verify` | PASS 0. One isolated integration test and 12 unit tests, `competing-customers.log`. Focused direct/quote/browser rerun also passed (`actions.log`). |
| `pnpm api:test`, `BOOKING_OUTPUT="$P05/booking" pnpm api:verify -Dbooking.browser.port=8080` | PASS 0 each. 12 unit including module boundaries, 19 integration tests, zero failures/errors/skips. Fresh and V1 → V3 → V4 → V5 migration, repeat, three real races and browser test. `final-unit.log`, `provider-verify.log`, `apps/api/target/{surefire,failsafe}-reports/`. The database refusal during the outage test is expected. |
| `pnpm lint`, `pnpm typecheck`, `pnpm test`, `pnpm build` | PASS 0 each. Six Vitest tests and 11 new dynamic routes. `provider-lint.log`, `final-types.log`, `provider-tests.log`, `final-build.log`. |
| `pnpm smoke`, `IDENTITY_OUTPUT="$P05/identity" pnpm --filter @gawamo/web test:identity` | PASS 0 each. Web/API, probes, request IDs, V5, extensions and identity regression. `final-smoke.log`, `provider-identity.log`. |
| `DESIGN_OUTPUT="$P05/design" pnpm --filter @gawamo/web test:design` | PASS 0. 18 isolation checks, five widths and keyboard regression, `design.log`. Booking browser captures: `booking/{direct,queue,calendar,quotes-mobile,quotes-desktop,quote-confirmed}.png`. Synthetic data only. |
| `git diff --check 3c0fde2`, new-file whitespace and conflict-marker check, `trivy fs --disable-telemetry --scanners secret --skip-dirs node_modules --skip-dirs .next --skip-dirs target --skip-files .env --no-progress --exit-code 1 --format json .` | PASS 0. No formatting findings or secret findings. Secret-only result is not a dependency or image scan. |
| `pnpm api:start`, `pnpm web:dev`, loopback `curl` to `/bookings` and readiness | Started locally, both probes PASS 0 (200 and UP). Stop both foreground processes before rerunning browser or smoke checks. |
| `pnpm scan`, `pnpm scan:image`, `pnpm scan:identity`, hosted CI | NOT RUN for P05. Full dependency and image verification remains outstanding. Publishing requires separate owner authorization. No CI evidence from earlier phases is counted for P05. |

**Recovery notes.** Earlier direct compile and clock runs failed (1) then passed (0), recorded in `results`. On resume, `pnpm` was initially missing (127) and Corepack could not find its launcher (1). Restored the pinned CLI outside the repo. The first direct TypeScript check failed on the interrupted slot/page types; the first build after the full-address preview failed (1) on empty selection. Both were repaired and rechecked. A browser stdout report warning was removed before the final run.

**Remaining work.** Obtain the outstanding gate results for the exact reviewed tree. Keep private development history unpublished. Local synthetic testing does not authorize real trade. Notifications, work start, completion, payment, disputes and reviews are not P05 features. [P06 communication](../prompts/P06-communication.md) stays NOT_STARTED until all gates pass and the owner explicitly approves P05.

## P04 owner approval

On 2026-12-21 the owner replied “I approve it” to the P04 handoff for [PR #1 at `8b1fcae`](https://github.com/Omenxa-PH/GawaMo/commit/8b1fcae3200f6d9cbdf278184faa230afe1e8f9a). Local revision `6515f92b6d583dfa401b0add973b8c4431906aa7` has the same Git tree, `ab06ed02ba83badd9f86670ff8fc9301f4e11281`. Approval covers R01 and the [P04 catalog portion of R04](TRACEABILITY.md#p04-catalog-evidence) under [ADR-018](../docs/02-decisions.md#p04-catalog-decisions). The PR remains open. Real trade eligibility and launch approval remain outstanding.

| Approval check | Result |
|---|---|
| `git status --short --branch`, `git diff --exit-code`, `git diff --cached --exit-code`, `git diff --check 95c99dc..HEAD` | PASS 0 each. Clean `p04-catalog` checkout before the approval record. |
| `git diff --name-status f6e148e..HEAD`, `git diff --exit-code f6e148e..HEAD -- . ':!tracking/STATUS.md' ':!tracking/TRACEABILITY.md'` | PASS 0 each. Only the two tracking files changed after the [verified build](#p04-hosted-verification). |
| `gh pr view 1`, `gh api` commit tree comparison with `git rev-parse 'HEAD^{tree}'`, `gh pr checks 1`, `gh run view 50759165812` | PASS 0 each. The reviewed head and tree matched. The first attempt failed to download Maven. [Attempt 2](https://github.com/Omenxa-PH/GawaMo/actions/runs/50759165812/job/156635108462) passed on the same revision. |
| `python3 -` report and evidence check | PASS 0. Local Surefire and Failsafe reports show 12 unit and architecture tests and 13 integration tests with zero failures, errors or skips. Five catalog captures and the query results are present. |

Only `tracking/STATUS.md` changed for this approval. Application tests were NOT RUN again for this documentation-only change. [P05 booking](../prompts/P05-booking.md) remains NOT_STARTED.

## P04 hosted verification

**At handoff · 2026-12-21 · [PR #1](https://github.com/Omenxa-PH/GawaMo/pull/1) · READY_FOR_REVIEW.** The [Foundation workflow](https://github.com/Omenxa-PH/GawaMo/actions/runs/50758417255) passed on `0b940ae` after two build corrections. The owner authorized publishing snapshots with GitHub no-reply metadata, followed by an image reproducibility correction with strict digest checks. Local history remains separate. [Owner approval](#p04-owner-approval) followed the handoff.

| Local revision | Published snapshot | Identical Git tree |
|---|---|---|
| P03 `95c99dc` | [main · bf998a4](https://github.com/Omenxa-PH/GawaMo/commit/bf998a48b3ceed1502d2477c611acede60124524) | `2ce1e5ad19bc3af68fa81fc6ed6810c32a9facde` |
| P04 `221ce28` | [p04-catalog · f8d554a](https://github.com/Omenxa-PH/GawaMo/commit/f8d554a5dd6a10acc9275fe1b0b04da37f0f3bdb) | `52307cb972876c3e983f47aa079eed559c97c795` |
| Date correction `9fece4a` | [989abfc](https://github.com/Omenxa-PH/GawaMo/commit/989abfc16987ab6c51d010b19217047c0736e51f) | `d04717c94f87fa0f43c0ac45376214f81a6dbb71` |
| Verified P04 `f6e148e` | [0b940ae](https://github.com/Omenxa-PH/GawaMo/commit/0b940ae60c8b57ca7b72542011cbde58ff62f973) | `74e18440a2c8b5f46215140f8827838d96b38589` |

| Command or gate | Result and proof |
|---|---|
| `git fsck --full --strict`, `git diff --check main..p04-catalog`, `cmp local.diff public.diff`, `git push` for each new branch, `gh pr create`, `gh api` commit checks | PASS 0 each. Two snapshot commits, matching 51-file diffs, no-reply author and committer on both. |
| [Baseline run](https://github.com/Omenxa-PH/GawaMo/actions/runs/50756409423) and [P04 run](https://github.com/Omenxa-PH/GawaMo/actions/runs/50756456996), `gh pr checks 1` | FAIL 1. The contract passed. Both `pnpm db:build` steps produced `3c64eda7…` against `6ba2ca89…`. Downstream scans, API, web and smoke checks were NOT RUN on these attempts. |
| `docker buildx build --no-cache` with the pinned epoch, amd64 and Docker archive options from [build-db.sh](../infra/scripts/build-db.sh), `docker image save`, `python3 compare.py` | Export and comparison commands exited 0. The uncorrected fresh local digest `e4d5f1b1…` also differed from the pin. The only changed file was the day field for the new locked `klogd` account. The hosted image archive was unavailable for comparison. |
| Two corrected no-cache exports, `python3 check-archive.py`, `docker compose config --quiet`, `pnpm db:build`, `pnpm scan:image` | PASS 0 each. Repeated digest `e698e593…`. All 14 filesystem layers match the approved local image. Only build history changed in the config. No high or critical findings. |
| `actionlint .github/workflows/foundation.yml`, `pnpm contract:check`, `pnpm scan:identity`, `pnpm scan`, `pnpm api:verify`, `SMOKE_WEB_PORT=3173 pnpm smoke`, `pnpm db:stop` | PASS 0 each. One contract test, 12 unit and architecture tests, 13 PostgreSQL integration tests, zero failures or skips. Isolated project `gawamo-p04-ci-check` stopped. Local logs in `/private/tmp/gawamo-p04-public.3s2xEoJK` include `checks.txt`, `archive-check.log`, `api-verify.log`, `smoke.log` and `scan-image.log`. |

**Cross-platform verification.** The [first correction](https://github.com/Omenxa-PH/GawaMo/actions/runs/50757703388) at public `989abfc` (local `9fece4a`) still failed `pnpm db:build` with exit 1. Native amd64 exported `a8394ae2…`. Two local layers included Rosetta cache directories. Omitting those cache entries from the comparison reproduced the native layer IDs. All three Dockerfiles now keep build caches on temporary mounts. ClamAV also needed the BusyBox date correction. The [ADR-004 correction](../docs/02-decisions.md#p01-implementation-record) retains a single strict digest for each image. No API, migration or package versions changed.

| Check | Local result and proof in the same log directory |
|---|---|
| Two `docker buildx build --no-cache` exports per service, `python3 final-compare.py` | PASS 0 each. Six clean exports. Each pair matched. All 14 PostGIS layers and the manifest matched the native runner. Runtime config stayed unchanged. See `final-compare.log` and `{postgis,objects,scanner}-clean{1,2}.log`. |
| `pnpm db:build`, `pnpm identity:build`, `pnpm scan:image`, `pnpm scan:identity` | PASS 0 each. All three pins matched. Zero high or critical findings. See `final-{db-build,identity-build,scan-db,scan-identity}.log`. |
| `pnpm api:verify`, `SMOKE_WEB_PORT=3173 pnpm smoke`, `pnpm db:stop` | PASS 0 each. 12 unit and architecture tests, 13 real integration tests, no skips or failures, packaged smoke passed. See `final-{api-verify,smoke,db-stop}.log`. |
| `pnpm lint`, `pnpm typecheck`, `pnpm test`, `pnpm build` | PASS 0 each. Six web tests and production build. See `web-{lint,typecheck,tests,build}.log`. |
| Isolated `infra/scripts/build-db.sh` against the original mismatched pin | Expected rejection, exit 1. The assertion of that rejection exited 0. See `digest-negative.log`. |
| `pnpm db:up`, `pnpm identity:up`, `pnpm --filter @gawamo/web test:identity`, `sh "$review/browser.sh"`, `pnpm identity:stop`, `pnpm db:stop` | PASS 0 each. Two isolated browser runs on the new images. Six identity captures, 35 catalog layout checks at five widths and one empty-state capture. No axe or overflow findings. See `identity-browser.log`, `catalog-browser.log` and `checks.txt` under the local log directory (`$review`). |
| `DESIGN_OUTPUT="$review/design-gallery" DESIGN_PREVIEW_PORT=4173 pnpm --filter @gawamo/web test:design`, `pnpm scan`, `git diff --check 95c99dc..HEAD` | PASS 0 each. 75 captures, 18 isolation probes, keyboard checks and the workspace scan. See `design-browser.log` and `final-scan-workspace.log`. |
| `gh run watch 50758417255 --exit-status`, `gh pr checks 1`, `gh run view 50758417255 --log` | PASS 0 each. [Hosted job](https://github.com/Omenxa-PH/GawaMo/actions/runs/50758417255/job/156631517623) verified all three strict digests, the contract test, 12 unit and architecture tests, 13 PostgreSQL integration tests and six web tests. Lint, typecheck, build, packaged smoke and all scans passed. See `50758417255.log`. |

**Review scope.** Review `git diff 95c99dc..f6e148e` locally or [the equivalent public diff](https://github.com/Omenxa-PH/GawaMo/compare/bf998a4...0b940ae). The original P03 snapshot on `main` still has the earlier image pins. The PR remains open. GitHub reported `main` unprotected. Branch protection settings were left unchanged. Keep the development history private when publishing subsequent revisions. [P05 booking](../prompts/P05-booking.md) requires explicit P04 owner approval.

## P04 catalog handoff

**Initial handoff · 2026-12-21 · R01 and the catalog portion of R04 verified locally.** The [subsequent hosted checks](#p04-hosted-verification) closed the CI blocker. The implementation is `a808be079a153d778e63cffba2cf908ba3c7bf0e` on `p04-catalog`, based on the P03 approval `95c99dc9b099b0ad0c3d541fca695197bbfedcbd`. Review `git diff --histogram 95c99dc..a808be0` for the 42 implementation files. The owner approved the scope in [ADR-018](../docs/02-decisions.md#p04-catalog-decisions) and later [approved P04](#p04-owner-approval).

- [Flyway V4](../apps/api/src/main/resources/db/migration/V4__catalog.sql), [catalog API](../apps/api/src/main/java/com/omnexa/gawamo/CatalogRoutes.java) and the [provider catalog interface](../apps/api/src/main/java/com/omnexa/gawamo/providers/api/ProviderCatalog.java) implement category administration, active service areas, fixed and quote offering management, publication and discovery. Read-time checks protect lists, detail and derivatives. Cabuyao remains the sole seeded area. Categories and offerings start empty.
- The operations asset service creates a separately scanned JPEG copy from pixels. Publication requires consent. Each image response rechecks resource visibility. Originals stay private. The local catalog projects zero reviews and a null average.
- [OpenAPI 0.3.0](../contracts/openapi.yaml) and [generated declarations](../packages/api-client/index.d.ts) add 15 operations. [Public pages](../apps/web/app/services/), [provider workspace](../apps/web/app/%28identity%29/provider/offerings/) and [Operations categories](../apps/web/app/%28identity%29/admin/categories/) use the actual API. [Traceability](TRACEABILITY.md#p04-catalog-evidence) records the delivered requirements.

### P04 checks

Local log directory `P04=/private/tmp/gawamo-p04-check`. Used Corretto 21.0.13.1.2, Node 26.15.1, pnpm 12.30.1, Trivy 0.77.0 and Docker Desktop 29.2.1 on arm64 with the pinned amd64 images. Logs below live under that private directory unless a checked-in path is linked. Each pass lists the actual command exit code.

| Command | Result and proof |
|---|---|
| `git status --short --branch`, `git diff --exit-code`, `git diff --cached --exit-code`, `git merge-base --is-ancestor 482cbf7 HEAD`, `git switch -c p04-catalog` | PASS 0 each. Confirmed the nested checkout, clean P03 approval and unchanged implementation since the approved revision. |
| `pnpm install --frozen-lockfile`, `pnpm env:init`, `docker compose config --quiet`, `(. infra/scripts/identity-env.sh && docker compose -f infra/compose/identity.yaml config --quiet)` | PASS 0 each. Lockfile and existing settings preserved. `install.log`. |
| `pnpm db:build`, `pnpm identity:build`, `pnpm db:up`, `pnpm identity:up` | PASS 0 each. All three image digests verified. Started isolated local test projects. `db-build.log`, `identity-build.log`, `final-db-up.log`, `final-identity-up.log`. |
| `pnpm contract:lint`, `pnpm contract:generate`, `pnpm contract:check` | PASS 0 each. Lint, generation, drift check and one contract tooling test. `contract-lint.log`, `contract-generate-final.log`, `contract-check-final.log`. |
| `pnpm api:test`, `pnpm api:verify` | PASS 0 each. 12 unit and architecture tests and 13 integration tests with zero failures or skips. Fresh V1–V4, staged V1 → V3 → V4, repeat migration, T01/T04/T16 and genuine local scan/private object flows. `api-test-final.log`, `api-verify-final.log`, `apps/api/target/{surefire,failsafe}-reports/`. |
| `pnpm lint`, `pnpm typecheck`, `pnpm test`, `pnpm build` | PASS 0 each. Six Vitest tests and 20 dynamic Next routes. `lint-final.log`, `typecheck-final.log`, `web-test-final.log`, `build-final.log`. |
| `sh "$P04/browser.sh"` | PASS 0. Separate synthetic verifier, Operations, provider and visitor sessions on the packaged build. Exercised real MFA enrollment, category activation/deactivation, profile and offering forms, image consent, public filters, browser Back and 404s after deactivation. 35 captures across seven routes and five widths with no axe or horizontal overflow findings. [Public mobile/tablet](p04/public-mobile-tablet.jpg), [public desktop](p04/public-desktop.jpg), [management mobile/tablet](p04/management-mobile-tablet.jpg), [management desktop](p04/management-desktop.jpg), [empty search](p04/empty-search.png). `catalog-browser-final.log`. |
| `docker compose exec -T db psql -X -P pager=off -v ON_ERROR_STOP=1 -U postgres -d gawamo < tracking/p04/query-plans.sql` | PASS 0. Runtime-role `EXPLAIN ANALYZE` with 30,000 synthetic offerings. The filtered keyset page used `offerings_public_price_page`. Text search used `offerings_public_search`. All scale fixtures rolled back. [SQL](p04/query-plans.sql), [results](p04/query-results.txt), `query-plans-final.log`. |
| `SMOKE_WEB_PORT=3173 pnpm smoke`, `IDENTITY_OUTPUT="$P04/identity-captures-final" pnpm --filter @gawamo/web test:identity` | PASS 0 each. Packaged home and catalog API, isolated probes, V4, correlated missing route and P03 browser regression. `smoke-final.log`, `identity-browser-final.log`. |
| `DESIGN_OUTPUT="$P04/design-gallery" DESIGN_PREVIEW_PORT=4173 pnpm --filter @gawamo/web test:design` | PASS 0. 75 baseline and design-fixture captures at five widths, 18 isolation probes and keyboard interaction. `design-final.log`. |
| `APP_ENV=staging APP_PUBLIC_BASE_URL=https://catalog.example.test APP_SESSION_COOKIE_SECURE=true infra/scripts/api.sh` with loopback `node --input-type=module -` HTTP assertions | PASS 0 for the local test harness. Confirmed empty categories and offerings and 404 for a previously eligible synthetic listing and derivative. `staging-api.log`. |
| `actionlint .github/workflows/foundation.yml`, `pnpm scan`, `pnpm scan:image`, `pnpm scan:identity` | PASS 0 each. Workflow lint, dependency and secret checks, pinned image scanning. `actionlint.log`, `scan-final.log`, `scan-db.log`, `scan-identity.log`. |
| `pnpm identity:stop`, `pnpm db:stop`, project-scoped `docker ps` | PASS 0 each. Both P04 Compose projects stopped. Isolated volumes retained. `initial-identity-stop.log`, `initial-db-stop.log`, `final-identity-stop.log`, `final-db-stop.log`. |
| `git diff --cached --check`, `git diff --check 95c99dc..HEAD` | PASS 0 each. Reviewed the implementation and gate artifacts. |
| Hosted GitHub Actions run at the P04 revision | See [hosted verification](#p04-hosted-verification) for the subsequent runs. |

### Resolved failures and outstanding work

The first API verification exited 1 on an unsupported Jackson setting. Explicit mode validation fixed startup. The next run exited 1 when the new integration scenario exhausted the shared loopback throttle budget. Resetting independent test fixture budgets preserved the production limiter and the throttle assertions. Initial typecheck, lint and preview tests each exited 1 while adapting to the newly available public routes. The final runs passed. The first packaged catalog harness exited 1 when MFA enrollment and login reused a TOTP time step. Waiting for the next step passed. The first query plan command exited 0 but the planner scanned and sorted a large result for the combined keyset filters. The correlated query applied the index before returning the page. The successful plan is linked above.

Real trade publication requires owner-approved categories and credential eligibility. P05 owns provider scheduling and booking snapshot coverage from T04. [P05 booking](../prompts/P05-booking.md) follows successful [P04 verification](#p04-hosted-verification) and explicit P04 phase approval.

## P03 owner approval

On 2026-12-21 the owner replied “I approve it” to the [P03 handoff](#p03-identity-handoff) for implementation `482cbf7ef19ea3601bd63ceea6b04a4a54f0f685` on `p03-identity`. No additional conditions were stated. The [evidence commit](TRACEABILITY.md#p03-identity-evidence) was `cb3d2e4df4f04cc327318a38aeed5b744053af2d`. Approval covers the local synthetic phase. Production launch remains blocked and R12 staff processing remains due in P09.

| Approval check at `cb3d2e4` | Result |
|---|---|
| `git status --short --branch`, `git diff --exit-code`, `git diff --cached --exit-code` | PASS 0 each. Clean branch and index before recording approval. |
| `git diff --name-status 482cbf7..HEAD`, `git diff --exit-code 482cbf7..HEAD -- . ':!tracking/STATUS.md' ':!tracking/TRACEABILITY.md' ':!tracking/p03/*.png'`, `git diff --check 66edf80..HEAD` | PASS 0 each. Only the two tracking files and four captures changed after the tested implementation. |
| `python3 -` revision, capture and test report check | PASS 0. Both records match the implementation SHA. All four linked PNGs match the tracked inventory. Existing Surefire and Failsafe reports each show 12 tests with zero failures, errors or skips. |

Only `tracking/STATUS.md` changed for approval. Application tests were NOT RUN again for this documentation-only change. P04 remains NOT_STARTED.

## P03 identity handoff

**At handoff · 2026-12-21 · READY_FOR_REVIEW.** Branch `p03-identity` starts at the P02 approval record `66edf80bfddfb51d2658d413ed7c31fcae9fd030`. Tested implementation `482cbf7ef19ea3601bd63ceea6b04a4a54f0f685`. Review `git diff --stat 66edf80..482cbf7` for the 98 implementation files. The follow-up records tracking and four synthetic browser captures only. [R02 and R03 local verification, R12 partial](TRACEABILITY.md#p03-identity-evidence).

**Approval scope.** The owner replied “Approve these P03 decisions and implement” to the four [ADR-017 decisions](../docs/02-decisions.md#p03-identity-decisions). This authorizes the scope and contract changes. Acceptance of the implementation remains with the owner.

**Inspection and changes.** Used the nested Git checkout `GawaMo/`. Checked the clean base, P02 approval, AGENTS, PLANS, workflows, P03, status and traceability, affected docs, V1, existing manifests, tests, OpenAPI and generated client. Preserved unrelated processes, ignored settings and prior database volumes.

- [V2](../apps/api/src/main/resources/db/migration/V2__identity_and_verification.sql) and [V3](../apps/api/src/main/resources/db/migration/V3__revocation_and_integrity.sql) add identity, provider, area, asset, audit, command and outbox storage with scoped privileges and revocation. Cabuyao citywide is the sole seed. No public provider fixtures.
- [API modules](../apps/api/src/main/java/com/omnexa/gawamo/) implement credentials, CSRF, sessions, staff TOTP and console, roles, throttling, accounts, addresses, privacy capture, private files, audited provider transitions and transactional email events with separate encrypted delivery. [OpenAPI](../contracts/openapi.yaml) 0.2.0 has 37 operations with [generated declarations](../packages/api-client/index.d.ts).
- [Web routes](../apps/web/app/%28identity%29/) and [features](../apps/web/src/features/identity/) use private dynamic shells, generated API types, role checks, generic messages and design components. [Local services](../infra/compose/identity.yaml), CLI scripts, CI, root commands, tests, documentation and the [reference register](../docs/13-references.md) changed together.

### P03 local checks

All final rows passed with exit 0 for each listed command. Local proof directory `LOG=/private/tmp/gawamo-p03-66edf80` is temporary. [Traceability](TRACEABILITY.md#p03-identity-evidence) contains the durable test references and synthetic captures. Used Corretto 21.0.13.1.2, Node 26.15.1, pnpm 12.30.1, Trivy 0.77.0 and local amd64 images under Apple Silicon emulation. Compose tests used `COMPOSE_PROJECT_NAME=gawamo-p03-local-check`. No other project was stopped.

| Command | Result and proof |
|---|---|
| `git status --short --branch`, `git diff --stat`, `git diff --cached --stat`, `git switch -c p03-identity` | PASS 0. Started from clean approved P02. |
| `pnpm install --frozen-lockfile`, `pnpm env:init`, `docker compose config --quiet`, `(. infra/scripts/identity-env.sh && docker compose -f infra/compose/identity.yaml config --quiet)` | PASS 0. Preserved existing settings. `final-install.log`, `final-init.log`. |
| `pnpm db:build`, `pnpm identity:build`, `pnpm db:up`, `pnpm identity:up` | PASS 0. All three image digests verified, loopback-only stack. `final-db-build.log`, `final-identity-build.log`, `dbup.log`, `identity-up3.log`. |
| `pnpm contract:lint`, `pnpm contract:generate`, `pnpm contract:check` | PASS 0. Lint, regenerate, no drift, one extension and management-isolation test. `final-contract-lint.log`, `last-contract:generate.log`, `last-contract:check.log`. |
| `pnpm api:test`, `pnpm api:verify` | PASS 0. 12 unit and architecture tests, 12 integration tests, zero failures, errors or skips. Includes fresh, V1 upgrade, repeat, real ClamAV and RustFS, TOTP, mail failure/retry and access matrix. `final-api-test.log`, `it9.log`, `apps/api/target/{surefire,failsafe}-reports/`. |
| `pnpm lint`, `pnpm typecheck`, `pnpm test`, `pnpm build` | PASS 0. Six Vitest tests across two files. Next built 15 dynamic routes plus home and missing-page routes. `final-ui-{lint,typecheck,test,build}.log`. |
| `IDENTITY_OUTPUT="$LOG/web-captures" pnpm --filter @gawamo/web test:identity` | PASS 0. Packaged browser journey, fragment clearing, no-store and no private email in protected HTML, six axe and overflow checks with zero findings. `browser4.log`, `web-captures/`. |
| `sh "$LOG/staff.sh"` using `infra/scripts/identity.sh enroll` twice and `infra/scripts/identity.sh recover` once | PASS 0. Temporary local terminal and Playwright harness used synthetic approval references, generated staff credentials and two separate TOTP sessions. Verifier downloaded and approved a synthetic submission. Operations suspended and reinstated. Two axe checks passed. `staff3.log`, [reproduction steps](../docs/P03-identity.md#supervised-staff-check). Real-world supervision remains an offline control. |
| `DESIGN_OUTPUT="$LOG/gallery-final" DESIGN_PREVIEW_PORT=4173 pnpm --filter @gawamo/web test:design` | PASS 0. 75 captures across five widths, no axe or overflow findings, 18 isolation probes, keyboard and interaction checks. `final-test-design.log`, `gallery-final/`. Preserved P02 gallery. |
| `SMOKE_WEB_PORT=3173 pnpm smoke`, `curl -s -o /dev/null -w '%{http_code}' http://127.0.0.1:59000/gawamo-private/` | PASS 0. Packaged pages, CSRF cookie, probes, correlated error, V1–V3 and extensions. Anonymous bucket listing returned HTTP 403. `last-smoke.log`. |
| `actionlint .github/workflows/foundation.yml`, `pnpm scan`, `pnpm scan:image`, `pnpm scan:identity` | PASS 0. Workflow syntax, dependency and secret checks, no high or critical findings reported on supported workspace or image targets. `final-.github-workflows-foundation.yml.log`, `last-scan.log`, `final-scan-image.log`, `final-scan-identity.log`. |
| `pnpm identity:stop`, `pnpm db:stop`, `docker ps --filter label=com.docker.compose.project=gawamo-p03-local-check --format '{{.Names}}'` | PASS 0. No running containers in the test project. Volumes and local keys retained. `final-identity-stop.log`, `final-db-stop.log`. |
| `git diff --cached --check`, `git diff --exit-code`, `git diff --check 66edf80..482cbf7` | PASS 0. Implementation diff reviewed. No unstaged changes at commit. |
| `python3 "$LOG/check-handoff.py"`, `git diff --exit-code 482cbf7 -- . ':!tracking'`, `git diff --check 66edf80` | PASS 0. Checked 179 local paths in 15 changed Markdown files, test report counts, implementation SHA, four captures, operation and route counts. Only tracking changed after the tested commit. |

### Failures addressed during P03

- Initial `pnpm api:verify` for storage failed 1 on OkHttp JVM resolution and boxed long arguments. Matched the SDK POM and stream signature. Later RustFS tests failed 1 on two 503s and the first `test:identity` failed 1 waiting for submission. Aligned the server, SDK and bucket creation region. See `assets.log`, `assets2.log`, `it2.log`, `browser1.log`. Subsequent verification runs through `it9.log` and browser runs through `browser4.log` passed.
- Candidate `trivy image` high/critical checks rejected the initial MinIO and Debian ClamAV images with exit 1. Alternative upstream builds also had findings. The first local scanner and object digest comparisons exited 1 against the previous pins. Pinned the rebuilt Alpine images after package fixes and checked both digests and scans again. See `objects.json`, `scanner.json`, `rustfs.json`, `clam-alpine.json`, `build-{scanner,objects}.log`.
- First `pnpm typecheck` and `pnpm build` failed 1 on a missing busy state. Supplied the control prop. First `pnpm smoke` failed 1 on occupied port 3000. Used 3173 for the packaged runner and 4173 for design preview to preserve unrelated listeners. See `ui1-{typecheck,build}.log`, `smoke1.log` and final results above.

### Owner review and outstanding work

**Production launch remains blocked.** Local synthetic files only. ClamAV warned its bundled database was over seven days old (`scanner-age.log`). Require managed fresh signatures, rescan and content controls, protected real storage, external mail, production key management, independently enforced staff enrollment/recovery and trusted proxy rate limiting. No live adapters or bypass. [Operating limits and launch blockers](../docs/P03-identity.md#launch-blockers) include trade eligibility, terms, consent and privacy work. Staff request handling, open jobs and holds, retention and deletion dry runs remain P09.

**NOT RUN** · Remote CI, native amd64 execution, real identity checks, live delivery, production infrastructure, staging, load, deployment and P09 privacy operations. All are outside this local gate. No real documents or external messages were used.

The [owner approval](#p03-owner-approval) closes this review. The next phase is [P04 catalog](../prompts/P04-catalog.md).

## P02 owner approval

On 2026-12-20 the owner replied “approve” to the request for visual approval of P02 at `866edf229bc94616a0927717d4738f77038c75f9` on `p02-design`. No additional conditions were stated. The [design handoff](#p02-design-handoff) and [gallery](p02/index.html) apply to that revision. [R13](TRACEABILITY.md#p02-design-evidence) remains IN_PROGRESS with partial T18 and T19 coverage.

At `5a86996`, only the status and traceability records differed from the reviewed commit. The checks below passed with exit 0 each. Application tests were NOT RUN again for this documentation-only approval.

| Check | Result |
|---|---|
| `git status --short --branch`, `git diff --exit-code`, `git diff --cached --exit-code` | Clean working tree and index before recording approval. |
| `git diff --name-status 866edf2..HEAD`, `git diff --exit-code 866edf2..HEAD -- . ':!tracking/STATUS.md' ':!tracking/TRACEABILITY.md'`, `git diff --check 9a1fa4f..HEAD` | No implementation or gallery changes and no whitespace findings. |
| `python3 -` revision and gallery check | The handoff and traceability reference the reviewed SHA. All 75 linked captures matched the tracked inventory for 15 views at five widths. |

Only `tracking/STATUS.md` changed for approval. [P03](../prompts/P03-identity.md) remains NOT_STARTED. Pilot area IDs, provider eligibility and evidence rules, admin TOTP enrollment, storage and recovery, secure email token delivery and account deactivation remain separate decisions.

## P02 design handoff

**At handoff · 2026-12-20 · READY_FOR_REVIEW · R13 IN_PROGRESS.** See [the gallery](p02/index.html), [inventory, licensing and route map](../docs/P02-design-review.md) and [partial T18/T19 evidence](TRACEABILITY.md#p02-design-evidence). Branch `p02-design` starts at `9a1fa4f3b55319a4ced1724d7eaa2b5cbd2cdf7a`, the owner approval record for P01 at `0af685d`. The tested implementation is `866edf229bc94616a0927717d4738f77038c75f9`. Review `git diff --stat 9a1fa4f..5a86996` for the full file list including the tracking follow-up.

**Scope.** Updated the Next app, local assets, tokens, layout and UI components, web package, lockfile, Vitest and smoke assertions. Added test-only role previews, Playwright and axe checks, gallery, README commands, design file and source notes. The brand and closed state remain visible without JavaScript. The production build contains only the public root and missing-page route with a retry boundary. No auth, business API, schema, migration, generated client, credentials, hosting or live service change. The separate sample runner uses the same Vite version already locked by Vitest.

**Inspection.** The parent blueprint is an older, unversioned snapshot. Initial parent Git probes returned 128 for status, log and file listing, 129 for diff options. Inside the actual checkout `GawaMo/`, `git status --short --branch`, `git log -6 --oneline --decorate`, `git diff --stat`, `git diff --cached --stat`, `git diff --exit-code 0af685d..HEAD -- ':!tracking/STATUS.md'` and `git switch -c p02-design` passed with exit 0. Read AGENTS, PLANS, workflows, P02, tracking, docs 01/03/04/05/08/11, relevant ADR and domain sections, manifests, locked tooling, V1, OpenAPI, app, tests, smoke and CI. Existing work tree was clean. The local database image tag was absent at preflight. The pinned rebuild below supplied it.

### Local verification

Logs under `/private/tmp/gawamo-p02-9a1fa4f/` can expire. Each command grouped in a row has the stated result. Used the P01 tools, Node 26.15.1, pnpm 12.30.1 and Corretto 21.0.13.1.2. Existing ignored local settings were preserved. Only local test services ran, and the Compose database was stopped with its volume intact.

| Command | Result and proof |
|---|---|
| `pnpm --filter @gawamo/web add -D -E playwright@1.66.1 axe-core@4.14.1 vite@8.4.4`, `pnpm install --frozen-lockfile`, `pnpm --filter @gawamo/web exec playwright install chromium --only-shell` | PASS 0 each. `add.log`, `frozen.log`, `browser.log`. Only development tooling added. |
| `pnpm db:build`, `pnpm api:verify` | PASS 0 each. Verified the P01 digest. 12 unit and module checks plus 6 real integration checks, zero failures or skips. `db-build.log`, `api-verify.log`, `apps/api/target/{surefire,failsafe}-reports/`. |
| `pnpm contract:check`, `actionlint .github/workflows/foundation.yml` | PASS 0 each. OpenAPI lint, generated drift and one extension test, workflow syntax. `contract.log`, `ci.log`. No regeneration needed. |
| `pnpm lint`, `pnpm typecheck`, `pnpm test`, `pnpm build` | Final PASS 0 each, 6 tests across 2 files, two static routes. `final-{lint,type,test,build}.log`. First typecheck failed 1 on native control props. Removed the field discriminator before spreading props. A later lint run failed 1 for browser globals. Declared them in the browser runner. Intermediate passes include `type-{2,3}.log`, `lint-{1,2,4}.log`, `unit-1.log`, `build-{1,2,3}.log`. |
| `pnpm --filter @gawamo/web preview:design`, `node node_modules/next/dist/bin/next start -H 127.0.0.1 -p 3172` (Next from apps/web) | Manual loopback inspection succeeded. Deliberate Ctrl+C returned 1 and 130 respectively. The automated runner starts and closes both servers. |
| `pnpm --filter @gawamo/web test:design` | First FAIL 1, 65 moderate landmark findings on the preview skip link. Moved it inside the header. Subsequent PASS 0 twice. 15 views × 5 widths, zero axe violations and zero detected overflow. All 18 production probes returned 404. `design-{1,2}.log`, `final-design.log` and [75 captures](p02/index.html). |
| `node /private/tmp/gawamo-p02-9a1fa4f/sheets.cjs`, `node /private/tmp/gawamo-p02-9a1fa4f/zoom.mjs` from apps/web for zoom, `node --input-type=module` for token contrast | PASS 0 each. Local contact sheets for visual inspection. Separate headless Chrome profile at 200% zoom measured 720 CSS px in a 1440px window for all 15 views, no horizontal scrolling. `zoom.log`. Text and focus results in traceability. |
| `pnpm env:init`, `docker compose config --quiet`, `pnpm db:up`, `pnpm smoke`, `pnpm db:stop` | PASS 0 each. Packaged web, probes, correlation, migration and extensions passed twice. `env.log`, `compose.log`, `dbup.log`, `smoke.log`, `dbstop.log`, `final-smoke.log`, `final-stop.log`. |
| `pnpm scan`, `pnpm scan:image` | PASS 0 each. No known pnpm advisories or high/critical findings in the configured workspace and image checks. `scan.log`, `final-scan.log`, `image.log`. |
| `git diff --cached --check`, `git diff --cached --exit-code -- apps/api contracts packages`, `git diff --check 9a1fa4f..HEAD`, `python3` local link and gallery inventory | PASS 0 each. No whitespace findings or API, migration or generated changes. Matched 75 images to the gallery. |
| Manual screen reader, physical devices, hosted CI, live API journeys, network failure and idempotency integration, deployment | NOT RUN. T18 and T19 are partial at this design gate. No production data, workflow or launch assurance. |

**Review findings.** Inspected all states at 360, 390, 768, 1024 and 1440px. Replaced overlapping sticky customer links with a normal row below the mobile header. Verified readable labels, image crops, price columns, keyboard focus and flow from stacked mobile controls to desktop summaries and queues. No remaining clipping seen. The [owner approval](#p02-owner-approval) closes the visual review gate.

## P01 owner approval

On 2026-12-20 the owner explicitly approved P01 at reviewed commit `0af685df2d5c398f4b9ad8040a9cf9435f7a5dc6` on `p01-foundation`. No additional conditions were stated. The [local gate evidence](#p01-foundation-handoff) applies to this revision. Hosted GitHub Actions remains unverified. [R14](TRACEABILITY.md#p01-foundation-evidence) remains IN_PROGRESS with partial T20 coverage.

Approval checks passed with exit 0 for `git status --short --branch`, `git rev-parse HEAD`, `git diff --exit-code 16b5a09..0af685d -- . ':!*.md'` and `git diff --check 1014538..0af685d`. A `python3 -` comparison (PASS 0) matched all 42 tracked non-Markdown files byte for byte with the tested export below. Only this status record changed for approval. P02 remains NOT_STARTED.

## P01 foundation handoff

### Database image remediation · 2026-12-20

**At handoff · READY_FOR_REVIEW · R14 IN_PROGRESS · T20 partial.** The owner authorized the Alpine image change. The P01 application at `e17a43d` plus [image hardening](../infra/compose/Dockerfile) at `16b5a0979b0f72fc24ef672f37267b19d73ec96a` passed the local gate. Review `git diff --stat 1014538..HEAD` on `p01-foundation`. This fix changes the Dockerfile, build script, Compose definition, FoundationIT, package scripts and CI workflow. The handoff updates README, ADR-004, the reference register and both tracking files. No changes to migrations, public contracts or generated types.

**Resolution.** The Debian image failed with 147 high or critical findings. An unmodified Alpine candidate still had 42. Five pinned Alpine upgrades and rebuilding gosu 1.20 with Go 1.27.5 cleared the scan without exceptions. [Compose](../compose.yaml), [Testcontainers](../apps/api/src/test/java/com/omnexa/gawamo/FoundationIT.java) and Trivy use the same local digest. The existing Debian volume is intact. No records were transferred. See the [command manifest](../README.md#command-manifest), [version evidence](../docs/13-references.md#p01-database-image--2026-12-20) and [test cases](TRACEABILITY.md#p01-foundation-evidence).

**Proof.** Exported the staged tree using `git checkout-index --all --prefix=/private/tmp/gawamo-build.z3S1DqAo/image-check/` (PASS 0). Used `COMPOSE_PROJECT_NAME=gawamo-p01-alpine` with a new volume and Docker Desktop 29.2.1 on Apple Silicon. Logs below are under `/private/tmp/gawamo-build.z3S1DqAo/` and can expire. Each command in a group has the stated exit code.

| Command | Result and proof |
|---|---|
| `pnpm install --frozen-lockfile`, `actionlint .github/workflows/foundation.yml` | PASS 0 each. `alpine-install.log`, `alpine-actionlint.log`. |
| `pnpm db:build` | PASS 0. `alpine-builddb.log`. The initial direct Buildx export failed 1 because timestamp rewriting conflicted with unpacking. The script exports an archive and loads it separately. Cold builds with arm64 and emulated amd64 Go builders yielded the same digest, `hardcold.log`, `hardnative.log`. |
| `infra/scripts/build-db.sh` with the digest replaced by zeros in a temporary checkout | Expected exit 1. `alpine-reject.log` shows the rejected mismatch. |
| `pnpm api:verify` | PASS 0. 12 unit and architecture tests plus 6 real integration tests. Zero skipped. `alpine-verify.log` and `image-check/apps/api/target/{surefire,failsafe}-reports/`. |
| `pnpm contract:check`, `pnpm lint`, `pnpm typecheck`, `pnpm test`, `pnpm build` | PASS 0 each. One contract test and two web tests. `alpine-{contract,lint,type,test,build}.log`. |
| `pnpm env:init`, `docker compose config --quiet`, `pnpm db:up` | PASS 0 each. `alpine-{init,compose,up}.log`. PostgreSQL 18.7, PostGIS 3.7.0, `btree_gist` 1.8 owned by gawamo_migration. |
| `pnpm smoke`, `pnpm db:stop`, repeated twice | PASS 0 each. Fresh V1 applied, then validated on restart with no new migration. Web, probes, request ID and database checks passed. `alpine-{smoke,stop1,repeat,stop2}.log`. |
| `pnpm scan`, `pnpm scan:image` | PASS 0 each. Workspace audit and Trivy checks passed. Zero high or critical findings for both Alpine and gosu. `alpine-scan.log`, `alpine-scanimage.log`. |
| `git diff --cached --check`, `python3 -` for local links, commands and template settings | PASS 0 each. No whitespace diagnostics. Checked 342 local links in 33 Markdown files, 19 documented commands and blank template passwords. |
| Native amd64 hosted GitHub Actions, prior release upgrade, business E2E, deployment and external services | NOT RUN. P01 requires local verification and CI syntax. No previous release or business flow exists. No publishing or deployment authorized. |

**Remaining risks.** [Pinned inputs](../infra/compose/Dockerfile) may age out of upstream package repositories. Rebuild, review the new digest and repeat the checks before changing pins. The fresh build needs Buildx with timestamp rewriting and a containerd image store. Native runner behavior remains to be confirmed. The [owner approval](#p01-owner-approval) closes this gate.

### Initial P01 verification before remediation

**2026-12-20 · R14 IN_PROGRESS · T20 partial.** Working checkout `GawaMo-Blueprint/GawaMo`, branch `p01-foundation`, base `101453819128b1fe0158bcc54071a9cbb2a58888`, implementation `e17a43d20df6884470a42b64009ed22d2658bb5a`. The implementation commit adds 40 files. Run `git diff --stat 1014538..HEAD` for the complete file manifest including the documentation handoff. P00 approval was verified against the preceding commit and the review SHA. The source tree was clean and contained only Markdown before P01.

**Scope.** Added the Maven API, strict Next workspace, typed client, [empty public contract](../contracts/openapi.yaml), [database bootstrap](../infra/compose/20-roles.sql), [V1 migration](../apps/api/src/main/resources/db/migration/V1__foundation.sql), local setup, smoke scripts and [CI](../.github/workflows/foundation.yml). The runtime role cannot write migration history or install extensions. Mail, storage and user-facing business operations are deferred. The [root guide](../README.md#command-manifest) lists entry points. The handoff updates README, docs 02, 05, 06, 08, 11, 12 and 13 and both tracking files.

**Original blocker, resolved above.** Trivy 0.77.0 reported 115 high and 1 critical finding in Debian 13.8, plus 30 high and 1 critical in `gosu` on the approved digest. The critical entries are `CVE-2026-6653` in libxml2 and `CVE-2025-68121` in the Go standard library. The result counts package findings. The image check remains mandatory in CI. Native amd64 GitHub execution is pending. All application and database execution was local.

**Proof.** All commands below ran locally with the approved JDK, Node and pnpm selected. Docker Desktop 29.2.1 ran the amd64 image on linux/arm64. A fresh export of the staged tree used a separate Compose project `gawamo-p01-verification`. Local logs are under `/private/tmp/gawamo-build.z3S1DqAo/` and may expire. See [named cases](TRACEABILITY.md#p01-foundation-evidence) for the suite breakdown. Each command grouped in a row has the listed exit status unless indicated.

| Command | Result and proof |
|---|---|
| `git status --short --branch`, `git log -2 --oneline`, `git diff --stat`, `git diff --cached --stat`, `git remote -v` | PASS 0 each in the P01 checkout. Verified the approved ancestry and Omenxa-PH/GawaMo remote. |
| `apps/api/mvnw -f apps/api/pom.xml --version` | PASS 0. Maven 3.10.3 and Corretto 21.0.13.1.2. The downloaded Maven ZIP matched Apache SHA-512. |
| `pnpm install --frozen-lockfile` | PASS 0 in both working and fresh trees. `fresh-install.log`. Initial `pnpm install` failed 1 with Node 22 selected. Explicit Node 26.15.1 fixed it. An optional `--offline` attempt failed 1 on a different sandbox store. |
| `pnpm env:init`, `docker compose config --quiet`, `pnpm db:up`, `pnpm db:stop` | PASS 0 each. Existing local configuration preserved on repeat initialization. Fresh database healthy and local databases stopped. `fresh-init.log`, `fresh-db.log`, `fresh-stop.log`. |
| `pnpm api:test`, `pnpm api:verify` | PASS 0 each. 12 unit/module tests plus 6 real database integration tests in verify. Zero skipped. `unit.log`, `fresh-api.log`, `apps/api/target/{surefire,failsafe}-reports/`. |
| `APP_ONLINE_PAYMENTS_ENABLED=true infra/scripts/api.sh` | Expected exit 1. Startup rejected the feature before connecting. `invalid.log`. |
| `pnpm contract:lint`, `pnpm contract:generate`, `pnpm contract:check` | PASS 0 each. One extension test. `fresh-contract.log`. A separate `openapi-typescript contracts/openapi.yaml --check -o <temporary-stale-file>` correctly returned 1 without overwriting the file. |
| `pnpm lint`, `pnpm typecheck`, `pnpm test`, `pnpm build` | PASS 0 each. Two Vitest tests. `fresh-lint.log`, `fresh-types.log`, `fresh-test.log`, `fresh-build.log`. |
| `pnpm smoke` | PASS 0 on first migration and repeat boot. PostgreSQL 18.7, PostGIS 3.7.0, btree_gist 1.8 owned by gawamo_migration. `fresh-smoke.log`, `smoke2.log`. |
| `actionlint .github/workflows/foundation.yml`, `git diff --cached --check` | PASS 0 each. `fresh-lintci.log` has no diagnostics. |
| `pnpm scan` | PASS 0. pnpm audit and Trivy workspace scan. `scanproject2.log`. |
| `pnpm scan:image` | FAIL 1. 147 high/critical findings. `scanimage2.log`. |
| `python3 -` local Markdown, manifest and template checks | PASS 0. Checked 324 links across 33 Markdown files, 18 root scripts and blank template passwords. An initial command parser exited 1 after matching the pnpm version in prose. Restricting matches to commands resolved the false positive. |
| Hosted GitHub Actions, previous-release upgrade, business E2E, staging, restore and deployment | NOT RUN. Local-only work, initial schema and later phase scope. Validation of a rerun on the same schema passed. |

## P00 handoff

**2026-12-20 · R01–R16 planning only.** Inspected the root, AGENTS, PLANS, README, P00, workflow and tracking files, required product, ADR, architecture, security, cash and reference documents, and relevant UX, data, domain, API, testing, operations and phase cross-references. No predecessor is required. No branch, base SHA or staged diff is available. No Git initialization or commit was made.

**Diff scope.** Added [P00-REVIEW.md](P00-REVIEW.md). Updated [official references](../docs/13-references.md), [traceability](TRACEABILITY.md) and this status. No ADR status, policy, schema, API, phase prompt, application or infrastructure change. No accounts, containers, secrets or real records were used.

**Input reference.** The 32 original Markdown files produced SHA-256 `6337d0f26e451ee664144387f1c07dacc0146e7340f85df306d0eaa22ccc9971` over the sorted checksum list. The temporary comparison copy is `/private/tmp/gawamo-p00.eB0engfd`. It matched before editing. This fingerprint cannot provide the reviewed commit required by the [approval workflow](../prompts/00-workflows.md#human-approval--next-phase).

### Inspection and gate evidence

Commands ran from the workspace root. Results below are the durable record. Multiple commands in a row have the stated exit code individually unless noted.

| Check | Commands | Result |
|---|---|---|
| Git | `git status --short --branch`, `git branch --show-current`, `git log -5 --oneline --decorate` | FAIL 128 each. No Git work tree. |
| Diffs | `git diff --stat`, `git diff --cached --stat` | FAIL 129 each. No index or repository diff available. |
| Files | `pwd`, `ls -la`, `find . -type d`, `find . -type f ! -name '*.md'` | PASS 0. Root, docs, prompts and tracking only. Zero non-Markdown files. |
| Host | `git --version`, `uname -sm`, `sw_vers -productVersion` | PASS 0. Git 2.51.0, Darwin arm64, macOS 26.5.1. |
| JDK | `/usr/libexec/java_home -V`, `java -version`, `javac -version`, `"$(/usr/libexec/java_home -v 21)/bin/java" -version`, `"$(/usr/libexec/java_home -v 21)/bin/javac" -version` | PASS 0. Four JDK entries. Default 25.0.2, explicit Java 21 runtime and compiler 21.0.13. |
| JS tools | `node --version`, `npm --version`, `corepack --version` | PASS 0. v22.20.0, 10.9.3 and 0.34.0 respectively. |
| Docker client | `ls -ld /Applications/Docker.app`, `docker --version`, `docker compose version`, `docker context show` | PASS 0. Desktop present, CLI 29.2.1, Compose v5.0.2, desktop-linux. |
| Docker server | `docker version --format '{{.Server.Version}} {{.Server.Os}}/{{.Server.Arch}}'`, `ls -ld "$HOME/.docker/run/docker.sock" /var/run/docker.sock` | FAIL 1 each. Missing desktop socket, system symlink points to it. Server version/architecture unknown. Nothing started. |
| Registry metadata | `curl --fail --silent --show-error --max-time 15 https://hub.docker.com/v2/repositories/postgis/postgis/tags/18-3.7` and `curl --fail --silent --show-error --max-time 15 https://registry.npmjs.org/@next%2feslint-plugin-next/16.5.3` | Initial FAIL 6 each on sandbox DNS. Read-only network retries PASS 0 each. One platform, two digests and a published plugin version. No image or package installed. |
| Official documentation | Manual primary-source review, no shell exit code | [Dated constraints](../docs/13-references.md). Static version checks only. No vendor account or runtime validation. |

Additional inventory commands and results, with temporary paths shown for local comparison only.

```text
PASS 0  rg --files --hidden -g '!.git' | sort
PASS 0  find . -type f | sort | wc -l                                      (32 before editing)
PASS 0  find . -type d | sort                                               (4 including root)
PASS 0  for name in java javac mvn node corepack pnpm npm tsc next psql pg_config docker docker-compose podman colima; do command -v "$name" || printf '%s not on PATH\n' "$name"; done
        Missing on PATH: mvn, pnpm, tsc, next, psql, pg_config, docker-compose, podman, colima.
PASS 0  shasum -a 256 tracking/*.md docs/13-references.md
PASS 0  find . -type f -name '*.md' -print | LC_ALL=C sort | xargs shasum -a 256 | shasum -a 256
PASS 0  mktemp -d /private/tmp/gawamo-p00.XXXXXXXX
PASS 0  cp -R AGENTS.md PLANS.md README.md docs prompts tracking /private/tmp/gawamo-p00.eB0engfd/
PASS 0  diff -qr /private/tmp/gawamo-p00.eB0engfd .                          (before editing)
```

### Documentation checks and diff reference

The before/after comparison found **29 unchanged files, 3 updated and 1 added**. The final tree excluding this self-referencing status file hashes to `8baeb09d288b8bbad80b0f25598f64f42ed84bb6107510753b17477d0a62e912` using the checksum command below. The temporary patch and checker are outside the workspace. The results and decisions are recorded here so they survive cleanup.

- **Static checks.** An initial inline `python3 -` inventory exited 0 but missed linked phase labels. Recounting with the actual table format gave 11 pilot phases and 35–68 days. The full check initially exited 1 because a planning summary repeated an R12 row label. Clarified that row and reran unchanged checks. PASS 0 for 271 local links and anchors, changed Markdown structure, scope, 16 IDs, 26 scenarios and unchanged implementation and approval states. The comparison confirmed 13 outstanding mapping differences.
- **Patch review.** The raw no-index diff uses local path prefixes. A reverse dry run rejected those paths. Normalizing only the patch headers allowed forward and reverse checks without applying anything. Exit 1 for the comparison commands indicates differences. The no-index whitespace check emitted no diagnostics. The separate forward patch check below enforced whitespace errors.

```text
PASS 0  mktemp -d /private/tmp/gawamo-review.XXXXXXXX
FAIL 1, then PASS 0  python3 /private/tmp/gawamo-review.f04Su7hm/check.py
PASS 0  find . -type f -name '*.md' ! -path './tracking/STATUS.md' -print | LC_ALL=C sort | xargs shasum -a 256 | shasum -a 256
DIFF 1  diff -qr /private/tmp/gawamo-p00.eB0engfd .
DIFF 1  git diff --no-index --stat /private/tmp/gawamo-p00.eB0engfd .
DIFF 1  git diff --no-index --check /private/tmp/gawamo-p00.eB0engfd .
DIFF 1  git diff --no-index /private/tmp/gawamo-p00.eB0engfd . > /private/tmp/gawamo-review.f04Su7hm/P00.diff
PASS 0  git apply --stat /private/tmp/gawamo-review.f04Su7hm/P00.diff
FAIL 128  git apply --check --reverse --whitespace=error-all /private/tmp/gawamo-review.f04Su7hm/P00.diff
PASS 0  sed -E '/^(diff --git |--- |\+\+\+ )/s@([ab])/(\./|private/tmp/gawamo-p00\.eB0engfd/)@\1/@g' /private/tmp/gawamo-review.f04Su7hm/P00.diff > /private/tmp/gawamo-review.f04Su7hm/P00.patch
PASS 0  git apply --check --reverse /private/tmp/gawamo-review.f04Su7hm/P00.patch
PASS 0  (cd /private/tmp/gawamo-p00.eB0engfd && git apply --check --whitespace=error-all /private/tmp/gawamo-review.f04Su7hm/P00.patch)
PASS 0  git apply --stat /private/tmp/gawamo-review.f04Su7hm/P00.patch
```

**P00 baseline manifest.** At kickoff, all eight checks were NOT RUN, with no exit codes or artifacts. There are no scripts, builds, migrations, tests or OpenAPI file to invoke. P00 prohibits containers and implementation. T01–T26 are planned scenarios, with zero executed, zero passed and zero failed. No security or launch assurance is inferred.

**Risks at initial handoff.** A–G awaited owner review. The approval below resolves the test stack and the [mapping gaps](TRACEABILITY.md#approved-mapping-reconciliation). Platform verification, credential safeguards, cancellation and cash dispute rules remain tracked at their own decision gates. Privacy, support, recovery, budget, staffing and service approvals remain open.

## Command manifest

Use the [root command manifest](../README.md#command-manifest) and [P01 verification results](#p01-foundation-handoff).

## Handoff template (append one entry per session)
- Date / phase / requirements:
- Repository branch, base SHA and diff summary:
- Files read and constraints confirmed:
- Files added/updated:
- Decisions / API/schema changes (link affected files):
- Test evidence (exact commands, exit codes, counts, artifact paths, PASS/FAIL/NOT RUN):
- Known limitations / failures / security risks / external blockers:
- What remains in current phase:
- Gate state (IN_PROGRESS/BLOCKED/READY_FOR_REVIEW); human approval recorded separately:
- Next prompt file (same phase if not done; next phase only after human approval):

## Owner approval entry (human or authorized explicit instruction)

**P00 APPROVED · 2026-12-20 · Repository owner in this conversation.** The owner's instruction was “approved all” in response to the review of `e4e557ddf5b95c286559e512b61632094d9a6cae` and the A–G decisions. The approval covers the [recorded decisions](P00-REVIEW.md#decisions-for-the-owner-before-p01) and the [phase sequencing](../PLANS.md#delivery-plan--phase-gates). The approved next phase is [P01](../prompts/P01-foundation.md), `NOT_STARTED`.

The local checkout is `/private/tmp/gawamo-p00-baseline.jsn1JK9P/checkout` on branch `p00-baseline`, with [Omenxa-PH/GawaMo](https://github.com/Omenxa-PH/GawaMo) as `origin`. The approval follow-up commit records only the approved documentation decisions and should be the starting point for P01. The reviewed baseline stays in its history.

**Evidence and limits.** The reviewed commit was clean and its 33 files matched the source workspace. The three inherited whitespace findings remain historical evidence. Docker was unreachable. Application tests, migrations, OpenAPI generation, CI, Compose and Testcontainers were NOT RUN. Review of enrollment/recovery, credentials, privacy, retention, business policies, vendors, staging and launch remains at the [named later gates](P00-REVIEW.md#decisions-that-can-wait-until-the-affected-work).

| Approval check | Result |
|---|---|
| `git status --short --branch`, `git log -1 --format='%H%n%s'`, `git remote get-url origin` | PASS 0 each in the review checkout. Clean branch, reviewed HEAD, selected remote. |
| `git diff --exit-code`, `git diff --cached --exit-code`, `git show -s --format='%H%n%T%n%s' HEAD` | PASS 0 each. Reviewed tree `20bb76d4ce6515000c8a23762462b789416c4ff5`. |
| `python3 -` review file comparison | PASS 0. All 33 reviewed files matched the source workspace before reconciliation. |
| `rg --files --hidden` with app manifest, SQL, test and workflow filters | Exit 1. No implementation files matched. |
| `docker version --format '{{.Server.Version}} {{.Server.Os}}/{{.Server.Arch}}'` | FAIL 1. Docker Desktop socket missing. |
| `python3 -` reconciliation checks | PASS 0. Checked local links in the 27 changed Markdown files, 16 requirement IDs, 26 scenario IDs, 52 matching mapping pairs, and the phase and implementation states. |
| `git diff --check`, `git diff --stat` against the reviewed commit | PASS 0 each. The approval follow-up changes 27 Markdown files. |

## P01 prerequisite check · 2026-12-20

The P01 scaffold request reached the P00 approval gate. P00 is BLOCKED pending an owner-approved baseline and decisions. P01 is NOT_STARTED. This entry is the only change from this check. R14, the API contract and the schema have no implementation evidence.

| Command | Result |
|---|---|
| `git status --short --branch`, `git log -4 --oneline --decorate` | FAIL 128 each. No Git work tree or revision. |
| `rg --files --hidden -g '!.git/**'` | PASS 0. The workspace contains the documentation pack. |
| `rg --files --hidden -g '!.git/**' -g 'pom.xml' -g 'mvnw' -g 'package.json' -g '*lock*' -g 'compose*.y*ml' -g '*openapi*' -g '*.sql' -g '*Test.java' -g '*.test.*' -g '.github/workflows/**'` | Exit 1. Zero matching foundation files. Build, migration, OpenAPI, CI and application checks were NOT RUN. |
| `docker version --format '{{.Server.Version}} {{.Server.Os}}/{{.Server.Arch}}'` | FAIL 1. The Docker Desktop socket is missing. Compose and Testcontainers verification were NOT RUN. |

Resume [P00](../prompts/P00-kickoff.md) with the baseline location and explicit decision on the [P00 recommendations](P00-REVIEW.md#decisions-for-the-owner-before-p01), including the Spring and JUnit versions. The [approval workflow](../prompts/00-workflows.md#human-approval--next-phase) requires a reviewed revision. P01 integration checks also require a reachable Docker engine.

## GitHub repository selection · 2026-12-20

The owner selected [Omenxa-PH/GawaMo](https://github.com/Omenxa-PH/GawaMo) as the repository. Git returned no refs for that remote, so there is no retrievable revision with P00 acceptance evidence. The local workspace is still a documentation snapshot. This entry records the repository choice only. P00 is BLOCKED and P01 is NOT_STARTED. No implementation, schema or contract changed, and no commit was created or pushed.

| Command | Result |
|---|---|
| `git ls-remote --symref https://github.com/Omenxa-PH/GawaMo HEAD`, `git ls-remote --symref https://github.com/Omenxa-PH/GawaMo` | PASS 0 each. No refs returned. |
| `git ls-remote --exit-code --heads --tags https://github.com/Omenxa-PH/GawaMo`, `git ls-remote --exit-code https://github.com/Omenxa-PH/GawaMo` | Exit 2 each. No matching refs. |
| `gh repo view Omenxa-PH/GawaMo --json nameWithOwner,defaultBranchRef,isPrivate,url` | FAIL 1. The GitHub API connection failed. |
| `git status --short --branch` | FAIL 128. No local Git work tree. |
| `rg --files --hidden -g '!.git/**' -g 'AGENTS.md' -g 'STATUS.md' -g 'pom.xml' -g 'package.json' -g '*lock*' -g 'compose*' -g '*.sql' -g '*Test.java'` | PASS 0. Only AGENTS.md and this status file matched. |
| `docker version --format '{{.Server.Version}} {{.Server.Os}}/{{.Server.Arch}}'` | FAIL 1. The Docker Desktop socket is missing. |

Build, migration, OpenAPI, CI, Compose and Testcontainers checks were NOT RUN. Resume [P00](../prompts/P00-kickoff.md) by establishing a reviewable baseline and resolving the outstanding [owner decisions](P00-REVIEW.md#decisions-for-the-owner-before-p01). P01 also needs a reachable Docker engine for its integration gate.

## Latest stable stack review · 2026-12-20

P00 documentation only. The owner's latest-stable direction is reflected in the [pin register](#approved-pins) and [version sources](../docs/13-references.md#latest-stable-release-recheck--2026-12-20). Node moves to 26.15.1 LTS. The known lint and Flyway compatibility ranges determine the TypeScript and PostgreSQL pins. No schema, API, feature or ADR status changed in the release review.

Review branch `p00-baseline` is in `/private/tmp/gawamo-p00-baseline.jsn1JK9P/checkout`, with origin set to the selected GitHub repository. The original review revision was `e4e557ddf5b95c286559e512b61632094d9a6cae`. The initial comparison snapshot is `/private/tmp/gawamo-p00-latest-input.YIKLAcTd`.

| Check | Result |
|---|---|
| `git status --short --branch`, `git branch --show-current` in the blueprint workspace | FAIL 128 each. The source workspace lacks Git metadata. |
| `git diff --stat`, `git diff --cached --stat` in the blueprint workspace | FAIL 129 each. No local Git index. |
| `git ls-remote --exit-code --symref https://github.com/Omenxa-PH/GawaMo` | Exit 2. No advertised refs. |
| `git clone --no-tags https://github.com/Omenxa-PH/GawaMo /private/tmp/gawamo-p00-baseline.jsn1JK9P/checkout` | FAIL 128. Sandbox DNS could not resolve GitHub. The separate `git -c init.templateDir= init --initial-branch=p00-baseline` and `git remote add origin` succeeded with exit 0. |
| `node --version`, `/usr/libexec/java_home -v 21 --exec java -version` | PASS 0 each. Node 26.15.1 and Corretto 21.0.13.0.11 observed. The JDK differs from the proposed patch. |
| `docker version --format '{{.Server.Version}} {{.Server.Os}}/{{.Server.Arch}}'` | FAIL 1. Docker socket missing. |
| Package and image metadata | Initial `curl` to the npm dist-tags endpoint failed DNS with exit 6. Read-only `python3 -` queries for seven npm `/latest` records and the PostGIS Docker Hub tag passed with exit 0. Exact sources and compatibility limits are recorded in the release recheck. |
| Documentation diff and links | `git diff --no-index --stat` against the input snapshot returned 1 for differences across the four Markdown files. `git diff --no-index --check` returned 1 with no whitespace diagnostics. The `python3 -` check for local links and unchanged approval, P01 and R14 states passed with exit 0. |
| Initial commit whitespace | `git diff --cached --check` in the review checkout returned 2 for inherited trailing spaces in `docs/05-architecture.md:77`, `docs/12-deployment.md:13` and `prompts/00-workflows.md:22`. The baseline preserves the original lines. |

P00 was BLOCKED at the release review. The subsequent [owner approval](#owner-approval-entry-human-or-authorized-explicit-instruction) closes that gate. Build, migration, module, OpenAPI, Compose and Testcontainers checks were NOT RUN.
