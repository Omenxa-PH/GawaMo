# P08 — Trust

**Role:** Trust and Safety Engineer, Senior Full-Stack Developer and QA Lead.

**Dependency:** Complete and owner-approve [P07-payment](./P07-payment.md).

**Requirements:** R07 completion,R09,R10,R11.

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
- [docs/10-payments.md](../docs/10-payments.md)
- [docs/11-testing.md](../docs/11-testing.md)

Inspect actual repository and relevant tests/contract/migrations. Confirm the prior approved commit/evidence; if missing or contradictory, stop. Use official versioned references for external behavior. State planned changes and files before editing; preserve unrelated work. Do not invent missing DTOs, dependency versions, event names, data or successful test results. Follow source-of-truth/conflict protocol in AGENTS.md.

## Task prompt
Implement booking start/completion request/confirm transitions, cash report/confirm and dispute integration with shared lock/order and hold flag, user review once, aggregate visible review projection, admin dispute queue/start/resolve with audit, review moderation, provider suspension existing work safety. Add customer/provider booking details/timeline/action buttons tied to server allowedActions, verified ratings, dispute forms and admin screens; no direct admin override of status/payment, no auto refund. Preserve disputed cash status until approved correction flow. Wire full end-to-end customer and provider journeys, actual feedback and empty states. Finish all public MVP routes except reviewed privacy/legal content and operations gates. Update docs/contracts and traceability.

## Exit gate
T09/T12–T16/T26 full: direct and quote to completed, cash exact amount acknowledgment, mismatch/dispute/hold, one review and moderation, no cross-account details, audit reason; browser multi-role UAT synthetic, screenshot review. R07/R09–R11 verify where actual tests pass. No unresolved critical feature gap; real policy content still launch gated.

## Deliverables and handoff
- Implement only the named phase scope. Update applicable docs and approved ADR/contract/schema/client artifacts consistently.
- Run targeted and mandatory baseline checks from actual command manifest. Record each executed command, exit status, counts and artifact path; unrun checks explicitly NOT RUN. Do not advance around a blocker.
- Update tracking/TRACEABILITY.md with requirement status and actual test locations; tracking/STATUS.md with phase, actual revision/diff, evidence, risks and remaining work. Mark READY_FOR_REVIEW only if gate truly met; else BLOCKED/IN_PROGRESS.
- Present concise result and list of owner decisions/open risks. Do not self-approve. After explicit owner approval, next phase: [P09-quality](./P09-quality.md).
