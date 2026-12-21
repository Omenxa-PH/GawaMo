# P06 — Communication

**Role:** Senior Messaging Engineer, Reliability Engineer and Frontend Developer.

**Dependency:** Complete and owner-approve [P05-booking](./P05-booking.md).

**Requirements:** R08 and R14 outbox reliability.

## Mandatory context (read before work)
- [AGENTS.md](../AGENTS.md), [PLANS.md](../PLANS.md)
- [tracking/STATUS.md](../tracking/STATUS.md), [tracking/TRACEABILITY.md](../tracking/TRACEABILITY.md)
- [docs/03-design.md](../docs/03-design.md)
- [docs/04-screens.md](../docs/04-screens.md)
- [docs/05-architecture.md](../docs/05-architecture.md)
- [docs/06-data.md](../docs/06-data.md)
- [docs/07-domain.md](../docs/07-domain.md)
- [docs/08-api.md](../docs/08-api.md)
- [docs/09-security.md](../docs/09-security.md)
- [docs/11-testing.md](../docs/11-testing.md)
- [docs/12-deployment.md](../docs/12-deployment.md)

Inspect actual repository and relevant tests/contract/migrations. Confirm the prior approved commit/evidence; if missing or contradictory, stop. Use official versioned references for external behavior. State planned changes and files before editing; preserve unrelated work. Do not invent missing DTOs, dependency versions, event names, data or successful test results. Follow source-of-truth/conflict protocol in AGENTS.md.

## Task prompt
Implement conversations per booking or quoted request/provider; participant authorization, readonly historical states, cursor paging and client_message_id idempotency, unread pointer. Poll with backoff/visibility on client (no websocket until approved). Notifications from domain events, durable outbox claim/lease/retry/dead-letter, delivery dedup and redacted metadata; mail adapter configured with dev catcher only, no marketing. Distinguish queued, sent and failure. Test retry crash recovery and out-of-order consumers. Wire messages/notifications UI with empty/loading/failure, accessible composer; no private address in email/notification preview. Keep no generic message bus integration.

## Exit gate
T10/T11/T16: other party denied, duplicate send no duplicate, unread and pagination, closed readonly, event failure/lease/retry/recovery dedup, no PII in outbound payload; UI network retry; all prior gate checks. Record dead-letter operational notes.

## Deliverables and handoff
- Implement only the named phase scope. Update applicable docs and approved ADR/contract/schema/client artifacts consistently.
- Run targeted and mandatory baseline checks from actual command manifest. Record each executed command, exit status, counts and artifact path; unrun checks explicitly NOT RUN. Do not advance around a blocker.
- Update tracking/TRACEABILITY.md with requirement status and actual test locations; tracking/STATUS.md with phase, actual revision/diff, evidence, risks and remaining work. Mark READY_FOR_REVIEW only if gate truly met; else BLOCKED/IN_PROGRESS.
- Present concise result and list of owner decisions/open risks. Do not self-approve. After explicit owner approval, next phase: [P07-payment](./P07-payment.md).
