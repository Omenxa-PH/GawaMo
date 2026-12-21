# Quality engineering and acceptance strategy

## Tools and test layers
Use pinned compatible versions confirmed in P00/P01. Backend: Spring Boot-managed JUnit Jupiter 6.1.3, AssertJ, Mockito only for unit seams, Spring Boot test + MockMvc, Testcontainers real PostgreSQL/PostGIS (no H2 for migration/locks), ArchUnit or Spring Modulith verification. Frontend: TypeScript checks, ESLint, Vitest + Testing Library (confirm support), Playwright browser E2E and axe accessibility checks. Contract: OpenAPI lint, generated type diff, request/response validation in integration suite. Infra: Docker Compose smoke, image/dependency/secret scanners, SBOM, k6 or equivalent staging load. Do not install incompatible tools just to meet names; approve alternatives in ADR.
- Unit: domain transition matrix and Clock-based expiry, money/validation, scheduling/date conversion, event handlers. Fast deterministic; no live network.
- Integration: Flyway fresh and upgrade, real constraints/exclusion lock races, sessions/CSRF, authorization, object storage scan adapter, outbox failures and retries. Testcontainers isolated; seeded synthetic users.
- UI components: keyboard/focus, states, error mapping, accessible forms, visual stories isolated from production.
- E2E: customer + provider + admin in separate browser contexts; realistic fixtures from API/dev seed; assertions on backend persisted state, not only toast.
- Performance/ops: seeded representative volume, p95/error rates, slow network/retries, staging deploy and restore.
- Coverage proposed ≥80% lines and ≥70% branches in business-domain packages; every state transition and authorization case required regardless of percentage. Test coverage not a release substitute; do not manipulate exclusions. P01 record actual commands; every subsequent phase run targeted + global available checks.

## Acceptance catalogue
| Test ID | Requirements | Scenario / expected |
|---|---|---|
| T01 | R01,R04 | Search approved published offering by active category/area; hidden provider/unpublished not returned, pagination stable, no private fields. |
| T02 | R02,R12 | Register→verify→login→logout→reset; single-use expired token rejected, sessions revoked, generic wrong-email response and rate limit. |
| T03 | R03,R12 | Applicant draft→submit clean synthetic evidence→admin MFA review→approve/reject with reason; other customer/doc URL denied; pending cannot publish. |
| T04 | R04 | Fixed amount + duration validated, quote price null, published only with approval; suspend hides immediately; edit not changing booking snapshot. |
| T05 | R05,R07 | Fixed offering→available slot→PENDING→CONFIRMED; price/time derived; stale offering fails 409, retry key same resource. |
| T06 | R05,R06,R07 | Concurrent two customers same provider interval: one confirmed, one 409, DB exclusion verified; adjacent intervals allowed. |
| T07 | R06 | Two providers quote one customer job; simultaneous accept exactly one request BOOKED, single booking, others REJECTED. |
| T08 | R05,R06,R07 | Pending/quote/request expiry defaults 24h/24h/72h, capped by the applicable start or window end. Expired commands blocked with worker paused; wrong provider, own job and invalid transitions denied. |
| T09 | R07 | Customer cancels pending or confirmed before start, either participant cancels confirmed before work begins even after the scheduled start, no penalty, no hold allowed, reservation released; history/outbox once. In-progress cancellation rejected and dispute available. |
| T10 | R08 | Request/booking chat only permitted participants; pagination polling, duplicate client message ID, unread mark, closed readonly. |
| T11 | R08,R14 | Outbox transient failure/retry and dead letter, duplicated event yields no duplicate notification, worker recovery and redacted log. |
| T12 | R07,R09,R10 | CONFIRMED→IN_PROGRESS→COMPLETION_REQUESTED→COMPLETED; provider exact cash report, customer acknowledge after completion; no platform balance. |
| T13 | R09,R11 | Mismatch cash amount fails with dispute option, duplicate report/confirm safe, cash dispute blocks confirmation, cancel event never creates new due. |
| T14 | R10 | Completed owner review once, invalid stars/duplicates denied; hide/restore and true average/count updated; hold prevents review. |
| T15 | R11 | Participant opens one active dispute, support MFA starts/resolves, hold clears, evidence access audit; no arbitrary paid/complete operation. |
| T16 | R01–R12 | Public browse returns only eligible public data. Object authorization matrix covers anonymous, other customer, other provider and wrong admin role; tampered IDs, mass assignment, revoked/disabled session, CSRF and origin. |
| T17 | R03,R12 | Verification file oversize/wrong type, quarantined and malicious signature rejected, other actor denied; privacy request logged, retention dry-run only. |
| T18 | R13 | 360/390/768/1024/1440 screenshots, no clipping, 200% zoom, keyboard-only flow, axe no serious/critical findings, manual screen-reader smoke. |
| T19 | R13 | slow/offline/error/loading/empty states, conflict preserves draft, duplicate submit safe, back/deep link restores context, no private SW cache. |
| T20 | R14 | Fresh install, upgrade DB, lint/typegen drift check, prod-like build, container smoke, module boundaries, no secret/high/critical unaccepted finding. |
| T21 | R14 | Representative 100 VU (agreed dataset), p95/error targets and no DB contention anomalies. P09 synthetic staging-like run is candidate evidence. Repeat on authorized staging in P10 and record raw reports and limits. |
| T22 | R14 | Staging rollout/rollback, encrypted offsite backup+restore dry run, health and synthetic booking smoke, alert test, RPO/RTO evidence. |
| T23 | R15 | PSP sandbox invalid signature/replay, duplicate and reordered webhooks, wrong amount/account, refund limits, reconciliation; off flag denies checkout. |
| T24 | R16 | Native auth/deep link/secure storage/permissions, same contract, app offline/retry, physical devices and accessibility. |
| T25 | R04,R05 | Timezone Manila 09:00 = 01:00Z; daylight assumptions explicit; weekly overrides/closed day, 2h lead and 30-day submission horizon, acceptance inside the lead before start, grid, schedule edit conflict and no past slot. |
| T26 | R09,R10 | Cash due eventual creation after retry; cannot GET mutate payment; cancelled due void, completed review with cash pending valid; active hold guard. |

