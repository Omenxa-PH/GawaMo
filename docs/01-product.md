# Product requirements

## Vision
Help residents find reliable local professionals for everyday maintenance. Give providers an affordable channel to receive genuine work rather than paying for unqualified leads. GawaMo is a matching and booking platform, not a claim that every worker is employed by GawaMo, licensed for all jobs, or insured. Validate legal classification, consumer protections, name availability and commercial terms before launch.

## Pilot audience and context
Cabuyao, Laguna; English and Filipino-friendly plain language; PHP; Asia/Manila. Residential aircon cleaning, routine plumbing, cleaning and electrical consultation/repair listings. Providers must comply with applicable trade credentials; do not list tasks requiring credentials before they are verified. No emergency dispatch; dangerous situations should use appropriate emergency services rather than the app. Initial target: 20–30 opted-in providers and a small customer cohort, subject to actual recruitment.

| Actor | Need | Success |
|---|---|---|
| Customer | Find a suitable provider and know price, availability, verification and job status | Request without needless back-and-forth; clear confirmation and receipt |
| Provider | Define services, working hours, quote custom jobs, earn directly | Real leads, predictable calendar, manageable quotes |
| Admin/support | Verify identities/credentials, moderate safety issues, resolve complaints | Auditable decisions and restricted data access |
| Visitor | Explore services and provider profiles before signing up | Discover without exposing personal location |

A single account may have customer and provider capability; switching is UI context, not elevated authorization. Admin is separately provisioned, never self-assigned. Pilot: solo provider = one worker/resource; multi-worker teams later.

The [P03 decision](02-decisions.md#p03-identity-decisions) limits the pilot reference area to Cabuyao citywide. Only synthetic adult solo applicants can be tested locally. A local approval establishes no trade eligibility. Account deactivation and deletion are separate requests subject to staff review.

## Requirements (stable IDs; gates mapped in tracking/TRACEABILITY.md)
| ID | Requirement / acceptance at feature level |
|---|---|
| R01 | Visitor browses active categories and published offerings of approved active providers, filtered by area and service; no exact addresses or private verification files. |
| R02 | Customer registers, verifies email, logs in/out, resets password, manages profile and address; only self accesses private data. |
| R03 | Provider applies, submits minimal required evidence, gets admin decision with reason; rejected/suspended providers cannot publish or accept new work. |
| R04 | Approved provider manages offering, fixed price or quote mode, service duration and area, weekly schedule and date overrides; publication requires valid data. |
| R05 | Customer requests fixed-price offering + time; provider accepts/declines; server snapshots price/duration and validates current availability; conflict has recoverable UX. |
| R06 | Customer posts area, category, description and preferred window; eligible providers submit bounded quote; customer accepts one unexpired quote atomically and creates one booking. |
| R07 | Bookings have explicit allowed transitions and participant access; customer/provider can request permitted cancellation, history is auditable. |
| R08 | Booking/request participants exchange text-only messages (no public contact dump); authorized conversation, notifications and unread state. |
| R09 | Provider records cash received directly; customer confirms or disputes; completion and payment are separate. No platform wallet or custody. |
| R10 | Provider requests completion with notes; customer confirms; one verified customer review per completed booking, moderation with reasons. |
| R11 | Participants report dispute/safety issue; authorized admin investigates, records resolution and audits all sensitive actions. |
| R12 | Account privacy request, deactivation, retention handling, secure evidence lifecycle; no real seed PII. |
| R13 | Responsive accessible web, browser back/deep links, error/empty/loading/offline states, optional installable PWA with no sensitive cache. |
| R14 | Reproducible migrations/tests/builds, CI, staging, backups, observability and production launch gates. |
| R15 | Optional verified online payment, refund and reconciliation via contracted PSP; disabled by default. |
| R16 | Optional native mobile clients using same API, consented push, deep links and safe token storage. |

## Customer journeys
1. Search category/area → provider/offer profile → fixed-price booking form → authenticate (return safely to original draft) → request pending → provider confirms → service in progress → completion request → customer confirms job → cash reported and acknowledged → optional review.
2. Post custom job including area, not publicly visible address → eligible verified providers see request → submit quotes with fixed amount/start/end → compare → customer accepts → confirmed booking → same lifecycle. Exact address shared only on confirmed booking.
3. Pending/confirmed cancellation returns clear policy; dispute raised from a relevant booking, support reviews evidence; no automatic financial refunds or liability decisions on cash pilot.

## Priority and exclusions
Pilot includes R01–R14, direct + quote, text chat, in-app notifications and transactional email; browser-first. No bidding auctions, surge pricing, emergency services, cashless checkout, platform wallet, escrow, automatic payouts, background tracking, multi-worker teams, instant automatic assignment, subscriptions, native app, AI matching or nationwide provider seed. R15/R16 follow explicit scope approval.
No marketing notifications without a reviewed lawful basis/preferences. SMS is not in pilot. Optional photo evidence restricted to provider verification (no public customer home photos).

## Business hypothesis and measures
Cash pilot: provider receives cash directly; no automated commission collection or payment hold. Sample future commission 10–15%, optional subscription ₱299/month: hypotheses only. Before launch, validate both sides of the marketplace, tax, invoicing, refund/dispute policy, provider classification, insurance and credentials. Contract a PSP and verify the provider flow before enabling online checkout in P11. Never promise custody or escrow.
Measure real enquiry→request conversion, request→confirmation, median response time, completed jobs, cancellation reasons, repeat bookings, support cases. Privacy-respecting aggregate metrics only, no fabricated ratings. Pilot targets for review (not guarantees): 20 approved providers, 50 genuine completed bookings, <10% unresolved support cases within team-defined period. Review local competition and pricing separately.

## Open product questions
Name/trademark/domain availability; provider fee policy; cancellation rules; credentials per category; evidence retention/support SLA; verification staff and dispute escalation. See docs/02-decisions.md. Human review before real users.
