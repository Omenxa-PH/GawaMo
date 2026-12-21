# Domain rules, transitions and permissions

Canonical state vocabulary. States not listed require approved ADR and updates to schema/API/tests. Actor is authenticated server-side account; provider means owner of profile and currently approved for new jobs. All commands use expectedVersion where mutable aggregate has version. Authorized resource access precedes validation details.

## Roles and resource authorization
| Actor | Scope |
|---|---|
| public | active categories/areas + published offerings of APPROVED providers; public provider data and visible reviews |
| CUSTOMER | own addresses, requests, bookings, quotes for own requests, own conversations, notifications; verified email/active account |
| PROVIDER | own profile/application/offering/calendar/quotes; eligible OPEN requests in published category/area; assigned bookings/conversations; no other provider's quotes or private customer address until confirmed |
| ADMIN_VERIFIER | provisioned admin + MFA; review submitted applications and required private evidence; audit evidence access |
| ADMIN_OPS | provisioned + MFA; category/area and provider suspension/reinstatement; no unrestricted private documents |
| ADMIN_SUPPORT | provisioned + MFA; dispute/review moderation and scoped booking support; evidence on case only |
| ADMIN_AUDITOR | provisioned + MFA; search redacted audit events only (ADR-025). Each successful page read records AUDIT_SEARCH without filter values. No export or case actions. |
| ADMIN_PRIVACY | separately provisioned + MFA; local/test synthetic queue, assigned in-review detail and resolution only; no self-cases |
Account role and object ownership both checked. No public admin signup. Disabled accounts and revoked sessions denied; suspension blocks new jobs/publishing/quotes, existing confirmed jobs visible for safe completion/support only. Public provider disappears immediately on suspension. Existing quotes by suspended provider cannot be accepted. Admin cannot bypass state transitions or invent manual PSP success.
Same account cannot book/quote its own provider service. User can hold both customer/provider capabilities. Public reviews anonymized display name as approved product policy; never email or address.

## P03 identity and verification

Registration creates an UNVERIFIED customer. Only a valid one-time email link activates it. A password reset revokes all sessions. Each staff action requires a current active account, the matching admin scope, an available enrolled factor and a session elevated by TOTP. Pending staff sessions can verify MFA or log out. A privacy request starts OPEN, including DEACTIVATION. Under ADR-023, claim moves it to IN_REVIEW; only the assignee may resolve with a reason (RESOLVED). No erasure. Reviewed disablement revokes sessions and requires a nonstaff account clear of live bookings, open requests, submitted quotes, holds and unresolved cash including pending reconciliation.

Local applicants attest to synthetic adult solo status. A draft can be empty or contain one clean, owner-held VERIFICATION asset of type SYNTHETIC_ID with an expiry date. Submit, approval and reinstatement require one document valid through today in Manila. A verifier must decide the submitted document and give a reason for either outcome. Only an accepted document permits approval. The verifier can reject expired evidence, cannot decide their own application and loses evidence access when the review closes. Operations require a reason to suspend or reinstate and have no verifier rights. Real credential rules and trade remain closed. P04 allows local synthetic catalog publication under ADR-018.

## Provider application
DRAFT → SUBMITTED (provider, documents clean, required types supplied; profile PENDING).
SUBMITTED → APPROVED or REJECTED (verifier, reason, document review, credential rule check; update provider status atomically).
REJECTED → new DRAFT application (old immutable decision retained; profile DRAFT until submit).
APPROVED → SUSPENDED → APPROVED (ops with reason; reinstatement requires valid credential review; approval expired blocks new work).
Offering DRAFT/UNPUBLISHED → PUBLISHED requires an active provider account, an approved profile with accepted unexpired evidence, at least one active service area, an active category without an unresolved credential rule, and valid price and duration for the mode. A consented image requires an owned, clean offering asset and a separately scanned derivative. The owner can unpublish or delete a version-matched DRAFT. Suspension, account disablement, expired approval, lack of active areas, inactive category and required credentials hide listings, including direct links and images. Reinstatement restores visibility only when every condition still holds. Only P05 introduces immutable booking snapshots.