## P03 verification scope

T02/T03/T16/T17 use synthetic identities and in-memory images, an isolated V1 upgrade plus a fresh database, real ClamAV and RustFS containers, and encrypted factors with real TOTP verification. [IdentityIT](../apps/api/src/test/java/com/omnexa/gawamo/IdentityIT.java) compares exercised JSON request and response shapes with the checked-in OpenAPI. Negative tests include missing MFA after elevation, reused factors, expired evidence, unauthorized files, a harmless EICAR test marker, scanner outage, duplicate commands and disabled sessions. A private temporary mailbox exercises failed delivery, retry, removal of the encrypted copy and the production fake-mail prohibition. The browser journey checks rendered forms, role navigation, no-store shell responses and link fragment removal. P09 still needs staff privacy processing, retention dry runs and operational recovery tests. Real provider eligibility is untested and disabled.

## P05 verification scope

[BookingChecks](../apps/api/src/test/java/com/omnexa/gawamo/BookingChecks.java) runs inside IdentityIT with real HTTP, separate synthetic sessions, PostgreSQL and a controllable application clock. The scheduled expiry worker is paused in this suite. Direct confirmation, two competing offers on one job and two customers accepting different quotes for one slot use synchronized requests. Verify one success and one conflict, adjacent intervals, the actual exclusion SQLSTATE, no losing side effects and authorized retries. Test fresh and upgraded V5 databases.

Run the [booking browser command](../README.md#try-local-booking) separately from the default ephemeral-port API run. The opt-in scenario uses the production Next build, real Spring handlers and new synthetic users. It checks login return, direct request, provider queue and confirmation, redaction, a blocked calendar change, cancellation, editing the released slot, competing quotes, acceptance and rejection. The browser runs in UTC while the UI uses Manila time. The scope stops before starting work; no payment, communication, dispute or completion assertions are implied.

## Regression command manifest

Use the [root command manifest](../README.md#command-manifest) to reproduce the baseline and [P03 browser checks](P03-identity.md). The [traceability register](../tracking/TRACEABILITY.md#p01-foundation-evidence) links the executed tests. Record commands, dates, revision, exit codes, counts and artifacts. Mark unexecuted checks NOT RUN with the reason.

CI fails on missing mandatory jobs, contract drift or disabled tests. Quarantine flaky test only owner approval with issue + expiry; core security/money/concurrency tests cannot be waived to launch.

## UAT checklist
Real staff with synthetic pilot accounts walk: visitor→register→provider approval→direct booking→start→complete→cash acknowledgment→review; second user quote comparison→confirmation→cancel/dispute; expired slot; rejected provider; network error; admin moderation. Check email wording, accessibility and public privacy. Support staff know complaint workflow; owner signs launch gate. Capture sanitized screenshots and test IDs, never production PII.
