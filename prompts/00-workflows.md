# Prompt navigator and reusable workflows

Run one phase at a time from repository root in VS Code Codex. Each Markdown file is a full task prompt; Codex should read it as instructions when you request execution. These are not magic guarantees against errors; they require inspection, tests and human gates. Do not paste the whole archive into one context.

| Phase | Prompt |
|---|---|
| P00 | [Kickoff and decisions](P00-kickoff.md) |
| P01 | [Foundation and CI](P01-foundation.md) |
| P02 | [Design system and UX](P02-design.md) |
| P03 | [Auth, onboarding, verification](P03-identity.md) |
| P04 | [Catalog and discovery](P04-catalog.md) |
| P05 | [Booking, calendar and quotations](P05-booking.md) |
| P06 | [Communication and notifications](P06-communication.md) |
| P07 | [Cash acknowledgements](P07-payment.md) |
| P08 | [Completion, reviews, trust and disputes](P08-trust.md) |
| P09 | [QA, security and accessibility](P09-quality.md) |
| P10 | [CI/CD, staging and launch](P10-deployment.md) |
| P11 | [Optional online payment](P11-online-payments.md) |
| P12 | [Optional native mobile/growth](P12-mobile-growth.md) |

## Start a phase
Copy into Codex; substitute literal path only. 
```text
Role: Technical Lead and phase delivery owner.
Read AGENTS.md, PLANS.md, tracking/STATUS.md, tracking/TRACEABILITY.md and prompts/<selected-phase>.md. Follow that prompt including its domain role. Inspect the actual repository and predecessor evidence first. If previous approval or a required decision is missing, report it without implementation. Implement only this phase, execute real gates, update both tracking files, and stop for my review. Do not mark APPROVED or proceed to another phase.
```

## Resume interrupted task
```text
Role: Senior Software Maintenance Engineer.
Read AGENTS.md, PLANS.md, tracking/STATUS.md, tracking/TRACEABILITY.md and the current phase prompt. Inspect git status/diff, test commands and handoff; preserve uncommitted user work. Verify which intended changes really exist, identify incomplete requirements, and continue the smallest outstanding slice. Rerun relevant tests, update factual evidence. Do not restart the project, regenerate working code, change stack, or advance phases.
```

## Independent review (use a fresh Codex session before approval)
```text
Role: Independent Staff Engineer, QA Lead and Application Security Reviewer.
Read AGENTS.md, current phase prompt, source-of-truth docs named in it, tracking/STATUS.md and tracking/TRACEABILITY.md. Review actual diff against approved scope and migration/API/UI compatibility. Run the phase's required checks where possible. Report findings by severity with file/line, reproduction, requirement ID, risk and minimal fix. Specifically inspect authorization, state guards, concurrency, contract drift, hidden mock data, responsive states and unsupported claims. Do not edit code unless I ask; do not declare pass for checks not executed. End with PASS_FOR_OWNER_REVIEW or BLOCKED and evidence.
```

## Bug / failing gate
```text
Role: Senior Debugging Engineer.
Read AGENTS.md, current phase and status. Reproduce the failure with exact command and environment. Trace root cause from actual logs/code/tests; don't guess APIs or patch symptoms. Add a failing regression test when feasible, implement minimal fix, run targeted and required regression gates. Update handoff with evidence, note blockers. Do not skip, delete, weaken or mock away a failing check; ask before changing architecture/schema.
```

## Contract or feature change
```text
Role: Product Owner and Principal Architect.
Read AGENTS.md, PLANS.md, docs/01-product.md, docs/02-decisions.md and affected contracts. Analyze proposed change [insert requirement] against current code/schema, permissions, UX, migrations, security, test and deployment impact. Identify conflicting rules, affected IDs/paths and lowest-risk options. Draft ADR and change plan; do not implement until I approve. After approval update docs, OpenAPI, migrations, clients, tests and traceability together.
```

## Human approval / next phase
```text
Role: Release Coordinator.
I approve phase [Pxx] at reviewed commit [SHA], subject to these limitations [none or list]. Record this explicit approval in tracking/STATUS.md after checking that the gate evidence matches the reviewed revision. Set next phase to NOT_STARTED. Do not code the next phase in this task.
```