## Scheduling (single worker)
- Weekly ISO day-of-week local Asia/Manila time; exceptions replace whole local date. MVP intervals same day, no overnight; validate sorted nonoverlapping. Slot start grid 30 minutes from 00:00 local; duration from offering positive multiple of 15 min, entire interval fits one allowed interval. Quote start on same grid, end > start and same date; duration multiple of 15 min. Future only; time displayed local, UTC instants on wire. At initial direct booking request or quote submission, the default lead is 2 hours and the default horizon is 30 days. Both are configurable. Confirmation revalidates slot, provider and expiry; it may occur closer than lead time but never at/after start. Slot query does not expose reservation details.
- Direct availability query computes eligible starts and active confirmed reservations. Read is advisory. Pending requests do not reserve; explicitly show "Request sent, not confirmed". At acceptance lock provider calendar and enforce active exclusion constraint; if conflict, 409 SLOT_UNAVAILABLE, pending remains until decline/expiry; customer can cancel and request a new slot.
- Schedule edits cannot invalidate existing active reservations. Provider can remove future unbooked slots. No auto rebooking; cancellation/rebooking uses new booking.
- Quote acceptance also locks request and provider calendar; one accepted quote, one booking. Expiry at min(now + configured TTL, start_at or window_end as relevant); worker expires, but every command checks clock independently. No expired accept even if worker lagged.

## Direct booking state machine
| From | To | Actor / guard | Side effects |
|---|---|---|---|
| none | PENDING | verified customer, fixed public offering, eligible area/address, start allowed | snapshot, expires_at=min(now+pending TTL,start), default TTL 24h; history, notification |
| PENDING | CONFIRMED | assigned provider active, not expired, slot available | reserve interval, cash due record via idempotent booking-confirmed event; immediate booking history, notify |
| PENDING | DECLINED | assigned provider, reason | history/notify |
| PENDING | CANCELLED | customer, reason | history/notify |
| PENDING | EXPIRED | worker or command guard rejects expired | history/notify |
| CONFIRMED | IN_PROGRESS | assigned provider, scheduled service start (at or after start_at), no hold | history/notify |
| CONFIRMED | CANCELLED | customer or provider, until work starts, including late starts, reason and no hold | release reservation, cash due becomes void (event delivery; guard from booking status), history/notify |
| IN_PROGRESS | COMPLETION_REQUESTED | provider, completion note, no hold | history/notify |
| COMPLETION_REQUESTED | COMPLETED | customer, no hold | release reservation, history/notify, enables cash acknowledgement and review |
Terminal: DECLINED, EXPIRED, CANCELLED, COMPLETED. No general status PATCH. In-progress cancellation becomes a dispute; admin cannot arbitrarily mark complete. Dispute sets hold_flag on booking through booking API; while hold prevents start/completion/cancel and cash acknowledgement, participants can still message and support can review. Resolution clears hold; no forced state/payment change.

