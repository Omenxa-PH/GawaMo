# GawaMo repository instructions

## Mission
Build a maintainable service marketplace, not a demo or a framework. Preserve original GawaMo branding and mobile-first usability. Work on the exact current phase only.

## Read before changes
1. Inspect repository status, current branch, diffs, manifests, migrations and actual tests. Preserve unrelated user work.
2. Read PLANS.md and tracking/STATUS.md. Read the current phase prompt and its listed input docs; follow cross-links only as needed.
3. Read tracking/TRACEABILITY.md for affected requirements. Inspect existing relevant code and contracts before adding any files.
4. Stop and report if the predecessor has no acceptance/approval evidence or the task contradicts existing instructions. Never mark your own human approval.

## Sources of truth
- Human-approved changes and recorded decisions outrank older plans. No silently overriding docs or code.
- docs/01-product.md and docs/02-decisions.md define scope and decisions. docs/07-domain.md owns state/transitions; docs/06-data.md owns persistence; docs/08-api.md owns public API shape; docs/03-design.md and docs/04-screens.md own UX. Once implemented, checked-in OpenAPI and migrations are executable representations, not permission to diverge.
- If approved docs conflict with actual code/schema or one another, show file/line and consequence. Propose the smallest change, get approval, update all affected documents, contracts, migrations, tests and traceability together. Never invent a missing contract.
- External services: consult official docs for installed version; record exact URL, version/date and relevant constraint. If retrieval/config/credentials unavailable, stop that integration or keep it disabled. Do not guess event names, capabilities or SDK methods.

## Engineering rules
- Modular monolith, clear module ownership, no cross-module repository or entity access. Public module API/events only. No generic microservice platform.
- Java 21; use project's pinned Spring/Maven versions; TypeScript strict and locked packages. Choose compatible stable versions in P00, no floating tags or dependency churn.
- Validate DTOs at boundary, authorize every resource and action server-side, parameterize queries. Never trust role, price, status, owner or payment confirmation from browser.
- Transactional state transitions, append-only histories, optimistic version checks; use DB constraints for concurrency invariants. Durable events/outbox, idempotency and retries where specified.
- Money = integer centavos (PHP); ISO instant UTC on wire, Asia/Manila rendering, intervals [start,end). UUID identifiers, opaque cursor, stable error codes.
- No secrets in repo, tests, logs or frontend. Never deploy, use real credentials, erase data, make charges, change live infra or publish anything without explicit owner authorization. No fake records in production.
- Build responsive UI using documented tokens, reusable accessible primitives and actual API states; no bespoke visual gimmicks, gratuitous gradients, giant hero text or fabricated metrics/reviews.
- Do not change tools or build systems without approved ADR. No unnecessary dependencies. No disabling failing tests or replacing behavior with hardcoded mocks to pass.

## Execution loop
Plan → inspect → implement minimal vertical slice → run targeted and regression checks → update executable contracts/traceability → review diff → handoff. Keep each phase's changes small and meaningful. If a phase is large, work one requirement at a time in same phase.
For each gate report each command, actual exit code/result (PASS/FAIL/NOT RUN), remaining risks, files changed, and proof paths. A blocked check is not pass. Fix failures within scope; report blockers if unresolved. Never invent evidence.

## Handoff
Update tracking/STATUS.md with phase, actual commit/diff reference, requirements delivered, contract changes, commands/results, unresolved work and next phase file. Set gate to READY_FOR_REVIEW only when all mandatory checks passed; otherwise BLOCKED. Human owner alone marks APPROVED. Stop at approval gate. Read prompts/00-workflows.md for recovery, review and continuation.
