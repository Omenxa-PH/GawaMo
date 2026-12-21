# Requirement → tests traceability

All IDs originate in docs/01-product.md and docs/11-testing.md. Initial state NOT_IMPLEMENTED for every row. As implemented, replace status with IN_PROGRESS / VERIFIED / BLOCKED and add actual test/code/artifact paths and commit. VERIFIED requires execution evidence. Separate P11/P12 deferred. Do not delete requirement IDs.

| Requirement | Phase(s) | Tests | State | Evidence |
|---|---|---|---|---|
| R01 | P04 | T01,T16 | VERIFIED | [P04 catalog checks](#p04-catalog-evidence) |
| R02 | P03 | T02,T16 | VERIFIED | [P03 accounts and session checks](#p03-identity-evidence) |
| R03 | P03 | T03,T16,T17 | VERIFIED | [P03 local verification only](#p03-identity-evidence) |
| R04 | P04,P05 | T01,T04,T16,T25 | VERIFIED | [P04 catalog](#p04-catalog-evidence) and [P05 scheduling](#p05-booking-evidence), synthetic data |
| R05 | P05 | T05,T06,T08,T16,T25 | VERIFIED | [Direct requests, concurrency and deadlines](#p05-booking-evidence), local and hosted |
| R06 | P05 | T06,T07,T08,T16 | VERIFIED | [Quote competition, visibility and expiry](#p05-booking-evidence), local and hosted |
| R07 | P05,P08 | T05,T06,T08,T09,T12,T16 | VERIFIED | [P05 transitions through cancellation](#p05-booking-evidence); [P08 direct and quoted completion, holds, and suspension safety](#p08-lifecycle-and-cash-evidence) |
| R08 | P06 | T10,T11,T16 | VERIFIED | [P06 local PostgreSQL and browser evidence](#p06-communication-evidence); [owner approved](STATUS.md#p06-owner-approval) |
| R09 | P07,P08 | T12,T13,T16,T26 | VERIFIED | [PostgreSQL and multi-role browser cash acknowledgment and disputes](#p08-lifecycle-and-cash-evidence); P07 due/void foundation retained |
| R10 | P08 | T12,T14,T16,T26 | VERIFIED | [Review, visible rating and moderation behavior verified](#p08-review-and-suspension-evidence); [owner-approved support-only metadata](../docs/02-decisions.md#p08-review-moderation-privacy) |
| R11 | P08 | T13,T15,T16 | VERIFIED | [Participant dispute, scoped support resolution and audit](#p08-lifecycle-and-cash-evidence); [suspension and moderation safeguards](#p08-review-and-suspension-evidence) |
| R12 | P03,P09 | T02,T03,T16,T17 | BLOCKED | [P03 capture and private evidence](#p03-identity-evidence) · [P09 synthetic staff and retention tests; review outstanding](#p09-candidate-evidence) |
| R13 | P02 + all UI phases,P09 | T18,T19 | BLOCKED | [P02 partial T18 and T19](#p02-design-evidence) · [P03 browser checks](#p03-identity-evidence) · [P04 catalog captures](#p04-catalog-evidence) · [Frontend refresh](#frontend-refresh-evidence) · [P09 manual evidence missing](#p09-candidate-evidence) |
| R14 | P01,P06,P09,P10 | T11,T20,T21,T22 | BLOCKED | [P01 partial T20](#p01-foundation-evidence) · [P04 hosted checks](#p04-catalog-evidence) · [P06 T11](#p06-communication-evidence) · [P09 inventory and local T21; T20 incomplete, T22 pending](#p09-candidate-evidence) |
| R15 | P11 | T23 | DEFERRED | — |
| R16 | P12 | T24 | DEFERRED | — |

For each actual test record exact file and test case name, result, command, commit/date and CI artifact path. Partial test coverage does not make requirement VERIFIED. R14 is not fully verified until restore and deployment evidence. Historical results remain meaningful only for tested revision; regression run on final release required.

## P09 candidate evidence

2026-12-21/22 Manila, follow-up source/test tree `60df7022f6bd643a98f720eb64d0e12036aa44da` against the initial P09 tree `4664d270872f38c16300097dc39c0e0f1b14628a`. [Status and scope](STATUS.md#p09-quality-handoff), [test-by-test results](p09/README.md#requirement-and-test-evidence), [command register](p09/README.md#command-register). Local evidence only; no new hosted CI. [Owner approval of the reviewed candidate](STATUS.md#p09-owner-approval) does not close the outstanding evidence requirements for R12-R14.

- R01-R11: [IdentityIT](../apps/api/src/test/java/com/omnexa/gawamo/IdentityIT.java) and [BookingChecks](../apps/api/src/test/java/com/omnexa/gawamo/BookingChecks.java) passed the listed regression scenarios. `registeredApiMatchesContract` checked [live mappings](../apps/api/src/test/java/com/omnexa/gawamo/IdentityContract.java). [105/105 operations with successful assertions](p09/contract-assertions.json) do not establish every role/object denial. [Route inventory](p09/README.md#route-audit): all 42 application pages; public terms and privacy notice await reviewed text.
- R12: [operator API](../apps/api/src/main/java/com/omnexa/gawamo/identity/internal/PrivacyOperations.java), [V11](../apps/api/src/main/resources/db/migration/V11__privacy_operations.sql), [staff UI](../apps/web/src/features/identity/privacy.tsx). `privacyOperations`, `privacyHold` and `retentionDryRun` passed; [counts and exclusions](p09/README.md#restricted-privacy-rehearsal). T16 partial; [PIA and real policy review](../docs/09-security.md#candidate-data-inventory-and-impact-review) pending.
- R12, ADR-025: [MFA route](../apps/api/src/main/java/com/omnexa/gawamo/AuditRoutes.java), [V12 projection](../apps/api/src/main/resources/db/migration/V12__redacted_audit_search.sql), [auditor UI](../apps/web/src/features/identity/admin.tsx). `redactedAuditSearch`, `runtimeCannotGrantStaffOrMutateAuditAndDecisions` and `bookingBrowser` passed. [Review record](p09/README.md#outstanding-review-record) separates demonstrated guards from missing evidence.
- R13: [design](../apps/web/tests/design.mjs), [identity](../apps/web/tests/identity.mjs) and [booking](../apps/web/tests/booking.mjs) including `reviewPrivacy`, `auditReview` and `coldMobile` passed. [Native 200% measurements](p09/zoom.json), [captures, keyboard and cache limits](p09/README.md#screen-and-performance-evidence). T18 still needs manual screen-reader and visual review.
- R14: [FoundationIT](../apps/api/src/test/java/com/omnexa/gawamo/FoundationIT.java) fresh and repeat, staged upgrade through V12, `notificationLeaseRecovery` and [candidateLoad](../apps/api/src/test/java/com/omnexa/gawamo/CandidateLoad.java) passed. [Inventory](p09/README.md#inventory-artifacts) and [V12 raw timings](p09/adr025-load.json.gz). Independent dependency and image results absent, T20 incomplete. T21 synthetic candidate only. No T22 until authorized P10.

## Frontend refresh evidence

2026-12-21, local diff against `c36c885a3a36119e67ddc1194dc536f128641714`. See the [commands, results, and proof paths](STATUS.md#frontend-refresh-before-p09). Requirement states are unchanged.

- R01, R04, R13: [Home and filter tests](../apps/web/tests/home.test.tsx) and [Playwright `discovery`](../apps/web/tests/booking.mjs) passed. URL filters, keyboard suggestions, touch search, dialog focus, responsive layout and axe.
- R05, R06, R08, R10, R13: [Playwright booking journey](../apps/web/tests/booking.mjs) passed. Date changes clear the slot, customer navigation remains reachable, and booking, replies, and verified reviews still work on the current API.
- R02, R03, R13: [Packaged identity journey](../apps/web/tests/identity.mjs) passed. Registration, verification, authentication, mobile navigation, role denial, and reset still work.

### Signed-in workspace evidence

2026-12-21, local diff against `c36c885a3a36119e67ddc1194dc536f128641714`; [commands and proof paths](STATUS.md#signed-in-workspaces), [mobile examples](signed-in-workspaces.png). No requirement status changes or hosted results.

- R02, R03, R12, R13: [identity journey](../apps/web/tests/identity.mjs) PASS. Verified login, personal details, privacy disclosure and deactivation review request, address, provider application, navigation, access denial and password reset.
- R04-R09, R13: [booking journey](../apps/web/tests/booking.mjs) PASS. Booking filters, single-line mobile day stamp, expandable weekday hours, reservation conflict and recovery, lowest-price sorting, quote acceptance, messaging, notices and cash states.
- R10, R11, R13: same journey, `resolve` and `finishQuote` PASS. Support queue navigation, case filters, hold and resolution, moderation reason disclosure, visibility filters, hiding and restoring reviews. No verifier or operations browser coverage claimed.
- R13 (partial T18/T19): `checkWorkspace` PASS at 360, 390, 768, 1024 and 1440px for account, provider home and support overview. `check` found no axe violations or horizontal page overflow at the captured states. Manual and cross-browser review remains outstanding.

### Local mail guidance

R02 / T02, 2026-12-21, local diff against `c36c885a3a36119e67ddc1194dc536f128641714`: [focused Chromium signup and mailbox check](STATUS.md#local-verification-guidance) PASS. [Identity journey](../apps/web/tests/identity.mjs) now checks local delivery guidance for registration and password reset; syntax checked, full journey not rerun after the wording change. No external delivery claimed.

### Synthetic catalog preview

R01/R04 (partial T01/T04), 2026-12-21 local diff against `c36c885a3a36119e67ddc1194dc536f128641714`: [IdentityIT.sampleCatalog](../apps/api/src/test/java/com/omnexa/gawamo/IdentityIT.java) and [CatalogPreview.populate](../apps/api/src/test/java/com/omnexa/gawamo/CatalogPreview.java) PASS on isolated PostgreSQL, storage and scanner. All 18 listings visible, six categories and both price modes in the latest six, upcoming slots for every fixed service. Each provider uploads [licensed test photos](../README.md#try-the-local-catalog) with consent; the test checks clean scans and distinct, decodable public JPEGs. Chromium verified all 18 [card and Quick view](../apps/web/src/features/catalog/public-ui.tsx) photo pairs on mobile and desktop; [commands and proof](STATUS.md#synthetic-catalog-preview). No change to phase or requirement states.

## P08 lifecycle and cash evidence

2026-12-21 · local working-tree diff at HEAD `ddeeadc514b204d2e34fce72a007ed91f15d1932`. See [commands and proofs](STATUS.md#p08-cash-and-disputes).

| Tests | Executed proof | Result |
|---|---|---|
| T09, T12, T16 | [BookingChecks](../apps/api/src/test/java/com/omnexa/gawamo/BookingChecks.java), `completionLifecycle`, plus the P05 regression | PASS. Direct and quoted completion, scheduled start, actor/hold guards, exact report, stale version and retry, versioned history, outbox and reservation release. |
| T13, T15, T16, cash portion of T26 | [IdentityIT](../apps/api/src/test/java/com/omnexa/gawamo/IdentityIT.java), `cashAndBookingDisputes`, `cashCommandGuards`, `cashEventsAndSafeReads` | PASS. Mismatch leaves due, explicit cash dispute atomically updates cash and hold; cross-account denial, one active case, support audit, idempotency, due/void outbox replay and unchanged disputed cash after resolution. |
| T18, T19 and quoted portions of T12–T16 | [Playwright booking journey](../apps/web/tests/booking.mjs) | PASS. Real quote completion, participant cash and support screens; desktop/mobile axe and overflow checks and captures. Review and moderation are not covered. |
| T20 migration portion | [FoundationIT](../apps/api/src/test/java/com/omnexa/gawamo/FoundationIT.java), `validatesFreshMigrationAndRepeatRun` | PASS on PostgreSQL V9; packaged smoke NOT RUN. |

## P08 review and suspension evidence

2026-12-21 · local diff at `ddeeadc514b204d2e34fce72a007ed91f15d1932`. This supersedes open checks in the earlier P08 evidence above; see the [gate and proof logs](STATUS.md#p08-phase-handoff).

| Tests | Executed proof | Result |
|---|---|---|
| T09, T12, T16 | [BookingChecks](../apps/api/src/test/java/com/omnexa/gawamo/BookingChecks.java), `completionLifecycle` and `competingCustomers` | PASS. Public visibility and new direct work denied under suspension; existing quote acceptance denied; confirmed direct work completes, and quote completion passes. |
| T13–T16, T26 | [IdentityIT](../apps/api/src/test/java/com/omnexa/gawamo/IdentityIT.java), `cashAndBookingDisputes` | PASS for implemented contract. Hold, version, actor and MFA checks; one review even with pending cash; hide/restore changes visible count/average without changing the text; reasons audited and absent from public responses. |
| T12–T16, T18, T19, T26 | [Playwright booking journey](../apps/web/tests/booking.mjs) | PASS. Direct and quoted completion, cash/disputes, customer review, visitor rating, support hide/restore, help, axe and overflow. 24 captures; key mobile and desktop states reviewed. |
| T20 migration portion | [FoundationIT](../apps/api/src/test/java/com/omnexa/gawamo/FoundationIT.java) and [packaged smoke](../infra/scripts/smoke.mjs) | PASS. Fresh/repeated migration and packaged V1–V10, readiness and extension assertions in PostgreSQL 18.7. |

## P07 cash evidence

2026-12-21 · local working-tree diff at HEAD `ddeeadc514b204d2e34fce72a007ed91f15d1932`. [Handoff](STATUS.md#p07-payment-handoff) records exact commands and private evidence. No hosted P07 run.

| Tests | Executed proof | Result |
|---|---|---|
| T13, T16, T26 foundation | [IdentityIT](../apps/api/src/test/java/com/omnexa/gawamo/IdentityIT.java), `cashEventsAndSafeReads` | PASS. Verified participant reads, pending without writes, concurrent/reordered events, due to void, pre-confirmation cancellation unrecorded, no public cash mutations. |
| T12, T13, T26 foundation | `IdentityIT.cashCommandGuards` and [service fixture](../apps/api/src/test/java/com/omnexa/gawamo/payments/internal/CashCommandFixture.java) | PASS. Real locks, status, actor, hold, price, version and atomic rollback boundaries; completion and case setup are test-only. |
| T18, T19, T26 partial | `IdentityIT.bookingBrowser` and [Playwright](../apps/web/tests/booking.mjs) | PASS. Real pending retry, due PHP amount, direct-pay wording, void, no actions, axe and overflow checks; four cash captures. |
| T20 partial | `FoundationIT.validatesFreshMigrationAndRepeatRun`, `IdentityIT.upgradeSessionCsrfTokensThrottleAndRevocation`, [packaged smoke](../infra/scripts/smoke.mjs) | PASS. Fresh V7, staged V6-to-V7, repeat validation and packaged readiness. |

## P06 communication evidence

2026-12-21 · local working-tree diff against approved P05 `ca3fbf300a45ed9af99525d03c9655fcdecbb0a3`. [Handoff](STATUS.md#p06-communication-handoff) records exact commands, exits, private artifacts and regression checks. P06 hosted evidence is NOT RUN.

| Requirements and tests | Actual test or proof | Result |
|---|---|---|
| R08 · T10, T16 | [IdentityIT](../apps/api/src/test/java/com/omnexa/gawamo/IdentityIT.java), `participantCommunication`; [scenarios](../apps/api/src/test/java/com/omnexa/gawamo/BookingChecks.java) | PASS. Participant and outsider boundaries, both conversation scopes, same-ID retry, body mismatch, history paging and polling, unread pointer, pair blocking, read-only state, report access and audit. |
| R08, R14 · T11 | [IdentityIT](../apps/api/src/test/java/com/omnexa/gawamo/IdentityIT.java), `notificationLeaseRecovery` | PASS. Failed capture, retry, expired processing lease, concurrent claim, already-written capture, no duplicate inbox/receipts, event-time order, redacted metadata and dead lettering. R14 restore and deploy gates are outstanding. |
| R08 · T10, T16 | `IdentityIT.bookingBrowser` and [browser journey](../apps/web/tests/booking.mjs) | PASS. Lost-response retry after real commit, one persisted message, closed history, redacted previews, correct provider/customer links and mobile/desktop accessibility and overflow checks. |
| R14 · T20 partial | [FoundationIT](../apps/api/src/test/java/com/omnexa/gawamo/FoundationIT.java), `validatesFreshMigrationAndRepeatRun`; `IdentityIT.upgradeSessionCsrfTokensThrottleAndRevocation`; [smoke](../infra/scripts/smoke.mjs) | PASS locally for fresh V6, V5-to-V6 upgrade and packaged readiness. Not deployment or restore approval. |

## P05 booking evidence

2026-12-21 · [PR #2](https://github.com/Omenxa-PH/GawaMo/pull/2) at `ca3fbf300a45ed9af99525d03c9655fcdecbb0a3` matches the local implementation described in the [P05 handoff](STATUS.md#p05-booking-handoff). [Foundation](https://github.com/Omenxa-PH/GawaMo/actions/runs/50771779827) passed 12 unit and 18 integration tests, skipping only the opt-in browser test. See [hosted verification](STATUS.md#p05-hosted-verification) for commands and snapshot provenance. The [owner approved P05](STATUS.md#p05-owner-approval) at this revision on 2026-12-21.

Locally, `pnpm api:verify -Dbooking.browser.port=8080` passed with 12 unit and 19 integration tests, zero failures or skips. [IdentityIT](../apps/api/src/test/java/com/omnexa/gawamo/IdentityIT.java) invokes [BookingChecks](../apps/api/src/test/java/com/omnexa/gawamo/BookingChecks.java) with [HTTP contract assertions](../apps/api/src/test/java/com/omnexa/gawamo/IdentityContract.java). Proof: `apps/api/target/failsafe-reports/`, `provider-verify.log` and `booking/` under the handoff's local evidence directory.

| Case | Executed test | Result |
|---|---|---|
| T04, T05, T06, T16, T25 · R04, R05, R07 | `directCalendarRace` | PASS. Fixed price, title and duration survive offer changes. Stale edits, ownership, redaction, retry, key mismatch, closed and replacement dates, slot grid, two pending customers, one winner, SQLSTATE `23P01`, adjacency, protected reservations, decline, cancellation, history and outbox. |
| T06, T07, T16 · R06, R07 | `competingQuotes`, `competingCustomers` | PASS. Own job denied, only eligible leads and own bids, withdrawal/resubmission, bounds, stale request, request close, one accepted quote and booking, alternative rejection. Suspension prevents acceptance. Two customers competing for one provider slot leave the loser OPEN with the original SUBMITTED history and event only. |
| T08, T09 (current), T25 · R04–R07 | `deadlinesWithoutWorker`, `bookingClockBoundaries` with [ScenarioClock](../apps/api/src/test/java/com/omnexa/gawamo/ScenarioClock.java) | PASS. 24/24/72 hour deadlines, caps, expiry writes on rejected commands, 2-hour lead, 30-day horizon, inside-lead confirmation, late cancellation, hold, release and past slots. |
| T05, T07, T09, T16, partial T18/T19 · R05–R07, R13 | `bookingBrowser` and [Playwright](../apps/web/tests/booking.mjs) | PASS locally only. Three browser sessions, pending and confirmed privacy, provider home and queue, schedule conflict and retry, cancellation, comparison and confirmation. Six axe and horizontal overflow checks passed. |
| T20 partial · R14 | `FoundationIT.validatesFreshMigrationAndRepeatRun`, `IdentityIT.upgradeSessionCsrfTokensThrottleAndRevocation`, [smoke](../infra/scripts/smoke.mjs) | PASS locally and in CI for [V5](../apps/api/src/main/resources/db/migration/V5__booking.sql), fresh, staged upgrade, repeat and packaged services. Hosted workspace and image scans passed. |

## P04 catalog evidence

Local verification on 2026-12-21 at `a808be079a153d778e63cffba2cf908ba3c7bf0e`. See the [handoff and exact commands](STATUS.md#p04-catalog-handoff). The [hosted verification record](STATUS.md#p04-hosted-verification) maps the preserved revisions to the public snapshots. The [2026-12-21 workflow](https://github.com/Omenxa-PH/GawaMo/actions/runs/50758417255) passed on `0b940ae` (same tree as local `f6e148e`).

| Case | Executed evidence | Result |
|---|---|---|
| T01 · R01, R04 | [IdentityIT](../apps/api/src/test/java/com/omnexa/gawamo/IdentityIT.java) · `catalogPublicationSearchAndRevocation` via `pnpm api:verify` | PASS. Empty catalog, active area/category, provider/text/mode filters, stable page traversal with equal timestamps, cursor validation, direct-ID and image visibility after changes. |
| T04 · R04 | Same integration scenario | PASS for P04. Rejects invalid fixed centavos, invalid durations, quote fixed amounts and pending providers. Covers draft deletion, publish, unpublish and immediate suspension. Booking snapshot and scheduling belong to P05. |
| T16 · R01, R04 | Same integration scenario with [wire contract checks](../apps/api/src/test/java/com/omnexa/gawamo/IdentityContract.java) | PASS. Checks role, MFA, ownership, stale versions, unexpected fields, inactive categories/areas and disabled accounts. An unconsented or hidden image returns 404. The consented copy is resized and omits the synthetic metadata marker. Original bytes remain available to their owner. |
| T18/T19 partial · R13 | Packaged catalog browser check and [baseline preview](../apps/web/tests/design.mjs) | PASS for exercised views and interactions. Five widths across seven catalog screens, empty state and filter/history checks. [Public captures](p04/public-mobile-tablet.jpg), [provider and Operations captures](p04/management-mobile-tablet.jpg). |
| T20 partial · R14 | [FoundationIT](../apps/api/src/test/java/com/omnexa/gawamo/FoundationIT.java) · `validatesFreshMigrationAndRepeatRun`, [IdentityIT](../apps/api/src/test/java/com/omnexa/gawamo/IdentityIT.java) · `upgradeSessionCsrfTokensThrottleAndRevocation`, [smoke](../infra/scripts/smoke.mjs), [query evidence](p04/query-results.txt) | PASS for local and hosted migration, packaged smoke, strict digest checks and scans. Local index checks passed. Two clean exports of each image matched. [Build correction and failed attempts](STATUS.md#p04-hosted-verification). Staging and restore verification remain open. |

## P03 identity evidence

Local verification on 2026-12-21 at `482cbf7ef19ea3601bd63ceea6b04a4a54f0f685`. See the [command log and limitations](STATUS.md#p03-identity-handoff) and [local walkthrough](../docs/P03-identity.md). No remote CI run. The local gate covers synthetic data only.

| Case | Executed evidence | Result |
|---|---|---|
| T02, T16 · R02 | [IdentityIT](../apps/api/src/test/java/com/omnexa/gawamo/IdentityIT.java) · `upgradeSessionCsrfTokensThrottleAndRevocation`, `accountOwnershipVersionAndIdempotency` | PASS. Sole approved area and no seeded providers, V1 upgrade and repeat migration, origin and CSRF failures, limited unverified account, rotated cookies, hashed expiring tokens, resend, reset, logout, disable and re-enable, generic email response, throttling, strict write fields, address isolation and stale versions. |
| T02 · R02 | [IdentityIT](../apps/api/src/test/java/com/omnexa/gawamo/IdentityIT.java) · `mailRetriesPrivatelyThenClearsDeliveryCopy` | PASS. Production refuses fake delivery. A broken mailbox retains an encrypted delivery copy for retry. Success clears it and leaves a usable one-time link. No plaintext token in generic events. |
| T03, T16 · R03 | [IdentityIT](../apps/api/src/test/java/com/omnexa/gawamo/IdentityIT.java) · `cleanPrivateEvidenceDecisionsAndSuspension`, `runtimeCannotGrantStaffOrMutateAuditAndDecisions` | PASS. Draft edit and uniqueness, expiry, wrong provider, pending state, submission replay, MFA challenge and code replay, scoped queues, reject and reapply, approve, suspend, reinstate, missing factor after elevation, immutable decisions and restricted DB role. |
| T17 · R03, R12 | [IdentityIT](../apps/api/src/test/java/com/omnexa/gawamo/IdentityIT.java) · `cleanPrivateEvidenceDecisionsAndSuspension`, `missingScannerNeverPromotesContent`, `accountOwnershipVersionAndIdempotency` | PASS for P03. Invalid content, active PDF, wrong purpose or MIME, oversize, EICAR, outage, private read denial, reference protection, two audited evidence reads, scoped privacy receipts and duplicate suppression. Staff processing, retention, hold and erasure exercises await P09. |
| T02, T03, T16, T17 | [IdentityContract](../apps/api/src/test/java/com/omnexa/gawamo/IdentityContract.java) via `pnpm api:verify`, [FoundationIT](../apps/api/src/test/java/com/omnexa/gawamo/FoundationIT.java) · `validatesFreshMigrationAndRepeatRun` | PASS for exercised HTTP operations. Compare accepted JSON inputs, result and problem shapes, media types, required fields, enums and extra fields against OpenAPI. Fresh migration, repeat and V1 upgrade all passed. |
| T02, T03, T16, partial T18/T19 · R02, R03, R12, R13 | [Identity browser journey](../apps/web/tests/identity.mjs), [staff steps](../docs/P03-identity.md#supervised-staff-check) and [design regression](../apps/web/tests/design.mjs) | PASS for the local journeys. Generic login error, email links, account, privacy, address, [application](p03/application.png), submission, [denied queue](p03/forbidden.png), reset, private shell checks, [verifier](p03/verification-review.png) and [operations](p03/suspended-review.png). Six customer and two staff axe checks, no violations. |

The API and browser flows use synthetic evidence and private local services. Review does not enable trade. P04/P05 must prove eligibility again when publishing and acceptance first exist. [P03 launch blockers](../docs/P03-identity.md#launch-blockers) remain open.

## P02 design evidence

2026-12-20 · `866edf229bc94616a0927717d4738f77038c75f9` · R13 IN_PROGRESS. See the [local results](STATUS.md#p02-design-handoff) and [gallery](p02/index.html). No hosted run. The isolated sample data is outside Next's app and public assets.

| Scenario | Executed checks |
|---|---|
| T18 partial | `pnpm --filter @gawamo/web test:design` · [capture, checkLayout and interactions](../apps/web/tests/design.mjs) PASS. Chromium 161.0.8219.4, reduced motion, axe-core 4.14.1. 75 full-page captures inspected, no axe violations, no horizontal overflow at five widths and 720px reflow. Actual Chrome 200% zoom checked separately. Keyboard skip, FAQ, drawer containment and Escape return, date focus, radio arrows and menu navigation passed. Measured white on evergreen 8.22 to 1, muted on canvas 5.85 to 1 and focus on soft green 4.42 to 1. Manual screen-reader smoke and device coverage remain open. |
| T19 partial | Same runner PASS for production isolation, restoring a search via Back, slot conflict preserving notes and clearing selection, queue filtering and retry. [Customer states](../apps/web/tests/preview/customer.tsx) show loading, empty, offline, session and error examples. No service worker added. Real latency, offline recovery, duplicate prevention, private caching and persisted workflows remain for integration. |
| T18/T19 components | `pnpm test` · [ui.test.tsx](../apps/web/tests/ui.test.tsx) PASS 4. “field descriptions include both hint and error”, “pending controls prevent clicks and feedback has a live region”, “formats integer centavos and Manila time independently of the host”, “empty slots give a recovery instruction without a false choice”. |
| Public regression | `pnpm test` · [home.test.tsx](../apps/web/tests/home.test.tsx) PASS 2. “the web baseline identifies GawaMo without booking actions” now restricts anchors to two local fragments. “the generated public client has no internal health operations” remains unchanged. `pnpm smoke` · [packaged web check](../infra/scripts/smoke.mjs) PASS. |

## P00 planning review · 2026-12-20

All 16 requirements were reviewed against the [pilot scope and gate decisions](P00-REVIEW.md). **T01–T26 are scenarios only.** Application tests executed: zero. See [P00 evidence](STATUS.md#p00-handoff).

| Requirements | Planning evidence | First unresolved decision |
|---|---|---|
| R01–R04 | [Pilot and roles](P00-REVIEW.md#what-the-pilot-would-validate) | Confirm eligible tasks, credentials, evidence controls and suspension behavior. Review TOTP enrollment and recovery before P03. |
| R05–R07 | [Architecture](P00-REVIEW.md#architecture-assessment) | Confirm slot grid, duration increments, late cancellation and quote cap. Prove locking and exclusion on PostgreSQL in P05. |
| R08–R11 | [Phase boundaries](P00-REVIEW.md#roadmap-and-source-conflicts) | Define pre-booking safety, mismatch handling and dispute holds. P08 must prove the complete cash and completion flow. |
| Privacy (R12) | [Policy decisions](P00-REVIEW.md#decisions-that-can-wait-until-the-affected-work) | Define deactivation and operator handling. Prohibit real data until privacy and retention approval. |
| R13–R14 | [Operating gates](P00-REVIEW.md#operating-and-launch-gates) · [stack evidence](../docs/13-references.md) | P01 foundation checks, P02 visual review, P09 regression and P10 staging evidence remain outstanding. |
| R15–R16 | [Deferred scope](P00-REVIEW.md#roadmap-and-source-conflicts) | Separate P11 provider/business approval and P12 native scope approval. Neither gates the cash pilot. |

### Approved mapping reconciliation

The owner approved the union of both mapping lists. The [acceptance catalogue](../docs/11-testing.md#acceptance-catalogue) and this table now agree on 52 requirement/test pairs. P06 owns R14's T11 reliability evidence. P09's T21 results are candidate evidence, with T21 repeated on authorized staging and T22 proven in P10. The reconciliation changes planning coverage only.

## R14 release verification · 2026-12-20

The [release recheck](../docs/13-references.md#latest-stable-release-recheck--2026-12-20) and [checkout evidence](STATUS.md#latest-stable-stack-review--2026-12-20) support P00 planning. At P00, R14 was NOT_IMPLEMENTED and T20 was NOT RUN.

## P01 foundation evidence

2026-12-20 · `e17a43d20df6884470a42b64009ed22d2658bb5a` · R14 IN_PROGRESS. The [handoff](STATUS.md#p01-foundation-handoff) records exit codes and the image fix at `16b5a09`. The tests below passed again on the hardened image. All execution was local. CI artifacts are pending a hosted run.

| Command and file | Cases and result |
|---|---|
| `pnpm api:verify` · [StartupChecksTest](../apps/api/src/test/java/com/omnexa/gawamo/StartupChecksTest.java) | PASS 11. `acceptsLocalAndSecureDeploymentOrigins`, `failsClosedBeforeConnecting` (8 inputs), `rejectsReusedPasswordsWithoutPrintingThem`, `usesUtcClock`. |
| `pnpm api:verify` · [ModuleBoundariesTest](../apps/api/src/test/java/com/omnexa/gawamo/ModuleBoundariesTest.java) | PASS 1. `productionModulesUseOnlyAllowedPublicApis` imports production bytecode, checks cycles, module direction and API packages. The baseline has shared technical code and the composition root. Business modules enter the test as they are implemented. |
| `pnpm api:verify` · [FoundationIT](../apps/api/src/test/java/com/omnexa/gawamo/FoundationIT.java) | PASS 6. `validatesFreshMigrationAndRepeatRun`, `migrationRoleCanBuildTheRequiredGistIndex`, `runtimeCannotInstallExtensionsOrModifyHistory`, `probesArePrivateAndReportOnlyStatus`, `missingResourceHasCorrelatedSafeProblem`, `databaseOutageAffectsReadinessOnly`. |
| `pnpm test` · [home.test.tsx](../apps/web/tests/home.test.tsx) | PASS 2. “the web baseline identifies GawaMo without booking actions” and “the generated public client has no internal health operations”. The TypeScript check also verifies the generated import. |
| `pnpm contract:check` · [extension.test.mjs](../contracts/extension.test.mjs) | PASS 1. “the contract can add an operation without publishing a test route”. Redocly lint and client drift checks passed. |
| `pnpm smoke` · [smoke.mjs](../infra/scripts/smoke.mjs) | PASS on fresh and initialized Compose databases. Checks the web listener, isolated management probes, typed 404, matching request ID, Flyway history and extension ownership. |
| `pnpm scan`, `pnpm scan:image` · [workflow](../.github/workflows/foundation.yml) | Workspace and image PASS. The original 145 high and 2 critical findings prompted the [image rebuild](../infra/scripts/build-db.sh). Trivy detected zero high or critical findings on the new digest. A mismatched digest failed verification as expected. T20 remains partial pending an upgrade from a prior release. T11, T21 and T22 remain scheduled for their respective phases. |
