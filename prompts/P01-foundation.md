# P01 — Foundation

**Role:** Staff Platform Engineer and Backend Architect.

**Dependency:** Complete and owner-approve [P00-kickoff](./P00-kickoff.md).

**Requirements:** R14 foundation, architectural prerequisites.

## Mandatory context (read before work)
- [AGENTS.md](../AGENTS.md), [PLANS.md](../PLANS.md)
- [tracking/STATUS.md](../tracking/STATUS.md), [tracking/TRACEABILITY.md](../tracking/TRACEABILITY.md)
- [docs/02-decisions.md](../docs/02-decisions.md)
- [docs/05-architecture.md](../docs/05-architecture.md)
- [docs/06-data.md](../docs/06-data.md)
- [docs/08-api.md](../docs/08-api.md)
- [docs/09-security.md](../docs/09-security.md)
- [docs/11-testing.md](../docs/11-testing.md)
- [docs/12-deployment.md](../docs/12-deployment.md)
- [docs/13-references.md](../docs/13-references.md)

Inspect actual repository and relevant tests/contract/migrations. Confirm the prior approved commit/evidence; if missing or contradictory, stop. Use official versioned references for external behavior. State planned changes and files before editing; preserve unrelated work. Do not invent missing DTOs, dependency versions, event names, data or successful test results. Follow source-of-truth/conflict protocol in AGENTS.md.

## Task prompt
Scaffold actual repository layout, Maven wrapper Java 21 with approved Spring line, Next.js strict TS + pinned pnpm, lockfiles, local Compose PostgreSQL/PostGIS, .env.example and startup config validation. Keep the local object store and mail catcher deferred until a feature phase needs them. Establish Flyway base migration, btree_gist extension with proper migration privileges, typed errors, request IDs, injected Clock, private health/readiness and module boundaries. Establish OpenAPI lint/typegen + generated package, starting contract only implemented endpoints (health internal not public API); verify future slices can extend. Implement CI skeleton, compose smoke/test commands, unit/integration scaffolding with real Testcontainers, no business routes. Repository root docs actual start/test command manifest. Avoid Redis and extra frameworks unless approved. No secrets or live integration.

## Exit gate
Fresh build and compose boot, DB/Flyway validate and migration smoke, web baseline route and API health, actual module verification, lint/typecheck/test/build, OpenAPI drift check and CI syntax. Record exact executable commands and T20 partial evidence; R14 remains IN_PROGRESS. If Docker unavailable mark gate BLOCKED, don't claim integration pass.

## Deliverables and handoff
- Implement only the named phase scope. Update applicable docs and approved ADR/contract/schema/client artifacts consistently.
- Run targeted and mandatory baseline checks from actual command manifest. Record each executed command, exit status, counts and artifact path; unrun checks explicitly NOT RUN. Do not advance around a blocker.
- Update tracking/TRACEABILITY.md with requirement status and actual test locations; tracking/STATUS.md with phase, actual revision/diff, evidence, risks and remaining work. Mark READY_FOR_REVIEW only if gate truly met; else BLOCKED/IN_PROGRESS.
- Present concise result and list of owner decisions/open risks. Do not self-approve. After explicit owner approval, next phase: [P02-design](./P02-design.md).
