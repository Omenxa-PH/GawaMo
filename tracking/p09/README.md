# P09 release candidate | 2026-12-21/22 Manila

**BLOCKED. Do not advance to staging or launch.** The owner [approved the reviewed P09 candidate](../STATUS.md#p09-owner-approval) on 2026-12-22. The [approved scope](../../docs/02-decisions.md#p09-candidate-decisions) is unchanged and the [outstanding checks](#outstanding-review-record) remain open. No real customer data, external delivery, retention deletion, charges, deployment, commit or publication.

Local `p05-booking` HEAD `c36c885a3a36119e67ddc1194dc536f128641714`. Baseline: published snapshot `34f90cfd2e338d480eb4f5fa31db4bc0a2d8169b`. First P09: `a9f11a1ba10da93edd6440ae985dee38f0163849` before tracking, `4664d270872f38c16300097dc39c0e0f1b14628a` including tracking. Compare the latter with `60df7022f6bd643a98f720eb64d0e12036aa44da` for the tested ADR-025 application, tests, migration, contract, client and smoke changes, excluding follow-up guides and evidence. These are local trees from a separate index, not published commits.

## Priorities and decisions

| Priority | Finding and consequence | Owner and exit condition |
|---|---|---|
| P0 candidate | T20 has no dependency or image vulnerability disposition. Inventory and a clean secret check do not establish that there are no unaccepted high/critical findings. | Security/release owner: obtain current independent results on the candidate and pinned images, address findings and document disposition before review. |
| P0 real data | R12 is synthetic only. No approved issuer/recipient verification, delivery, correction, erasure, hold exceptions, legal retention or restore replay. No reviewed public `/privacy` or `/terms`. | Owner and qualified privacy/legal reviewers: sign the [inventory and controls](../../docs/09-security.md#candidate-data-inventory-and-impact-review), notices, terms and operating procedures; appoint a privacy contact, resolve assignment recovery and prove fulfillment. Keep real processing disabled. |
| P1 candidate | T16 has successful assertions on all 105 operations but no complete role/object evidence. T18 automated native zoom passed; human screen-reader and visual acceptance are missing. | QA: complete the [review record](#outstanding-review-record) with linked evidence, defects and reruns. |
| P1 launch | No authorized staging measurements, restore, rollback, alerts, UAT, or production operations approval. Local email, emulated containers and test worker configuration are not production. | Operations and owner: resolve [identity blockers](../../docs/P03-identity.md#launch-blockers), provider credential/safety rules, incident escalation, staffing, email and infrastructure readiness. Only after the P09 gate clears, repeat T21 and execute T22 in [P10](../../prompts/P10-deployment.md). |

## Route audit

`IdentityIT.registeredApiMatchesContract` compared live Spring `/api/v1` mappings with [OpenAPI 0.9.0](../../contracts/openapi.yaml). The [API guide](../../docs/08-api.md#executable-surface-through-p09) also matches: **105 methods and paths, zero extra or missing**. The generated [TypeScript client](../../packages/api-client/index.d.ts) is current. [IdentityContract](../../apps/api/src/test/java/com/omnexa/gawamo/IdentityContract.java) checks exercised JSON shapes and records asserted HTTP statuses. The [full-run report](contract-assertions.json) contains 105 distinct operation IDs with at least one 2xx assertion each, including binary reads. These are not 105 independent end-to-end journeys or proof of every denial.

| API first path segment (operations) | Requirements | Exercised surface |
|---|---|---|
| `auth` 10, `me` 8, `assets` 4 | R02,R03,R12 | Account, session, uploads and receipt flows |
| `areas` 1, `categories` 1, `offerings` 4, `providers` 18 | R01,R03,R04,R10 | Discovery, provider management, slots and reviews |
| `bookings` 16, `job-requests` 6, `quotes` 2 | R05-R07,R09-R11 | Work, lifecycle, cash, disputes and quotes |
| `conversations` 8, `notifications` 2 | R08 | Participant messaging and delivery |
| `admin` 25 | R03,R04,R08,R10-R12 | Verification, operations, support, four local/test privacy operations and redacted audit search |

Compared the built Next `app-paths-manifest.json` with the [screen guide](../../docs/04-screens.md). All **42** application pages are described. Route groups below omit the Next layout group names. `/_global-error` and `/_not-found` are framework fallbacks, not additional application pages.

| Group | Built paths (relative to group prefix where specified) |
|---|---|
| Public (5) | `/`, `/services`, `/services/[offeringId]`, `/professionals/[providerId]`, `/help` |
| Authentication (5) | `/register`, `/verify-email`, `/login`, `/forgot-password`, `/reset-password` |
| Account and customer (11) | `/account`, `/account/addresses`, `/book/[offeringId]`, `/bookings`, `/bookings/[bookingId]`, `/requests`, `/requests/new`, `/requests/[requestId]`, `/messages`, `/messages/[conversationId]`, `/notifications` |
| `/provider` (9) | root, `apply`, `profile`, `offerings`, `calendar`, `requests`, `requests/[requestId]`, `bookings`, `bookings/[bookingId]` |
| `/admin` (12) | root, `categories`, `providers`, `providers/[providerId]`, `verifications`, `verifications/[applicationId]`, `disputes`, `disputes/[disputeId]`, `reviews`, `privacy-requests`, `privacy-requests/[id]`, `audit` |

**Resolved: missing auditor API and page.** [AuditRoutes](../../apps/api/src/main/java/com/omnexa/gawamo/AuditRoutes.java) requires elevated `ADMIN_AUDITOR`. The [V12 view](../../apps/api/src/main/resources/db/migration/V12__redacted_audit_search.sql) leaves the runtime role without raw audit SELECT. The [search screen](../../apps/web/src/features/identity/admin.tsx) displays event ID, time, action and target type only. A target UUID can filter the query but is not returned. Successful reads record `AUDIT_SEARCH` without filter values. No export. The launch policies `/privacy` and `/terms` remain absent pending reviewed text. [Not found](../../apps/web/app/not-found.tsx) and [error](../../apps/web/app/error.tsx) are recovery surfaces, not literal `/404` and `/error` pages.

## Requirement and test evidence

Against the [acceptance catalogue](../../docs/11-testing.md#acceptance-catalogue), PASS below applies to the named local scenarios, not every possible state. Methods are in [IdentityIT](../../apps/api/src/test/java/com/omnexa/gawamo/IdentityIT.java), delegating to [BookingChecks](../../apps/api/src/test/java/com/omnexa/gawamo/BookingChecks.java) where applicable. The packaged `bookingBrowser` journey is additional proof for R01-R13. Historical approvals remain in [traceability](../TRACEABILITY.md).

| Requirements | Tests | Actual checks and limits |
|---|---|---|
| R01,R04 | T01,T04 | PASS `catalogPublicationSearchAndRevocation`, `sampleCatalog`: visibility, fixed/quote offerings, publication and suspension, pagination and 18 synthetic catalog entries with licensed images. |
| R02,R12 | T02 | PASS `upgradeSessionCsrfTokensThrottleAndRevocation`, `accountOwnershipVersionAndIdempotency`, `mailRetriesPrivatelyThenClearsDeliveryCopy`, packaged identity journey. Isolated mailbox only. |
| R03,R12 | T03 | PASS `cleanPrivateEvidenceDecisionsAndSuspension`, `runtimeCannotGrantStaffOrMutateAuditAndDecisions`: staff separation, MFA, verification decisions, private evidence. No real eligibility approval. |
| R04,R05,R07 | T05,T06,T25 | PASS `directCalendarRace`, `competingCustomers`, `bookingClockBoundaries`: snapshot and stale price/version, retries, real PostgreSQL exclusion and adjacent slots, Manila grid, lead and horizon. |
| R05-R07 | T07,T08,T09 | PASS `competingQuotes`, `deadlinesWithoutWorker`, `directCalendarRace`, `bookingCompletionLifecycle`: one winning quote, expiry without worker, cancellations, hold and lifecycle guards. |
| R08,R14 | T10,T11 | PASS `participantCommunication`, `notificationLeaseRecovery`: access, deduplication, read-only history, ordering, replay, lease reclaim, retries, dead letter and private notices. |
| R07,R09-R11 | T12,T13,T14,T15,T26 | PASS `bookingCompletionLifecycle`, `cashEventsAndSafeReads`, `cashCommandGuards`, `cashAndBookingDisputes`: exact centavos, safe reads, due/void/retry, disputes and holds, completion, single review and moderated aggregates. Synthetic cash records; no funds moved. |
| R01-R12 | T16 | PARTIAL. Existing session, CSRF/origin, resource ownership, mismatched staff roles, extra price field, disabled session, private file, chat, booking and cash tests passed. See [specific scenarios](#outstanding-review-record). No complete negative matrix across every action. |
| R03,R12 | T17 | PASS synthetic scope. `cleanPrivateEvidenceDecisionsAndSuspension`, `missingScannerNeverPromotesContent`, `privacyOperations`, `privacyHold`, `retentionDryRun`: size/type rejection, quarantine, harmless scanner marker, inaccessible evidence, privacy transitions, holds and counts. Policy review outstanding. |
| R13 | T18 | PARTIAL. Chromium, keyboard, layout, axe and native Chrome 200% checks passed for sampled states. Manual assistive technology and complete human visual review NOT RUN. |
| R13 | T19 | PASS exercised states: offline draft, slow mobile, conflict, retry, empty and error states, back/filter restoration, duplicate send and selected no-store checks. No installed PWA or exhaustive device coverage. |
| R14 | T20 | PARTIAL. [FoundationIT](../../apps/api/src/test/java/com/omnexa/gawamo/FoundationIT.java) fresh V12, repeat, privileges, GiST, outage probes; IdentityIT staged V1, V3, V4, V5, V6, V10, V11 then Spring V12. Build, modules, contracts, smoke and secret hygiene passed. Dependency/image risk gates and new hosted CI evidence absent. |
| R14 | T21,T22 | T21 PASS local candidate only, below. T22 NOT RUN, belongs to authorized P10. |
| R15,R16 | T23,T24 | DEFERRED, NOT RUN. PSP and native apps are outside this phase. |

### T16 fixture evidence

The [assertion report](contract-assertions.json) links operations to these test names. Actor and ownership expectations come from the scenarios, not from counting HTTP status codes. These rows describe exercised fixtures, not exhaustive coverage.

| Actor or state | Existing scenario | Observed behavior |
|---|---|---|
| Public visitor | `catalogPublicationSearchAndRevocation`, `cashAndBookingDisputes` | Publication and suspension affect discovery. Public ratings reflect visible reviews without moderation reasons. |
| Account or session change | `accountOwnershipVersionAndIdempotency`, `upgradeSessionCsrfTokensThrottleAndRevocation` | Account ownership, version, origin, CSRF and revocation assertions passed. |
| Customer or provider | `directCalendarRace`, `competingQuotes`, `competingCustomers` | Ownership and booking redaction checked; provider sees eligible leads and own bids, cannot bid on own job. |
| Participant or unrelated account | `participantCommunication`, `cashEventsAndSafeReads`, `cashAndBookingDisputes` | Unrelated conversation list empty, report queue metadata only, cash reads scoped to participants, cross-account case access denied. |
| Privacy operator | `privacyOperations`, `privacyHold` | Customer denied queue, detail isolated to assignee, closed detail unavailable, held participants preserved. |
| Auditor | `redactedAuditSearch` | Anonymous 401; customer, support and non-elevated auditor 403; elevated auditor 200, exact fields, time boundaries, stable tied timestamps, invalid filters 400 and recorded read. |

## Outstanding review record

| Check | Verified locally | Evidence still needed |
|---|---|---|
| T16 | [Fixture evidence](#t16-fixture-evidence), not an exhaustive matrix. | QA: map applicable actors, ownership and state to expected and observed results per operation, citing the test and assertion. Mark unverified cells explicitly. A status alone does not identify which rule ran. |
| T18 | Automated keyboard and layout samples below. | Human reviewer: record candidate, date, macOS, VoiceOver and browser versions. Using synthetic fixtures, follow registration, booking conflict and recovery, cash dispute, privacy resolution and audit search. Check labels, reading order, result/error announcements, focus after transitions, keyboard reachability and clipping at 200%. Record each outcome, defects, retest and visual decision. |
| T20 | Source secret report and dependency inventory only. | Release owner: provide independent reports identifying candidate, image digests, date, scope and high/critical disposition with remediation and retest evidence. No new reports supplied. |
| Launch | Synthetic procedures only. | Owner and qualified reviewer: record the responsible contact, approved PIA, notices, terms, identity verification, delivery, retention, hold exceptions and restore procedure. Do not attach real case data or credentials. |

## Restricted privacy rehearsal

[V11](../../apps/api/src/main/resources/db/migration/V11__privacy_operations.sql) adds the separately enrolled role, assignment and outcome constraints and narrow deactivation views. [PrivacyOperations](../../apps/api/src/main/java/com/omnexa/gawamo/identity/internal/PrivacyOperations.java) and [the operator screens](../../apps/web/src/features/identity/privacy.tsx) restrict open metadata, claim, assigned detail and resolution. New work takes shared active-account locks against disablement. Staff, open work, submitted quotes, holds and unreconciled cash prevent deactivation. The hold test checked both participants, HTTP 409 and a preserved case. This is not an exhaustive race proof for every blocker.

Tested all four request kinds; retrying a resolution gave one resolution audit entry. The browser checked redaction, keyboard claim and `HANDOFF`, removal of closed details, persisted outcome and a customer receipt containing only `id` and `status`. A handoff is a simulated referral, not an actual transfer or correction. See the [operator procedure, PIA and restore controls](../../docs/09-security.md#privacy-operations-synthetic-only).

[Read-only dry run](../../apps/api/src/test/java/com/omnexa/gawamo/RetentionDryRun.java), `SHOW transaction_read_only = on`. Counts repeated in `adr025-verify.log`; no retention writes or deletes. Equality at 24 hours or 30 days is recent, not eligible.

| Class | Boundary fixture (fictional) | Isolated PostgreSQL inventory |
|---|---|---|
| Pending upload | 1 eligible, 1 recent, 1 protected | 1 blocked, need unknown |
| Rejected verification | 1 eligible, 1 recent, 1 protected | 1 excluded, linked evidence |
| System logs | 1 eligible | Inventory absent, one blocker, not one log |
| Backups | 2 blocked | Inventory absent, one blocker, not one backup |

**Zero database records classified eligible.** Boundary fixtures demonstrate rules, not disposal volumes. Unknown need and missing inventories stay blocked; business, financial, trust and audit history is out of scope.

## Screen and performance evidence

Chromium 161.0.8219.4, Playwright 1.66.1, axe 4.14.1. Design suite: 23 packaged isolation probes, 15 stories at 360/390/768/1024/1440px (75 JPGs), zero reported findings. Its packaged home probes encountered the intentionally unavailable API; these include recovery states and isolated fixtures, not a populated production backend. The separate identity journey produced 6 PNGs; the packaged Spring journey produced 64 PNGs, checking axe and horizontal overflow. Queue, assigned form, audit, account, admin and provider workspaces ran at all five widths. Keyboard checks include skip link, search suggestions, filter and quick-view focus, navigation, claim, outcome type-ahead, reason, attestation and submit. `auditReview` follows the privacy resolution into search, checks Manila time conversion, invalid range focus, empty and reset states, paging, private responses and the absence of filters from the page URL.

**Native 200% zoom:** [15 measured views](zoom.json) in a disposable Chrome 159.0.8154.108 profile. Outer width stayed at 1440; CSS viewport 1440x813 to 720x406, pixel ratio 1 to 2, visual scale 1, browser zoom 2. No axe or horizontal overflow failures. All 15 final JPEG dimensions matched the recorded rendered sizes. Early CSS-sized captures cropped the content; discarded and repeated using rendered bounds. This is automated browser zoom, not a human screen-reader or zoom usability result.

Reviewed sample against the [design rubric](../../docs/03-design.md#L33):

| Actual screenshot | Observation |
|---|---|
| [V12 auditor, 360px](audit-360.png) | Search fields stack on mobile. Result omits target UUID, actor, reason and payload. |
| [V12 conflict, native 200%](conflict-zoom.jpg) | Full rendered bounds retained for review of the conflict and recovery controls. |
| [360px offline booking](offline-booking.png) | Warning sits above navigation, date choices wrap, focus and note remain visible; the draft survived reconnect. |
| [360px assigned case](privacy-detail-360.png) | One resolution action, full-width fields, wrapped review label and visible return link. |
| [390px cold home](cold-mobile.png) | Brand, local service search and real test API listings precede the footer. No invented review totals or trust badges. |
| [768px provider](provider-768.png) | Pending work, amount and deadline are scannable; confirmed queue shows an honest empty state. |
| [1024px privacy queue](privacy-queue-1024.png) | Active section and claim actions align with metadata rows; no request narrative. |
| [1440px quotes](quotes-desktop.png) | Prices and Manila windows align for comparison. Customer-only synthetic address marker, no real personal data. |

The other six images are retained V11 samples. No overlap observed in the sample. The [offline indicator](../../apps/web/src/components/layout/connection.tsx) uses browser connection state, not a guarantee of server availability. Checked no-store on selected private shells and the receipt response, zero Cache Storage entries and zero service worker registrations in the tested booking context. Other engines, physical devices, complete manual review and WCAG certification are not claimed.

**Cold mobile:** one V12 390x844 sample, cache disabled, 1.6 Mbps down / 750 kbps up, 150 ms latency, 4x CPU slowdown. LCP **1,256 ms** against 2,500 ms; V11 sample 1,228 ms. Synthetic local Chromium samples, not field percentiles.

**T21 local candidate: PASS.** [CandidateLoad](../../apps/api/src/test/java/com/omnexa/gawamo/CandidateLoad.java), [V12 samples](adr025-load.json.gz) at 2026-12-21T16:20:47.308365Z and [V11 baseline](candidate-load.json.gz) at 2026-12-21T15:16:02.444755Z. Each run: isolated test API and PostGIS, 20 fictional providers, 60 published offerings, 100 customers/VUs. Staggered 30s ramp, 120s steady, approximately one request per VU per second. 13,560 total, 12,000 steady (100 requests/s). Nearest rank from steady `micros`, only `offsetMs >= 30000`.

| Route or group | Steady requests per run | V12 p95 | V11 p95 | Status |
|---|---:|---:|---:|---|
| Browse | 3,600 | 10.239 ms | 9.864 ms | 200 |
| Detail | 3,600 | 8.772 ms | 8.018 ms | 200 |
| Availability | 3,600 | 17.894 ms | 17.518 ms | 200 |
| All reads | 10,800 | 15.004 ms | 14.656 ms | PASS <500 ms |
| Pending booking POST | 1,200 | 33.116 ms | 32.025 ms | 201, PASS <1,000 ms |

Each run: unexpected errors 0/12,000 (<1%), no expected conflicts in this workload, zero deadlocks, peak sampled lock waits 0 (one-second sampling can miss short waits). All 1,356 successful creates including ramp matched persisted pending bookings. No booking confirmations in this benchmark. Loopback excludes public network, staging proxy and production workers; scheduled workers paused in the test profile. These two local samples do not establish production capacity or attribute timing differences to V12.

## Command register

Local macOS Apple Silicon, Corretto 21.0.13.1.2, Maven wrapper 3.10.3, Node 26.15.1, pnpm 12.30.1. Pinned amd64 test images on Apple Silicon. `$RC` was `/private/tmp/gawamo-p09.wm7F9ynU`, an isolated source copy with separate Compose projects, ports and private configuration. Temporary logs are local only, not committed artifacts. Do not publish the private directory, mailbox, environment, cookies or raw logs. The links above and the inventory archives below are the retained evidence.

For compactness, `P` below means `pnpm --dir "$RC"`, `M` means `"$RC/apps/api/mvnw" -f "$RC/apps/api/pom.xml" -ntp`. Build and packaged browser runs used `APP_INTERNAL_API_URL=http://127.0.0.1:18119`. Compose/smoke/identity used `GAWAMO_LOCAL_DIR="$RC/private"`, DB 55449, `APP_OBJECT_PORT=59119 APP_SCAN_PORT=53419 SERVER_PORT=18119 MANAGEMENT_SERVER_PORT=18120`. All PASS rows exited 0. NOT RUN has no exit code.

### ADR-025 and V12

| Command | Result and proof |
|---|---|
| `pnpm contract:generate`, `pnpm contract:check`, `pnpm typecheck`, `pnpm lint`, `pnpm test`, `P build` | PASS; contract lint, type generation, drift and extension test, 8 web tests in 2 files, 42 Next pages including `/admin/audit`. |
| `M '-Dit.test=FoundationIT#validatesFreshMigrationAndRepeatRun,IdentityIT#redactedAuditSearch+registeredApiMatchesContract+runtimeCannotGrantStaffOrMutateAuditAndDecisions+upgradeSessionCsrfTokensThrottleAndRevocation' -Dserver.address=127.0.0.1 verify -l "$RC/adr025.log"` | PASS; 12 unit, 5 integration. |
| `BOOKING_OUTPUT="$RC/adr025-browser" M '-Dit.test=IdentityIT#bookingBrowser' -Dbooking.browser.port=18119 -Dbooking.browser.web.port=3219 -Dserver.address=127.0.0.1 verify -l "$RC/adr025-browser.log"` | PASS; 12 unit, 1 integration including the MFA search journey. |
| `M '-Dit.test=IdentityIT#redactedAuditSearch+registeredApiMatchesContract' -Dserver.address=127.0.0.1 verify -l "$RC/adr025-matrix.log"` | PASS on rerun; 12 unit, 2 integration. Initial test compile failed on stale route diagnostics; replaced with operation ID. |
| `M '-Dit.test=IdentityIT#participantCommunication+cleanPrivateEvidenceDecisionsAndSuspension+catalogPublicationSearchAndRevocation' -Dserver.address=127.0.0.1 verify -l "$RC/adr025-lists.log"` | PASS; 12 unit, 3 integration. Added conversation and report list assertions; included binary status checks in the collector. |
| `DESIGN_OUTPUT="$RC/adr025-design" DESIGN_NATIVE_ZOOM=1 P --filter @gawamo/web test:design` | PASS with pipefail; 75 standard and 15 zoom captures. See [measured zoom](zoom.json). |
| `BOOKING_OUTPUT="$RC/adr025-final" P api:verify -Dbooking.browser.port=18119 -Dbooking.browser.web.port=3219 -Dserver.address=127.0.0.1 -l "$RC/adr025-verify.log"` | PASS; 12 unit, 32 integration discovered, 30 passed (6 FoundationIT, 24 IdentityIT), 2 conditional skips, zero failures/errors. [Full assertions](contract-assertions.json) saved before opt-ins. 64 PNGs, `$RC/adr025-final/mobile.json`. |
| `M -Dcandidate.load=true '-Dit.test=IdentityIT#candidateLoad' -Dserver.address=127.0.0.1 verify -l "$RC/adr025-load.log"` | PASS; separate conditional load integration, zero failures/errors/skips. V12 results above reproduced from the raw samples. |
| `M '-Dit.test=IdentityIT#sampleCatalog' -Dcatalog.preview=verify -Dserver.address=127.0.0.1 verify -l "$RC/adr025-catalog.log"` | PASS; 12 unit, separate conditional 18-photo catalog integration, zero failures/errors/skips. |
| `P identity:up`, `SMOKE_WEB_PORT=3219 P smoke`, `IDENTITY_OUTPUT="$RC/adr025-identity" P --filter @gawamo/web test:identity`, `P identity:stop`, `P db:stop` | PASS; isolated V11 to V12, probes, extensions, packaged registration and mailbox, reset, receipt, addresses, application, role denial. Six PNGs. Dedicated services stopped, volumes retained. |
| `pnpm scan`, `pnpm scan:image`, `pnpm scan:identity` | NOT RUN. No independent dependency or image disposition provided. |

Focused runs are not added to the main counts. The initial collector covered 103 operation IDs and 100 successes; the final [report](contract-assertions.json) supersedes it. Ruby parsed OpenAPI and matched the guide method/path set and all 105 report IDs with successful assertions; Node checked all 42 listed pages against the packaged Next manifest (PASS, exit 0).

### V11 baseline only

| Command | Result and proof |
|---|---|
| `P install --offline --frozen-lockfile`, `P env:init`, Compose config check, `P identity:up` | PASS; 202 reused packages, isolated services. Pinned images reused, `db:build` and `identity:build` NOT RUN this phase. |
| `pnpm contract:lint`, `pnpm contract:generate`, `pnpm contract:check` | PASS; lint, generated drift and 1 extension test. |
| `pnpm typecheck`, `P lint`, `P test`, `P build` | PASS; 2 web test files, 8 tests, 41 application pages. Final lint passed after keyboard test edit. |
| `DESIGN_OUTPUT="$RC/design" P --filter @gawamo/web test:design` | PASS with pipefail; `$RC/design/index.html`, [design harness](../../apps/web/tests/design.mjs). |
| `SMOKE_WEB_PORT=3219 P smoke`, `IDENTITY_OUTPUT="$RC/identity" P --filter @gawamo/web test:identity` | PASS; web, private probes, request ID, V11 and extensions; registration, mailbox verification, reset, receipt, address, application and role denial. [Identity harness](../../apps/web/tests/identity.mjs), `$RC/identity/`. |
| `BOOKING_OUTPUT="$RC/browser-final" P api:verify -Dbooking.browser.port=18119 -Dbooking.browser.web.port=3219 -Dserver.address=127.0.0.1 -l "$RC/verify-final.log"` | PASS; 12 unit (11 startup, 1 boundaries), 31 integrations discovered, 29 passed (6 FoundationIT, 23 IdentityIT), 2 conditional skips below, 0 failures/errors. [Browser harness](../../apps/web/tests/booking.mjs), `$RC/browser-final/mobile.json`, `$RC/apps/api/target/failsafe-reports/`. |
| `M '-Dit.test=FoundationIT,IdentityIT#sampleCatalog' -Dcatalog.preview=verify verify -l "$RC/catalog.log"` | PASS; 12 unit, 7 integrations including separate catalog scenario. |
| `M -Dcandidate.load=true '-Dit.test=IdentityIT#candidateLoad' -Dserver.address=127.0.0.1 verify -l "$RC/load.log"` | PASS; 12 unit and 1 isolated load test. Both conditional scenarios ran separately; repeated tests not added to main totals. |
| `GAWAMO_LOCAL_DIR="$RC/private" P identity:stop`, `GAWAMO_LOCAL_DIR="$RC/private" P db:stop` | PASS; isolated scanner, store and DB stopped, volumes retained. |
| `pnpm scan`, `pnpm scan:image`, `pnpm scan:identity` | NOT RUN. No vulnerability assessment or clean dependency/image gate claimed. |

Focused checks included fresh/upgrade, `privacyOperations`, `retentionDryRun+cashAndBookingDisputes+privacyHold` and `registeredApiMatchesContract` (PASS, also covered in final verification; `$RC/focused.log`, `$RC/routes.log`). Earlier failures: combined fixture reached HTTP 429, stale incremental classes, preview-only Next Link environment and outdated search selector. Split the hold scenario without relaxing limits, recompiled in isolation and corrected the preview harness. Earlier unsuccessful development exit codes not retained. The first full run exited 0 but logged workers reaching a stopped database. Closing the foundation context removed those scheduling errors on rerun. The deliberate database outage still produces pool/teardown warnings; startup also reports amd64 emulation. No production scheduling change. Focused `M '-Dit.test=IdentityIT#bookingBrowser' -Dbooking.browser.port=18119 -Dbooking.browser.web.port=3219 -Dserver.address=127.0.0.1 verify` initially failed waiting for resolution (`operator.log`); explicit select type-ahead and control focus checks passed (`operator2.log`, exit 0), then the full run passed. No tests disabled.

## Inventory artifacts

Trivy 0.77.0 source hygiene and dependency inventory only. The V12 follow-up used the same secret-only command below with `--output "$RC/adr025-secret.json"` (PASS, exit 0). The V11 dependency inventory is retained because dependency inputs did not change. It includes development packages, not a runtime image SBOM or a complete deployed graph.

The published V11 and V12 secret-only reports omit the local Git `Metadata.Author` and `Metadata.Committer` fields. All other JSON fields, including results, match the private originals. Checksums below identify the published archives.

- [V12 source report](adr025-secret.json.gz): zero reported matches in scanned inputs on 2026-12-22 Manila. Same exclusions as V11. SHA-256 `c9911a103516e94f6b04db0723317b1c1a447914fe148f12de9b71f2a6a50584`.
- [V12 asserted statuses](contract-assertions.json): operation ID, scenario name and asserted codes only. SHA-256 `751f0d039c600c8de4ca2d57c2257bacbed26d3d021db270d6a01c37ee2b8c80`.
- [V12 cold mobile sample](mobile.json): browser, LCP and target in milliseconds. SHA-256 `fb881a580d75656c6bb751a531816ddfdf4a840c357daac42485921dd7e1edfb`.
- [V12 T21 samples](adr025-load.json.gz): run metadata, counts, route, status, offset and duration only. SHA-256 `af9f4d129ac52ce815a0f223692b5c3a0d489e0d0770b1d8e016b61d2613097c`.
- [Native zoom measurements](zoom.json): dimensions, browser version and scale, SHA-256 `2009ae6808a80cf0ea656d84a20acd680fb237525fe55f67eb196877fbef0294`.

V11 baseline commands and archives (both commands exited 0 from the checkout):

```sh
trivy fs --disable-telemetry --scanners secret --skip-dirs node_modules --skip-dirs .next --skip-dirs target --skip-files .env --no-progress --exit-code 1 --format json --output "$RC/secret-final.json" .
trivy fs --disable-telemetry --format cyclonedx --include-dev-deps --skip-dirs target --skip-dirs .next --skip-dirs node_modules --skip-files .env --offline-scan --no-progress --output "$RC/candidate.cdx.json" .
```

- [Secret-only report](secret-final.json.gz): 0 reported matches in scanned inputs. Excludes `.env`, generated directories and Git history. SHA-256 `07f2e87ebaf0015e98e4288fd8b741edf7a0a44168e5b4e42b2813a4832f049d`.
- [CycloneDX 1.7 SBOM](candidate.cdx.json.gz): 360 components (87 Maven, 271 npm, 2 without package URLs). SHA-256 `04e12c865772d6400520ab9723c668a06826a102dd326ba8c9c73758b0dee96c`.
- [T21 samples](candidate-load.json.gz): timestamp, pacing, aggregates and route, status, offset and duration per request; no request payloads. SHA-256 `e6557070c28b6279522163fe0c5020818ac500bb65f92859a42608f63f2796fc`.