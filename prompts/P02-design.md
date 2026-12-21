# P02 — Design

**Role:** Senior Product Designer, UX Researcher and Frontend Design Systems Engineer.

**Dependency:** Complete and owner-approve [P01-foundation](./P01-foundation.md).

**Requirements:** R13 design foundation.

## Mandatory context (read before work)
- [AGENTS.md](../AGENTS.md), [PLANS.md](../PLANS.md)
- [tracking/STATUS.md](../tracking/STATUS.md), [tracking/TRACEABILITY.md](../tracking/TRACEABILITY.md)
- [docs/01-product.md](../docs/01-product.md)
- [docs/03-design.md](../docs/03-design.md)
- [docs/04-screens.md](../docs/04-screens.md)
- [docs/05-architecture.md](../docs/05-architecture.md)
- [docs/08-api.md](../docs/08-api.md)
- [docs/11-testing.md](../docs/11-testing.md)

Inspect actual repository and relevant tests/contract/migrations. Confirm the prior approved commit/evidence; if missing or contradictory, stop. Use official versioned references for external behavior. State planned changes and files before editing; preserve unrelated work. Do not invent missing DTOs, dependency versions, event names, data or successful test results. Follow source-of-truth/conflict protocol in AGENTS.md.

## Task prompt
Define original evergreen brand and tokens, responsive shell, navigation patterns, accessible primitives, form/error/status components, realistic typography/spacing. Use original/appropriately licensed service photography only where meaningful; record source/license, avoid generic gradients or fabricated provider stats. Implement reusable components, isolated visual fixtures/stories for customer, provider and admin states, low-fi to polished mobile/desktop layout. Public root may show real navigation/available empty states only; no fake data, disabled placeholders in production. Create the route structure without claiming unimplemented workflows; if protected auth not ready, use isolated preview/stories rather than expose private shells. Capture screenshots at required sizes, inspect and fix overflow/contrast/keyboard. Design file/component inventory and route mapping. Get human visual review before domain coding.

## Exit gate
Tokens/styles and components implemented, visual fixture route not exposed in production, accessible keyboard/form states, screenshots for 360/390/768/1024/1440 with manual inspection, typecheck/build/lint; T18/T19 partial evidence. Owner approves visual direction; no claim of complete UI before integration.

## Deliverables and handoff
- Implement only the named phase scope. Update applicable docs and approved ADR/contract/schema/client artifacts consistently.
- Run targeted and mandatory baseline checks from actual command manifest. Record each executed command, exit status, counts and artifact path; unrun checks explicitly NOT RUN. Do not advance around a blocker.
- Update tracking/TRACEABILITY.md with requirement status and actual test locations; tracking/STATUS.md with phase, actual revision/diff, evidence, risks and remaining work. Mark READY_FOR_REVIEW only if gate truly met; else BLOCKED/IN_PROGRESS.
- Present concise result and list of owner decisions/open risks. Do not self-approve. After explicit owner approval, next phase: [P03-identity](./P03-identity.md).
