# P00 — Kickoff

**Role:** Principal Software Architect, Product Owner and Security Architect.

**Dependency:** No predecessor; inspect repository before making any plan changes.

**Requirements:** R01–R16 planning only.

## Mandatory context (read before work)
- [AGENTS.md](../AGENTS.md), [PLANS.md](../PLANS.md)
- [tracking/STATUS.md](../tracking/STATUS.md), [tracking/TRACEABILITY.md](../tracking/TRACEABILITY.md)
- [docs/01-product.md](../docs/01-product.md)
- [docs/02-decisions.md](../docs/02-decisions.md)
- [docs/05-architecture.md](../docs/05-architecture.md)
- [docs/09-security.md](../docs/09-security.md)
- [docs/10-payments.md](../docs/10-payments.md)
- [docs/13-references.md](../docs/13-references.md)

Inspect actual repository and relevant tests/contract/migrations. Confirm the prior approved commit/evidence; if missing or contradictory, stop. Use official versioned references for external behavior. State planned changes and files before editing; preserve unrelated work. Do not invent missing DTOs, dependency versions, event names, data or successful test results. Follow source-of-truth/conflict protocol in AGENTS.md.

## Task prompt
Inspect root, Git state, tooling and operating constraints; do not assume a clean repo. Present product scope, cash-first and web-first decision, architecture diagram, key risks and exact owner questions. Verify actual compatible stable Java/Spring/Maven/Node/pnpm/Next/PG/PostGIS versions against primary docs (if blocked list unknown). Record pins and version sources, required accounts and which are not needed locally. Confirm ADRs with owner; keep future PSP/native features deferred. Propose admin MFA/verification credential method and approved pilot policies; if policy unknown real data and launch remain blocked. Confirm frontend tooling, local Docker capability and staged environments. Amend affected docs only when owner explicitly agrees. No app code, containers, account creation or production action.

## Exit gate
Owner approves scope and decisions explicitly; versions compatible and recorded or development blocker documented. Required input owner choices answered or separated as local vs launch blockers; no fake version/approval. Record P00 evidence and decision updates; stop.

## Deliverables and handoff
- Implement only the named scope (P00 documentation-only); update applicable docs and approved ADR/contract/schema/client artifacts consistently.
- Run targeted and mandatory baseline checks from actual command manifest. Record each executed command, exit status, counts and artifact path; unrun checks explicitly NOT RUN. Do not advance around a blocker.
- Update tracking/TRACEABILITY.md with requirement status and actual test locations; tracking/STATUS.md with phase, actual revision/diff, evidence, risks and remaining work. Mark READY_FOR_REVIEW only if gate truly met; else BLOCKED/IN_PROGRESS.
- Present concise result and list of owner decisions/open risks. Do not self-approve. After explicit owner approval, next phase: [P01-foundation](./P01-foundation.md).
