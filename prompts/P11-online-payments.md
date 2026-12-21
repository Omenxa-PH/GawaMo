# P11 — Online Payments

**Role:** Principal Payments Architect, Security Reviewer and Financial Reconciliation Engineer.

**Dependency:** Complete and owner-approve [P10-deployment](./P10-deployment.md).

**Requirements:** R15 optional, requires explicit commercial and technical approval.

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
- [docs/12-deployment.md](../docs/12-deployment.md)
- [docs/13-references.md](../docs/13-references.md)

Inspect actual repository and relevant tests/contract/migrations. Confirm the prior approved commit/evidence; if missing or contradictory, stop. Use official versioned references for external behavior. State planned changes and files before editing; preserve unrelated work. Do not invent missing DTOs, dependency versions, event names, data or successful test results. Follow source-of-truth/conflict protocol in AGENTS.md.

## Task prompt
Confirm owner approval, contracted PSP account and marketplace eligibility; qualified review of payout, custody/escrow, refunds, fees, tax and consumer obligations. If absent, STOP with questions; no guess of PayMongo/GCash support. Retrieve actual official API docs/version/event signature semantics, draft ADR and executable contract (including cash vs online mutual exclusion and transition mapping), get owner approval before code. Implement test-only adapter first, hosted checkout, verified raw-body webhook inbox, dedup, replay/mode/account checks, durable processing, immutable amount/currency, refund cap and daily reconciliation. Tests for invalid, delayed and reordered events, duplicate checkout/refund, timeout and amount mismatch. Feature off by default; explicitly authorize live toggle separately after reconciliation/incident readiness. Disable new checkout rollback without dropping pending webhooks. No invented payout or stored wallet.

## Exit gate
T23 sandbox real test integration plus internal tests, provider agreement and mapping documented, no real charges, live flag false until separate explicit release. Blocking any provider capability uncertainty is correct. R15 only VERIFIED for tested sandbox, production enablement separate evidence.

## Deliverables and handoff
- Implement only the named phase scope. Update applicable docs and approved ADR/contract/schema/client artifacts consistently.
- Run targeted and mandatory baseline checks from actual command manifest. Record each executed command, exit status, counts and artifact path; unrun checks explicitly NOT RUN. Do not advance around a blocker.
- Update tracking/TRACEABILITY.md with requirement status and actual test locations; tracking/STATUS.md with phase, actual revision/diff, evidence, risks and remaining work. Mark READY_FOR_REVIEW only if gate truly met; else BLOCKED/IN_PROGRESS.
- Present concise result and list of owner decisions/open risks. Do not self-approve. Stop here; no automatic deployment or optional phase.
