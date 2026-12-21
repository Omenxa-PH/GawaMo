# P07 — Payment

**Role:** Payments Domain Engineer and Financial Systems QA Engineer.

**Dependency:** Complete and owner-approve [P06-communication](./P06-communication.md).

**Requirements:** R09 cash record foundation.

## Mandatory context (read before work)
- [AGENTS.md](../AGENTS.md), [PLANS.md](../PLANS.md)
- [tracking/STATUS.md](../tracking/STATUS.md), [tracking/TRACEABILITY.md](../tracking/TRACEABILITY.md)
- [docs/01-product.md](../docs/01-product.md)
- [docs/02-decisions.md](../docs/02-decisions.md)
- [docs/05-architecture.md](../docs/05-architecture.md)
- [docs/06-data.md](../docs/06-data.md)
- [docs/07-domain.md](../docs/07-domain.md)
- [docs/08-api.md](../docs/08-api.md)
- [docs/09-security.md](../docs/09-security.md)
- [docs/10-payments.md](../docs/10-payments.md)
- [docs/11-testing.md](../docs/11-testing.md)

Inspect actual repository and relevant tests/contract/migrations. Confirm the prior approved commit/evidence; if missing or contradictory, stop. Use official versioned references for external behavior. State planned changes and files before editing; preserve unrelated work. Do not invent missing DTOs, dependency versions, event names, data or successful test results. Follow source-of-truth/conflict protocol in AGENTS.md.

## Task prompt
Implement cash records only, derived idempotently from CONFIRMED event and authoritative booking snapshot; void on cancellation, reconcile missing due without semantic GET mutation. Cash report/confirm rules in domain; enforce booking status/hold/price and consistent lock order. Model cash dispute command integration with P08, but do not expose half-working public actions before completion/disputes exist. Write service-level tests with domain fixtures and actual DB. Wire cash display for confirmed/cancelled booking; clearly 'Pay provider directly', pending record retry. No real payment, PSP adapter checkout, platform wallet, payout, commission invoice or hidden fee. Keep online flag off. Record integration point for P08 and exact P07 routes exposed.

## Exit gate
T13/T26 relevant foundation tests: duplicate event and out-of-order cancellation, no report before completion requested, no confirm before completion/no hold, mismatch/price guard, no money movement, GET safe. Verify online payment absent/disabled, API authorization, migration/CI. R09 remains IN_PROGRESS pending P08 end-to-end. No gated feature pretending complete.

## Deliverables and handoff
- Implement only the named phase scope. Update applicable docs and approved ADR/contract/schema/client artifacts consistently.
- Run targeted and mandatory baseline checks from actual command manifest. Record each executed command, exit status, counts and artifact path; unrun checks explicitly NOT RUN. Do not advance around a blocker.
- Update tracking/TRACEABILITY.md with requirement status and actual test locations; tracking/STATUS.md with phase, actual revision/diff, evidence, risks and remaining work. Mark READY_FOR_REVIEW only if gate truly met; else BLOCKED/IN_PROGRESS.
- Present concise result and list of owner decisions/open risks. Do not self-approve. After explicit owner approval, next phase: [P08-trust](./P08-trust.md).
