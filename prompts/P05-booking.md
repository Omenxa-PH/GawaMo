# P05 — Booking

**Role:** Staff Domain-Driven Design Engineer, PostgreSQL Concurrency Specialist and Full-Stack Developer.

**Dependency:** Complete and owner-approve [P04-catalog](./P04-catalog.md).

**Requirements:** R04 scheduling,R05,R06,R07 direct/quote slice.

## Mandatory context (read before work)
- [AGENTS.md](../AGENTS.md), [PLANS.md](../PLANS.md)
- [tracking/STATUS.md](../tracking/STATUS.md), [tracking/TRACEABILITY.md](../tracking/TRACEABILITY.md)
- [docs/01-product.md](../docs/01-product.md)
- [docs/03-design.md](../docs/03-design.md)
- [docs/04-screens.md](../docs/04-screens.md)
- [docs/05-architecture.md](../docs/05-architecture.md)
- [docs/06-data.md](../docs/06-data.md)
- [docs/07-domain.md](../docs/07-domain.md)
- [docs/08-api.md](../docs/08-api.md)
- [docs/09-security.md](../docs/09-security.md)
- [docs/11-testing.md](../docs/11-testing.md)

Inspect actual repository and relevant tests/contract/migrations. Confirm the prior approved commit/evidence; if missing or contradictory, stop. Use official versioned references for external behavior. State planned changes and files before editing; preserve unrelated work. Do not invent missing DTOs, dependency versions, event names, data or successful test results. Follow source-of-truth/conflict protocol in AGENTS.md.

## Task prompt
Implement provider calendar aggregate lock, weekly rules and local exceptions, accurate available slots, btree_gist exclusion constraint and tests using real PG. Direct pending/accept/decline/cancel/expiry with server snapshot and version/idempotency; quote posting, eligible views, quote submit/withdraw/expire, atomic acceptance and alternative quote rejection. Private address redaction, no own provider jobs. Create durable outbox/history in same transaction; expiry commands use Clock even if worker paused. Enforce one booking per request/quote and active nonoverlap; schedule edit cannot invalidate confirmed reservation. Implement customer booking/request/list/detail/quote compare and provider calendar/queue/actions, conflict UX and allowedActions. Start/completion/cash/review endpoints deferred to P07/P08, no false success or auto accept. Contract and generated types first.

## Exit gate
T05–T09 (current transitions), T16 and T25: two real concurrent customers/quotes conflict, one booking, adjacent slots succeed, expiry and stale version conflict, snapshots stable after catalog edit, wrong participant denied, timezone/overrides/lead/horizon tested. Run e2e direct + quote up to CONFIRMED, cancellation, migration and global regressions; don't claim completion yet.

## Deliverables and handoff
- Implement only the named phase scope. Update applicable docs and approved ADR/contract/schema/client artifacts consistently.
- Run targeted and mandatory baseline checks from actual command manifest. Record each executed command, exit status, counts and artifact path; unrun checks explicitly NOT RUN. Do not advance around a blocker.
- Update tracking/TRACEABILITY.md with requirement status and actual test locations; tracking/STATUS.md with phase, actual revision/diff, evidence, risks and remaining work. Mark READY_FOR_REVIEW only if gate truly met; else BLOCKED/IN_PROGRESS.
- Present concise result and list of owner decisions/open risks. Do not self-approve. After explicit owner approval, next phase: [P06-communication](./P06-communication.md).
