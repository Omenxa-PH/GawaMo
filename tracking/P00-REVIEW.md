# GawaMo kickoff review

**20 December 2026 · P00 · APPROVED by the owner**

The blueprint is feasible for a small residential pilot. The highest risks are eligibility checks, access to identity documents, double booking and handling cash disagreements. Keep the pilot small enough for staff to review each provider and handle complaints. Demand, provider availability, operating cost and staffing have no field evidence in this workspace.

The [P00 approval record](STATUS.md#owner-approval-entry-human-or-authorized-explicit-instruction) identifies the reviewed revision. [ADR-001–014 and ADR-016](../docs/02-decisions.md) record the approved design decisions. ADR-015 remains deferred. See the [version evidence](../docs/13-references.md) and [coverage reconciliation](TRACEABILITY.md#approved-mapping-reconciliation).

## Decisions for the owner before P01

| ID | Approved decision |
|---|---|
| A | Use [Omenxa-PH/GawaMo](https://github.com/Omenxa-PH/GawaMo) as the remote. The reviewed baseline is in the [local checkout](STATUS.md#latest-stable-stack-review--2026-12-20). |
| B | Deliver R01–R14 for the web-first, direct-cash pilot. R15, R16 and ADR-015 are deferred. Store, hosting and other open policy choices retain their later gates. |
| C | Use the [approved pins](STATUS.md#approved-pins) and Spring Boot-managed JUnit Jupiter 6.1.3. Verify the direct Next lint plugin trial with strict peer checks in P01. |
| D | Test the recorded amd64 PostGIS digest under local emulation and native amd64 CI. Verify the server, extensions and image in P01. Defer local mail and private object storage until needed. |
| E | Use self-hosted accounts, manual admin provisioning and password plus authenticator-app TOTP. The owner accepts TOTP's phishing risk. Review enrollment and recovery before P03. |
| F | Apply the configurable 2-hour lead and 30-day horizon at submission with 24/24/72-hour expiry defaults, capped by the applicable start or window end. Recheck acceptance against the start and expiry. [Domain rules](../docs/07-domain.md) |
| G | Apply the documented phase sequencing and [coverage reconciliation](TRACEABILITY.md#approved-mapping-reconciliation). Retain human review after every phase and the later decisions below. |

## What the pilot would validate

- **Market and roles (R01–R04).** Start in Cabuyao, Laguna, with public area-based browsing, verified customers, manually vetted solo providers and separate staff roles. Proposed categories are aircon cleaning, routine plumbing, cleaning and electrical consultation/repair. Allow only cleared tasks. No emergency dispatch or teams. One account can buy and offer services but cannot book itself.
- **Two booking paths (R05–R08).** A fixed-price request remains pending until the provider accepts. A customer choosing one eligible quote confirms a booking atomically. Use PHP integer centavos, UTC instants and Asia/Manila display. Show coarse area before confirmation. Limit text chat, polls, unread state, in-app notices and transactional email to authorized contexts. No SMS or live location dependency.
- **Trust and economics (R09–R12).** The provider receives cash directly. The provider reports the exact amount, and the customer can acknowledge it after completion or raise a disagreement. Completion permits one customer review even if cash is pending, subject to holds. Describe any receipt as an acknowledgement summary. It proves neither transfer nor tax invoicing. No fees, custody, wallet, escrow, payouts or automatic refunds. Include audited support, privacy requests and deactivation.
- **Experience and reliability (R13–R14).** Mobile-first Next.js App Router, English with translation-ready, Filipino-friendly copy, original evergreen tokens, reusable keyboard-accessible controls, licensed imagery and useful empty/error/offline states. Responsive web reaches both sides of the market with one client. Installability is optional. Never cache private pages or queue offline bookings. Require reproducible builds, migration checks, recovery and support readiness.

**Commercial decision.** Test whether residents can find available providers and providers receive genuine work before setting prices for the platform. Recruit 20–30 opted-in providers as a goal. Review the proposed 20 approvals, 50 real completions and <10% unresolved cases alongside enquiry-to-request and request-to-confirmation rates, response time, cancellations and repeats. Define the cohort, reporting period, case denominator and age cutoff before judging success. No recruitment, conversion, pricing or revenue claim is established. Validate costs and willingness to pay separately. `docs/01-product.md:47–52` contains hypotheses only.

## Architecture assessment

Proposed pilot topology, condensed from [the module and deployment design](../docs/05-architecture.md). Only the proxy is public. The worker runs with the monolith.

```mermaid
flowchart LR
  U[Mobile and desktop browsers] -->|HTTPS| P[Same-origin reverse proxy]
  P -->|Pages| W[Next.js web]
  P -->|/api/v1| A[Spring Boot API]
  W -->|Private SSR requests| A
  A -->|State, audit and outbox| DB[(PostgreSQL and PostGIS)]
  A -->|Quarantine and authorized reads| S[Private object storage]
  S --> Q[Scan before release]
  T[Outbox and expiry worker] -->|Claim and retry| DB
  T --> M[Transactional mail]
```

**Why it fits.** One database lets a booking command enforce an invariant across the calendar, quote, reservation, history and outbox in one transaction. Area IDs suffice for search. PostGIS leaves room for approved geometry later. Provider overlap protection uses PostgreSQL range exclusion with `btree_gist` independently of geospatial features. Defer Redis, WebSockets and additional services until measured need.

**Boundaries to preserve.** Identity owns sessions and addresses, providers own verification, catalog owns listings and booking owns calendars and transitions. Messaging, payments and trust use booking's public API. Operations records redacted audit entries. Use a read projection for visible review summaries. Enforce acyclic dependencies and forbid cross-module repository access. Keep one versioned OpenAPI contract, generated TS client and forward-only Flyway history. Choose schema naming, module verification and contract tooling in P01 before first use.

**Evidence required later.** Use server-authorized opaque sessions, secure host-only cookies, CSRF and origin checks, no private SSR caching and no browser-supplied authority over price, status or participants. Lock the calendar on edits and acceptance, recheck eligibility and expiry, and exclude overlapping active intervals `[start,end)`. Preserve adjacent slots and one winning quote. Test competing commands, stale versions, idempotent retries and out-of-order delivery on real PostgreSQL. The design alone cannot prove those guarantees.

## Roadmap and source conflicts

[PLANS.md](../PLANS.md) gives **35–68 indicative workdays** for P00–P10 by summing the rows. The 12–22 part-time weeks depend on capacity, reviews, testing and recruitment. Re-estimate after the foundation and first complete booking flow. Do not promise a launch date.

The findings below refer to the reviewed baseline. The P00 approval handoff records their resolution.

| Gate | Finding and consequence | Approved clarification |
|---|---|---|
| P01–P02 | `prompts/P01-foundation.md:24,30` and the same handoff line through P12 repeat the P00 documentation qualifier. This can confuse later implementation scope. | Apply the qualifier to P00 alone. Keep P01 limited to foundation and T20 partial evidence, then P02 isolated UI states and human visual review. |
| P01 | `docs/10-payments.md:18` uses `ONLINE_PAYMENTS_ENABLED` while `docs/12-deployment.md:26` uses `APP_ONLINE_PAYMENTS_ENABLED`. Two switches could give a misleading operational signal. | Use the environment contract's single prefixed name, default false and reject activation for the pilot. Keep PSP routes absent. |
| P03–P06 | `docs/05-architecture.md:59,64,69`, `docs/06-data.md:34,49` and `prompts/P03-identity.md:25`, `prompts/P05-booking.md:25`, `prompts/P06-communication.md:25` require durable writes before full delivery exists. A direct dependency back to messaging would create a cycle. | Approve a narrow transactional publication interface with messaging-owned persistence. Establish secure verification/reset mail delivery in P03, append booking events in P05 and complete retries, deduplication and dead letters in P06. Keep raw tokens out of generic events. P04 owns discovery, P05 owns schedules. |
| P07–P08 | `PLANS.md:14` suggests complete dual acknowledgement in P07. `docs/08-api.md:103–105,146` and `prompts/P07-payment.md:25–28` defer user actions until completion and dispute support exist. | P07 proves cash due, void, reconciliation, authorized reads and guards. P08 proves completion, reporting, acknowledgement, disputes, holds and reviews end to end. No half-working actions. |
| P09–P10 | `prompts/P09-quality.md:28–31` permits staging-like load. `docs/11-testing.md:35–36` and `prompts/P10-deployment.md:22–25` require real staging evidence. | Label P09 synthetic results as candidate evidence. Repeat T21 on authorized staging and prove T22 restore, rollback and alerts in P10. Keep R14 open through those gates. |
| P11–P12 | `docs/01-product.md:48` mentions PSP approval before launch. `docs/10-payments.md:16–18` and `PLANS.md:18–19,28–30` separate online checkout from the cash pilot and native work. | Review cash business obligations before launch. Require a contracted provider and verified capabilities for P11 only. P12 follows P10 plus scope approval and needs P11 only for native checkout. No payment or mobile capability is assumed. |

## Decisions that can wait until the affected work

| Deadline | Owner question and recommended treatment | Why it matters |
|---|---|---|
| Before P03 | Which areas, minimum eligibility, categories, credentials, evidence types, expiry checks and reviewers are allowed? Require an approved task-to-evidence list, manual verification against the issuer where applicable, reasoned decisions and renewal checks. Disable unsupported work. | `docs/01-product.md:7`, `docs/06-data.md:15–20` and `docs/07-domain.md:19–23` require category eligibility. A profile approval alone cannot prove it. Use synthetic evidence only. |
| Before P03 | Who provisions staff and verifies recovery? Propose supervised enrollment, protected per-admin factor secrets, short-lived session-bound challenges, throttling, single-use verification, session rotation, revocation and independently verified, audited re-enrollment. Deny privileged access on failure. | `docs/06-data.md:10–11` and `docs/08-api.md:43–44` lack enrollment, factor storage and recovery definitions. Approve these and the secure email token delivery design before implementation. Test bypass, replay, recovery and evidence reads. |
| Before P03 and P09 | Is deactivation immediate or staff-reviewed? Define session revocation, open jobs, dispute holds, retained records and support access. Approve operator procedures and tests by P09. | R12 and `docs/04-screens.md:15` promise deactivation. `docs/06-data.md:13` and `docs/08-api.md:45–52,147` provide no corresponding command or request kind. Deletion and deactivation need distinct treatment. |
| Before P04 | Is ₱100,000 the ceiling for both fixed offers and quotes? | `docs/08-api.md:6,77–81,110` proposes a cap. Apply the same approved maximum to server validation, forms and tests, in integer centavos. |
| Before P05 | Approve 30-minute starts, 15-minute duration increments and same-day work? May either party cancel a confirmed job after scheduled start if work has yet to begin? | `docs/07-domain.md:26–29,37–43` uses the IN_PROGRESS transition. `docs/11-testing.md:23` covers before start. Specify the late-start case, reasons, no-show handling and tests. Recommend no automated penalties. |
| Before P06 | How can a participant report or block harassment before a booking exists? Who can still contact whom during an active case? | `docs/09-security.md:19` expects reporting and blocking. `docs/07-domain.md:43,50,57` and `docs/08-api.md:118–124,135–140` leave pre-booking safety and block behavior unspecified. Agree on support access and denial tests before enabling chat. |
| Before P07 | Should a mismatched amount automatically open a dispute? Recommend rejecting the report without mutation and offering an explicit dispute. For a disagreement while still due, decide whether to use a general booking dispute or approve an additional cash transition. | `docs/06-data.md:36` and `docs/07-domain.md:53` imply automatic action. `docs/10-payments.md:9–14` and T13 in `docs/11-testing.md:27` offer a dispute but cash disputes start only from reported or confirmed. Lock booking before cash, set the hold atomically and retain disputed history. No manual paid override. |

After each owner choice, align the affected ADR, product, data, domain, API, screens, phase instructions and tests together. Add executable artifacts only in the authorized phase. No missing route, state or event has been invented here.

## Operating and launch gates

| Environment | Access and evidence required |
|---|---|
| Local | Git baseline, approved toolchain, working Docker and package/image access. Use disposable synthetic records, a local mail catcher and isolated private storage when needed. Quarantine uploads if scanning is unavailable. No live mail, DNS, hosting, PSP, identity vendor, geocoder, app-store account or customer data needed. |
| CI | The GitHub repository is selected. Runner access, branch protection, workflows and isolated database evidence are pending. Restrict tokens and registry access. No production credentials. |
| Staging | Obtain separate authorization for a host/project, DNS/TLS, registry, isolated database, bucket, test mail, real test scanner, monitoring and offsite backup access. Use synthetic UAT records and distinct keys. Validate restore and support procedures. |
| Production | Separate private services, live mail/storage/scan agreements, restricted secrets, named on-call and rollback owners, tested release digest and explicit release approval. Provisioning, DNS changes and public launch each require authorization. No accounts or environments were verified or created. |

**Before real data**, name the privacy contact and approve the impact assessment, notice, evidence access, retention, deletion exceptions, dispute holds, backup expiry and deletion replay. The retention periods in the [security](../docs/09-security.md#data-handling) and [operations](../docs/12-deployment.md#observability-and-ops) specs remain proposals. Keep real identity documents out of local development and CI.

**Quality targets.** Confirm WCAG 2.2 AA before P02. Before P09, approve a dataset, throttling profile and [proposed measures](../docs/05-architecture.md#nfr-starting-targets-not-measured) of 100 virtual users, p95 below 500 ms for indexed/cached reads and 1 s for booking commands excluding external network, fewer than 1% unexpected errors and LCP ≤2.5 s. Before P10, confirm budget, host, DNS, vendors, tolerance for single-host downtime, RPO 24h and RTO 4h. No measured capacity or recovery claim exists.

**Before launch**, obtain qualified review of the name, jurisdiction, registration, trade permissions, provider classification, insurance, taxes and invoicing, consumer terms and privacy. Publish cancellation, cash complaint, safety and refund-support terms with actual staffing, hours, response commitments and escalation contacts. Confirm consenting providers, rehearsal evidence, remaining risk acceptance and the owner's go/no-go separately. General availability requires a further review of pilot outcomes and operating capacity.
