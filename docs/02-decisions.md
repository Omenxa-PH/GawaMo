# Architecture decisions and approval register

The owner approved the P00 baseline on 2026-12-20. The [approval record](../tracking/STATUS.md#owner-approval-entry-human-or-authorized-explicit-instruction) gives the reviewed commit and the conditions for later phases.

| ADR | Status | Decision | Why / alternative |
|---|---|---|---|
| ADR-001 | APPROVED | Modular Spring Boot monolith, PostgreSQL single DB, Next.js web | Lower ops cost; microservices only with measured isolation/scaling need |
| ADR-002 | APPROVED | Mobile-first responsive web first, optional PWA; native Expo phase P12 | Validate marketplace before maintaining multiple clients |
| ADR-003 | APPROVED | Java 21, Spring Boot 4.2.1, Maven wrapper; Node LTS, pnpm pinned, Next.js + TypeScript strict | [Approved pins](../tracking/STATUS.md#approved-pins) and [compatibility evidence](13-references.md) |
| ADR-004 | APPROVED | PostgreSQL + PostGIS provisioned, area matching first; exact addresses private | Use the [hardened amd64 image](#p01-implementation-record) for Compose and Testcontainers |
| ADR-005 | APPROVED | Self-hosted accounts with same-origin HTTP-only opaque sessions, CSRF and manual admin provisioning. Admins use a password and authenticator-app TOTP. | The owner accepts the phishing risk of TOTP. Enrollment and recovery follow [ADR-017](#p03-identity-decisions). |
| ADR-006 | APPROVED | One provider account = one worker calendar; fixed price confirmed by provider, quote acceptance confirms automatically | Avoid race and unknown capacity; DB no-overlap invariant |
| ADR-007 | APPROVED | Direct cash paid to provider, no GawaMo custody, no fees collected in pilot | Validate pilot economics before monetization or PSP integration |
| ADR-008 | APPROVED | Files private by default, S3-compatible storage with scan/quarantine, no public ID photos | P03 uses isolated RustFS and ClamAV locally. Production services remain open. |
| ADR-009 | APPROVED | In-app messaging via cursor polling initially; email outbox; WebSocket/push deferred | Transactional publication interface with messaging-owned persistence. Use the phase sequence in the [architecture](05-architecture.md#patterns). |
| ADR-010 | APPROVED | VPS Docker Compose + reverse proxy, separate staging, offsite encrypted backups | Host, vendors, budget and single-host failure tolerance require P10 review. |
| ADR-011 | APPROVED | API-first REST OpenAPI under contracts/openapi.yaml, generated TS types; Flyway forward-only migration | Prevent contract drift; no runtime database schema auto-update |
| ADR-012 | APPROVED | Configurable initial booking/quote submission defaults of 2h lead and 30-day horizon. Expiry defaults of 24h pending, 24h quote and 72h open request, capped at the relevant start/window end. | Recheck eligibility, availability and expiry at acceptance. Acceptance must precede the start. |
| ADR-013 | APPROVED | No penalty automation. Cancellation before in-progress is the initial policy direction; in-progress issues open a dispute. | The late-start case and commercial cancellation terms remain open. |
| ADR-014 | APPROVED | Design direction: evergreen, warm white, neutral surface, local editorial photography, clear Filipino context | Avoid templated AI aesthetics; English MVP with translation-ready strings |
| ADR-015 | DEFERRED | Native OIDC/PKCE and online PSP | P12/P11 require separate provider capabilities, security decisions and approvals |
| ADR-016 | APPROVED | Use Spring Boot 4.2.1 managed JUnit Jupiter 6.1.3 for the backend suite | Aligns the test stack with the Boot BOM and retains the [test layers and thresholds](11-testing.md#tools-and-test-layers). |
| ADR-017 | APPROVED | [Local identity, verification and privacy scope](#p03-identity-decisions) | Exercise R02, R03 and R12 without real documents, trade credentials or external delivery. |
| ADR-018 | APPROVED | [Local synthetic catalog, price cap, draft deletion and photo consent](#p04-catalog-decisions) | Exercise R01 and the catalog portion of R04 with the same synthetic-only approval scope. |
| ADR-019 | APPROVED | [Scheduling, quotes and cancellation](#p05-booking-decisions) | One provider calendar and an explicit customer choice for quote acceptance. |
| ADR-020 | APPROVED | [Scoped messaging safety and notifications](#p06-communication-decisions) | Participant-only chat and minimal transactional notices, local mail only. |
| ADR-021 | APPROVED | [Cash mismatch and booking holds](#p08-cash-dispute-decision) | A mismatch does not create report evidence or change cash status. |

## P08 cash dispute decision

**ADR-021 · R09, R11 · 2026-12-21.** The owner approved the rule, not phase acceptance. An incorrect amount returns `CASH_AMOUNT_MISMATCH` without a cash write. Before an accepted report, either participant may open a booking dispute and hold while cash remains `CASH_DUE`. An explicit cash dispute after a valid report atomically opens the case, holds the booking and sets `CASH_DISPUTED`. Support resolution clears the hold and records the outcome without changing booking or cash status. No refund or payment correction is authorized.

## P08 review moderation privacy

**ADR-022 · R10, R11 · 2026-12-21.** The owner approved the support-only scope. Only MFA-verified `ADMIN_SUPPORT` receives review visibility, moderation reason and version through the scoped moderation endpoints. Review owners and other participants receive no moderation metadata. Public reviews and ratings use visible reviews only. This aligns the API guide with the screen rules and existing contract; it does not change access or authorize publication.

## P06 communication decisions

**ADR-020 · R08, R14 · 2026-12-21.** The owner approved the P06 safety and notification policies before implementation. This is not phase acceptance.

- Participants report a selected incoming message and a reason. Only the assigned, MFA-elevated support agent can read that single message; assignment and evidence access are audited. Operations can assign a report but do not get its message content. No general transcript access.
- Either party can block the other, and only the party who set a block can remove it. Any block stops new messages in both directions across their shared conversations without hiding history or affecting booking commands. Historical quote and booking conversations remain readable within participant scope.
- In-app notices go to the relevant parties only: booking requested to provider; confirmed, cancelled and expired to both; declined to customer; quote submitted or withdrawn to customer, accepted or rejected to provider, expired to both; request closed or expired to its owner; application submitted or decided to applicant; message sent to the unblocked non-sender. Job request opened does not broadcast to providers. Use event-time ordering in the inbox.
- The local private mail catcher accepts only booking confirmed/cancelled and provider-decision notices from this new consumer. Use fixed subject/body text and authenticated internal links; no address, note, quote scope or message text. Existing identity token mail is unchanged in scope. No marketing, real mail transport or WebSocket. A message accepted by the API is sent to the conversation, not proof it was read or that mail was delivered.

## P05 booking decisions

**ADR-019 · R04–R07 · 2026-12-21.** The owner approved the P05 policy and contract extension before implementation. This resolves the late-start case in ADR-013 and the quote ceiling in ADR-018. Phase acceptance remains separate.

- Use 30-minute starts in Asia/Manila and same-day durations in 15-minute increments. Quotes are 1–10,000,000 centavos (₱100,000 maximum).
- Either participant can cancel an unheld confirmed booking with a reason until work actually starts, including after its scheduled start. No automatic penalty or no-show ruling.
- Lists omit booking addresses and notes. Providers see these only after confirmation while authorized. Return server-computed actions for bookings, job requests and quotes.
- Record append-only transitions. Add ID-only JobRequestExpired, QuoteExpired and QuoteRejected events to the [domain contract](07-domain.md#event-contract-internal-durable-outbox).

## P01 implementation record

The implementation uses the module-schema option in [the data model](06-data.md), ArchUnit 1.5.1 for dependency checks and the approved direct Next lint plugin trial. Redocly 2.97.0 lints the public contract. openapi-typescript 7.13.0 emits declarations in a separate tooling workspace with its required TypeScript 5 peer. See [P01 sources](13-references.md#p01-tooling-verification) and [gate evidence](../tracking/STATUS.md#p01-foundation-handoff).

**ADR-004 implementation update · 2026-12-20 · R14.** The owner authorized replacing the P00 Debian image after its failed scan. The [local build](../infra/compose/Dockerfile) retains PostgreSQL 18.7 and PostGIS 3.7.0, updates five Alpine packages and rebuilds gosu 1.20 with Go 1.27.5. The [Compose digest](../compose.yaml) also drives the integration suite. A separate volume preserves the Debian cluster. [Verification](../tracking/STATUS.md#p01-foundation-handoff) covers local emulation. Native amd64 CI remains unexecuted.

**ADR-004 build correction · 2026-12-21 · R14.** The owner authorized a reproducibility fix and follow-up to [PR #1](https://github.com/Omenxa-PH/GawaMo/pull/1) while retaining strict digest verification. The BusyBox upgrade adds a locked system account with a date inside the file. The [PostGIS](../infra/compose/Dockerfile) and [ClamAV](../infra/compose/Scanner.Dockerfile) builds set only that date from the build epoch and check the lock, ownership and permissions. All three builds use temporary mounts for emulator caches. [PostGIS](../compose.yaml) and [private service](../infra/compose/identity.yaml) digests reflect the reproducible outputs. Package versions, runtime privileges and the no-pull policy remain unchanged. See the [sources](13-references.md#p04-image-reproducibility) and [verification record](../tracking/STATUS.md#p04-hosted-verification).

## P03 identity decisions

**ADR-017 · R02, R03, R12 · owner decision recorded 2026-12-21.** The owner explicitly approved these choices and implementation in the P03 conversation. They resolve the pre-implementation questions in [P00 review](../tracking/P00-REVIEW.md) and refine ADR-004/005/008/009. Phase acceptance remains separate.

- Seed only Cabuyao, Laguna citywide, UUID `9df84037-c0da-47f2-b369-f1280eaa142e`. Test synthetic adult solo applicants only. Require one clean, unexpired synthetic identity document and MFA-protected review. Keep publishing and real trade qualification closed.
- The owner supervises staff enrollment. Recovery requires independent verification and an audit record. Encrypt TOTP seeds, bind short-lived one-use challenges to the login session, prevent replay and rotate on elevation. Fail closed when MFA or scanning is unavailable.
- Publish `VERIFY_EMAIL` and `RESET_PASSWORD` with IDs only. Store hashes for verification. Protect the separate delivery copy with authenticated encryption and remove it on delivery or expiry. Local fake mail only.
- Capture `DEACTIVATION` separately from deletion. Staff review precedes disablement. Revoke sessions on disable and preserve open jobs, holds and required records. Staff workflow belongs to P09.

[Local guide and risks](P03-identity.md) · [Data](06-data.md) · [Domain](07-domain.md) · [API](08-api.md) · [Evidence](../tracking/STATUS.md#p03-identity-handoff)

## P04 catalog decisions

**ADR-018 · R01, R04 · owner decision recorded 2026-12-21.** The owner selected “Approve the proposed P04 contract.” This decision authorizes implementation. Phase acceptance remains separate.

- The sole seeded area remains Cabuyao citywide. The category catalog starts empty. MFA-elevated Operations staff can activate synthetic test categories in local and test environments with a loopback web origin. A category with a credential rule cannot have public offerings until credential eligibility is implemented. Real publication requires owner approval of categories and their credential rules.
- A fixed offering has a maximum price of 10,000,000 PHP centavos. A quote-mode offering has no fixed price. The eventual quote amount ceiling belongs to P05.
- Providers may delete their own never-published drafts using an expected version. An offering that has been published can be unpublished and retained. Category deactivation preserves references.
- An owner explicitly consents to publication of each image. The server may serve the scanned, resized, metadata-stripped copy through an eligible public profile or offering. Private originals and verification evidence remain private. Owners may withdraw consent.

## P09 candidate decisions

Owner selections on 2026-12-21 authorize implementation and testing only, not phase acceptance, legal approval, deployment or use of real records.

- **ADR-023 (R12):** approved synthetic operator contract. Separately provisioned `ADMIN_PRIVACY` with MFA, not a general support grant. Metadata queue, atomic claim, assigned detail and reviewed resolution per [API](08-api.md#privacy-operations-p09). No self-cases. Audit reads and transitions. Verify the requester and record a secure manual handoff for access/correction, preservation or refusal. Only reviewed deactivation may disable a nonstaff account, with session revocation and no outstanding work, money or holds. No general export, automatic erasure or deletion. Forward migration, types and tests required.
- **ADR-024 (R12):** synthetic, count-only dry run. Strictly older than 24 hours for pending uploads, 30 days since rejection for unneeded rejected verification, 30 days for timestamped log and backup inventories. Linked/held evidence and business, audit and trust histories excluded. Unknown eligibility is blocked. Never mutate data. Real retention, secure delivery, exceptions and restore replay require separate owner/legal approval.
- **ADR-025 (R11/R12, 2026-12-21):** owner approved [read-only audit search](08-api.md#redacted-audit-search) for the P09 candidate. MFA `ADMIN_AUDITOR` only. Filter by exact action, target UUID and UTC interval. Return event ID, time, action and target type only. Audit successful reads without search values. No export, actor, target ID, reason or other payload. This is not approval for real data, phase acceptance or deployment.
- **Candidate QA (R13/R14):** WCAG 2.2 AA; cold mobile LCP <=2.5s at 1.6 Mbps down, 750 kbps up, 150ms latency and 4x CPU slowdown. Isolated loopback: 20 fictional providers, 60 offerings, 100 synthetic customers, 100 VUs, 30s ramp and 120s steady, 90% browse/detail/availability and 10% booking commands. Read p95 <500ms, booking p95 <1s, unexpected errors <1%; separate expected conflicts. Repeat on authorized staging. See [tests](11-testing.md).

## Decisions reserved for later gates
- Service area expansion and publishable categories. Define real provider eligibility and credential checks per category before enabling trade.
- Production supervision, independently verified recovery controls, key management and operational readiness for MFA.
- Pilot cancellation and refund-support terms, support hours and future monetization.
- Approve provider document types, retention schedule, deletion exceptions/hold and privacy notice **before using real data**. P03 local can use synthetic data.
- Staging/prod host, DNS name, mail vendor and private object storage/scan service; no provisioning without authorization.
- Accessibility targets, initial performance targets, backups RPO/RTO and actual cost budget.
- Business name availability, registration/consumer obligations, marketplace payments/payouts contract/insurance. PSP and mobile remain deferred.

## ADR update template
ID, date, author, status, context, options, decision, consequences, risk, impacted requirement IDs and paths, verification evidence, owner approval. Never delete previous accepted decisions; supersede explicitly. When baseline is approved, update row statuses and record approval in tracking/STATUS.md.
