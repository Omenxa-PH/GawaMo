# P12 — Mobile Growth

**Role:** Senior React Native Engineer, Product Growth Lead and Mobile Security Engineer.

**Dependency:** Complete and owner-approve [P10-deployment](./P10-deployment.md).

**Requirements:** R16 optional, approved separately.

## Mandatory context (read before work)
- [AGENTS.md](../AGENTS.md), [PLANS.md](../PLANS.md)
- [tracking/STATUS.md](../tracking/STATUS.md), [tracking/TRACEABILITY.md](../tracking/TRACEABILITY.md)
- [docs/01-product.md](../docs/01-product.md)
- [docs/02-decisions.md](../docs/02-decisions.md)
- [docs/03-design.md](../docs/03-design.md)
- [docs/04-screens.md](../docs/04-screens.md)
- [docs/05-architecture.md](../docs/05-architecture.md)
- [docs/08-api.md](../docs/08-api.md)
- [docs/09-security.md](../docs/09-security.md)
- [docs/11-testing.md](../docs/11-testing.md)
- [docs/12-deployment.md](../docs/12-deployment.md)
- [docs/13-references.md](../docs/13-references.md)

Inspect actual repository and relevant tests/contract/migrations. Confirm the prior approved commit/evidence; if missing or contradictory, stop. Use official versioned references for external behavior. State planned changes and files before editing; preserve unrelated work. Do not invent missing DTOs, dependency versions, event names, data or successful test results. Follow source-of-truth/conflict protocol in AGENTS.md.

## Task prompt
Review pilot metrics and approve native app scope. Confirm Expo/React Native versions and official OIDC/PKCE or approved native token architecture; no reuse of browser session with unsafe storage, draft ADR/API additions and get approval. Build native screens using shared API types and design tokens adapted to platform, secure store, safe deep link allowlist, accessible navigation, consented push if approved, permissions minimal. No duplicate business logic, background exact GPS or offline pending payment/booking mutation. Native checkout excluded unless P11 separately approved. Provider app may follow separately. Prepare store signing/release profiles and privacy disclosures; do not publish or create store accounts without authorization. Future growth (multi-worker, provider subscription, recommendations) requires separate product/architecture ADR; do not sneak into mobile phase.

## Exit gate
T24 on actual supported physical/simulator devices and real API staging, permissions/deep links/auth logout/offline/accessibility, build/signing check; store publish separate owner step. Document tests not run, known limitations, no unapproved payment. Stop for review.

## Deliverables and handoff
- Implement only the named phase scope. Update applicable docs and approved ADR/contract/schema/client artifacts consistently.
- Run targeted and mandatory baseline checks from actual command manifest. Record each executed command, exit status, counts and artifact path; unrun checks explicitly NOT RUN. Do not advance around a blocker.
- Update tracking/TRACEABILITY.md with requirement status and actual test locations; tracking/STATUS.md with phase, actual revision/diff, evidence, risks and remaining work. Mark READY_FOR_REVIEW only if gate truly met; else BLOCKED/IN_PROGRESS.
- Present concise result and list of owner decisions/open risks. Do not self-approve. Stop here; no automatic deployment or optional phase.
