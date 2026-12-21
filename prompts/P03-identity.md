# P03 — Identity

**Role:** Senior Java Security Engineer and Full-Stack Identity Developer.

**Dependency:** Complete and owner-approve [P02-design](./P02-design.md).

**Requirements:** R02,R03,R12 (identity and private verification slice).

## Mandatory context (read before work)
- [AGENTS.md](../AGENTS.md), [PLANS.md](../PLANS.md)
- [tracking/STATUS.md](../tracking/STATUS.md), [tracking/TRACEABILITY.md](../tracking/TRACEABILITY.md)
- [docs/02-decisions.md](../docs/02-decisions.md)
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
Implement Flyway identity/provider/area/asset/audit tables, scoped roles, hashed passwords/tokens and opaque session + CSRF, verified email/reset/revocation, admin provisioning/MFA per approved decision, rate limit and privacy request capture. Add private uploads with purpose, size/MIME/scan and authorization; no real identity docs in dev. If real scanner/MFA unavailable, fail closed and document launch blocker; no bypass in prod. Implement provider profile, draft application, submit, admin approve/reject with reasons and document review; suspend/reinstate controls as scoped. Seed only owner-approved pilot area reference IDs so profile and address forms function (no synthetic public providers). Add auth/profile/address and provider/application/admin verification web routes from screen spec; wire generated types and permission guards, generic errors, no private SSR cache. Add email outbox foundation for verify/reset (transactional durable events, not raw token persisted in generic event payload; use secure purpose-specific delivery storage or regenerate appropriately with approved design). Use fake mail only local. Update OpenAPI and schema alongside implementation.

## Exit gate
T02/T03/T16/T17 relevant cases pass: expired/one-use token, revoked sessions, CSRF, wrong object, pending not approved, malicious/quarantined/oversize upload denied, MFA gate. Audit evidence read. UI auth form error and role nav checked; migrations fresh/upgrade, lint/build/test. No real documents. Note P09 privacy ops still outstanding.

## Deliverables and handoff
- Implement only the named phase scope. Update applicable docs and approved ADR/contract/schema/client artifacts consistently.
- Run targeted and mandatory baseline checks from actual command manifest. Record each executed command, exit status, counts and artifact path; unrun checks explicitly NOT RUN. Do not advance around a blocker.
- Update tracking/TRACEABILITY.md with requirement status and actual test locations; tracking/STATUS.md with phase, actual revision/diff, evidence, risks and remaining work. Mark READY_FOR_REVIEW only if gate truly met; else BLOCKED/IN_PROGRESS.
- Present concise result and list of owner decisions/open risks. Do not self-approve. After explicit owner approval, next phase: [P04-catalog](./P04-catalog.md).