## Custom job / quotations
- Create request OPEN with private address snapshot, category+area, description, window; end > start, future, same service region. Eligible approved provider has published QUOTE offering for category and matching area. Providers see coarse area and description only; user warned not to include address/contact in free text.
- Provider submits amount (1–10,000,000 PHP centavos), service scope, start/end inside window, offering ref, and expiry server computed min(now+quote TTL,start,window_end), default TTL 24h. Validate current availability. One SUBMITTED quote per provider/request; withdraw and resubmit allowed. QUOTE status SUBMITTED→WITHDRAWN (provider), EXPIRED (worker/clock), or ACCEPTED (customer).
- Customer sees all own quotes. Accept only unexpired SUBMITTED quote for own OPEN request with current provider approval; validate price snapshot and slot. Single transaction sets chosen ACCEPTED, others active REJECTED, request BOOKED, creates CONFIRMED booking from request/quote snapshots and reservation, history/outbox. Losing race returns 409 REQUEST_ALREADY_BOOKED or SLOT_UNAVAILABLE; no partial acceptance.
- Customer closes OPEN request (CLOSED); worker expires (EXPIRED) at expires_at=min(now at creation + request TTL, window_end), default TTL 72h. Close/expire terminally rejects/expires active quotes. No update accepted request. Provider cannot see other quotes, or closed private details except own historical quote summary/conversation.
- For direct booking, conversation per booking; for quote channel per request/provider pair only after provider has submitted a quote (customer can ask questions thereafter). After acceptance booking conversation is distinct, link UI to previous quote thread without copying messages. Historical closed conversation read-only except active booking support/dispute thread; participants only.
- In P06, only a writable booking or an open, unexpired request with a live submitted quote accepts new text. Reusing the sender's client message ID returns the original message for the same normalized text; a different body conflicts. Reading advances only the actor's pointer and never moves it backwards.
- Either participant can block new messages in both directions across the pair's conversations. Only the blocker can clear their own flag. Blocking keeps prior history and does not change bookings. A participant can report a specific incoming message; assigned, elevated support can view that evidence without joining the thread.

## Cash status and completion
See docs/10-payments.md for the payment state table. On CONFIRMED create CASH_DUE via durable consumer; if lagged, a cash command must idempotently ensure the record from a valid booking snapshot. The provider reports only on COMPLETION_REQUESTED or COMPLETED and must report the agreed amount. A mismatch rejects without a cash mutation; either participant can open a booking dispute and hold while cash remains CASH_DUE. Only an explicit cash dispute after a valid report (CASH_REPORTED or CASH_CONFIRMED) sets CASH_DISPUTED and opens a case and hold atomically. The customer confirms cash only after COMPLETED and CASH_REPORTED. Cash is separate from the job lifecycle and never denotes platform-collected funds. Cancelling a CONFIRMED booking with no report voids due. Dispute resolution records an outcome and clears the hold; CASH_DISPUTED remains until a support-reviewed correction workflow is approved. MVP can close with cash unresolved, visibly flagged for manual follow-up.

## Trust & safety
Review customer only, own COMPLETED booking, no active hold, one review, rating 1–5, comment optional max 1000 chars. Review moderation only hide/restore (reason); not edit user text. Aggregate visible count/average, no rating label for zero.
Dispute either participant with CONFIRMED/IN_PROGRESS/COMPLETION_REQUESTED/COMPLETED booking or cash disagreement; one active per booking. OPEN→IN_REVIEW→RESOLVED (support, reason, audit, clear hold). Report safety issues through support; urgent physical danger use appropriate emergency services. No automatic assignment of fault/refunds. Support sees only necessary information and traces audited.

## Event contract (internal durable outbox)

P03 adds `VERIFY_EMAIL` and `RESET_PASSWORD` with only `tokenId`. ProviderApplicationSubmitted and ProviderDecisionRecorded carry only `applicationId`; P06 consumes them for the applicant. Schema version 1 is implicit, event time comes from `created_at` and the optional actor stays in the audit record. Identity mail deduplicates by token ID and discards invalidated or expired tokens.
Envelope {eventId, eventType, schemaVersion:1, occurredAt, aggregateId, actorId?, payload} ; minimal IDs and status only, no address/raw message/identity docs; consumers fetch authorized required data. Event names: ProviderApplicationSubmitted, ProviderDecisionRecorded, BookingRequested, BookingConfirmed, BookingDeclined, BookingCancelled, BookingExpired, BookingStarted, BookingCompletionRequested, BookingCompleted, JobRequestOpened, QuoteSubmitted, QuoteAccepted, QuoteWithdrawn, QuoteRejected, QuoteExpired, JobRequestExpired, JobRequestClosed, MessageSent, CashReported, CashConfirmed, DisputeOpened, DisputeResolved, ReviewModerated. Consumer idempotency by event + channel/recipient. BookingConfirmed and BookingCancelled drive idempotent cash record ensure/void; when out-of-order, read authoritative booking status before changing state. Keep history even if notification fails.
