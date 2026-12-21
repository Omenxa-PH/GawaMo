# Payments and monetization architecture

## Pilot (P07 + P08)
Customer pays provider directly in cash. GawaMo stores **acknowledgement records only**; this is not platform-held money, settlement, escrow, wallet, automated refund, or proof of actual transfer. Cash due record is derived idempotently from confirmed booking amount; booking and cash state stay independent. No fees collected automatically. Do not advertise "paid through GawaMo".

P07 delivers due and void records, reconciliation, authorized reads and domain guards. P08 enables the participant commands together with completion, disputes and holds.

| State | Transition + guard |
|---|---|
| CASH_DUE | created after CONFIRMED (durable event plus reconciliation on command), expected = booking price |
| CASH_REPORTED | assigned provider reports exact agreed amount, booking COMPLETION_REQUESTED/COMPLETED and no hold; mismatch rejected with dispute action |
| CASH_CONFIRMED | customer explicitly acknowledges report, booking COMPLETED, no hold, amount matches |
| CASH_DISPUTED | participant invokes cash dispute from CASH_REPORTED or CASH_CONFIRMED for disagreement; creates dispute, sets booking hold atomically |
| CASH_VOID | booking cancelled while due only; no report possible before service completion requested |

Cash status mutation uses payment aggregate optimistic version, idempotency and booking-state check in same transaction (lock booking first, then cash; all commands use same lock order). Booking cancelled event arrives late? Read actual booking state; do not recreate due. Resolve cash dispute via support case note, preserve disputed status until a specifically approved correction workflow exists. No arbitrary admin "paid" button. Cash acknowledgements are auditable but not tax invoices; business/tax requirements must be reviewed.

## Optional online payments (P11; disabled until owner and PSP approve)
Before implementation obtain approved provider contract and correct merchant/account model, supported payment methods, onboarding/KYC, fees, chargeback, settlement recipient, refund capability, platform marketplace restrictions, tax/invoice and reconciliation responsibilities. Do not assume PayMongo/GCash supports split payout, escrow, holding funds, delayed payout or provider-controlled accounts for your exact arrangement. Use a licensed contracted payment service as appropriate; qualified review needed. No live charges until explicit owner approval after sandbox and operational reconciliation.
- Set `APP_ONLINE_PAYMENTS_ENABLED=false` for the pilot and reject activation before P11 approval. Separate staging/test and live credentials/webhook secrets. Create PSP adapter interface (create approved checkout, fetch status, refund only if supported), sandbox/test adapters only in correct profile. Do not fabricate PSP event names, request shapes or capabilities. Copy exact verified docs links in ADR, implement actual SDK/API version. Checkout hosted/tokenized at PSP; do not collect card numbers.
- Server determines amount/currency/booking eligibility from immutable snapshot. Define approved lifecycle and interplay with cash before enabling; one method per booking, no double collection. Idempotency key for checkout and refund; use external ref returned by PSP. Never mark paid from redirect, JS callback, screenshot or unverified webhook.
- Webhook handler: read raw bytes before JSON parsing, validate signature following vendor docs and mode/account, timestamp replay protection appropriate to vendor retry behavior, constant-time compare; reject invalid; persist unique external event ID and payload digest durably then respond promptly; background process idempotently. Reconcile against authoritative PSP status/amount/currency/account; delayed/duplicate/out-of-order events cannot downgrade success. Quarantine unmatched events; redacted alert, authorized audited replay.
- Payment state proposals (map real PSP variants first): CREATED→PENDING→SUCCEEDED/FAILED/EXPIRED; refund separate REQUESTED/PENDING/SUCCEEDED/FAILED, never refund more than captured less successful/pending refunds; state not auto-flipped by user. Settlement records based on external provider data only; no invented money movement.
- Daily reconciliation report: local attempt/refund IDs vs PSP transaction/settlement refs, amount, currency, fee, differences, exceptions; support ownership, no automated balance correction. Manual resolution with audit and approval.
- Test charges in PSP test mode, no real money or personal data. Test invalid signature, replay, timeout, duplicate checkout, double webhook, event reorder, unmatched amount, partial/full refund, failed refund, retry/reconcile, unauthorized access. Confirm actual provider terms and scope before online toggle; roll back by disabling new checkout while still handling existing events.
