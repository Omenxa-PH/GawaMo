# P09 — Quality

**Role:** Independent QA Lead, Application Security Engineer and Accessibility Specialist.

**Dependency:** Complete and owner-approve [P08-trust](./P08-trust.md).

**Requirements:** R12,R13,R14 and R01–R11 regression.

## Mandatory context (read before work)
- [AGENTS.md](../AGENTS.md), [PLANS.md](../PLANS.md)
- [tracking/STATUS.md](../tracking/STATUS.md), [tracking/TRACEABILITY.md](../tracking/TRACEABILITY.md)
- [docs/01-product.md](../docs/01-product.md)
- [docs/02-decisions.md](../docs/02-decisions.md)
- [docs/03-design.md](../docs/03-design.md)
- [docs/04-screens.md](../docs/04-screens.md)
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
Audit every requirement and route vs actual implementation. Complete privacy request restricted operator process and retention dry-run based on reviewed policy; no real deletion or production data. Resolve approved contract changes before coding. Run actual test matrix; negative object-authorization, DTO tampering, session/CSRF/role, uploads, money/races, outbox; validate migrations fresh + upgrade. Run browser visual/a11y at standard widths, slow network, error/empty, critical screen reader/keyboard, no private cache. Dependency/secret scans and SBOM, staging-like load test with synthetic dataset, actual performance results. Inspect UI against anti-AI design rubric, fix within scope. Do not disable tests or pretend synthetic results are production. Review PIA/data inventory and known operational policy gaps; owner/legal review for launch. Write release candidate summary, prioritized defects, mitigation and remaining launch blockers.

## Exit gate
T01–T21 + T25/T26 actual evidence where applicable; all required local/staging-like checks pass, high/critical findings resolved or explicit no-go. T21 staging-like results are candidate evidence. P10 repeats T21 on authorized staging and proves T22. Include screenshot and load reports, scan results, actual test counts, unrun checks clearly marked. Owner approves candidate for staging, not production.

## Deliverables and handoff
- Implement only the named phase scope. Update applicable docs and approved ADR/contract/schema/client artifacts consistently.
- Run targeted and mandatory baseline checks from actual command manifest. Record each executed command, exit status, counts and artifact path; unrun checks explicitly NOT RUN. Do not advance around a blocker.
- Update tracking/TRACEABILITY.md with requirement status and actual test locations; tracking/STATUS.md with phase, actual revision/diff, evidence, risks and remaining work. Mark READY_FOR_REVIEW only if gate truly met; else BLOCKED/IN_PROGRESS.
- Present concise result and list of owner decisions/open risks. Do not self-approve. After explicit owner approval, next phase: [P10-deployment](./P10-deployment.md).
