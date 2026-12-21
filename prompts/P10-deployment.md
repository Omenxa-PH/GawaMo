# P10 — Deployment

**Role:** Senior DevOps Engineer, Site Reliability Engineer and Release Manager.

**Dependency:** Complete and owner-approve [P09-quality](./P09-quality.md).

**Requirements:** R14 staging and launch.

## Mandatory context (read before work)
- [AGENTS.md](../AGENTS.md), [PLANS.md](../PLANS.md)
- [tracking/STATUS.md](../tracking/STATUS.md), [tracking/TRACEABILITY.md](../tracking/TRACEABILITY.md)
- [docs/02-decisions.md](../docs/02-decisions.md)
- [docs/05-architecture.md](../docs/05-architecture.md)
- [docs/09-security.md](../docs/09-security.md)
- [docs/10-payments.md](../docs/10-payments.md)
- [docs/11-testing.md](../docs/11-testing.md)
- [docs/12-deployment.md](../docs/12-deployment.md)

Inspect actual repository and relevant tests/contract/migrations. Confirm the prior approved commit/evidence; if missing or contradictory, stop. Use official versioned references for external behavior. State planned changes and files before editing; preserve unrelated work. Do not invent missing DTOs, dependency versions, event names, data or successful test results. Follow source-of-truth/conflict protocol in AGENTS.md.

## Task prompt
Implement production Dockerfiles/nonroot where supported, Compose/proxy config, CI/CD immutable digests, protected env approvals and deploy/rollback/backup/restore scripts with dry-run and env guard. Validate config, secrets placeholders, production flags reject dev seeds/auth bypass/fake scanner. Prepare owner-facing DNS/TLS/firewall/host steps and actual prerequisites. Obtain explicit owner authorization before any staging provisioning/deployment; if not granted, build locally and provide runbook but mark staging gate blocked. With authorized staging, run migration, health, smoke, alerts, encrypted offsite backup/restore rehearsal, rollback and UAT; record evidence. Never deploy to live prod without separate explicit approval including target/digest. No actual cost-incurring provisioning, DNS change, public listing or live credential use by assumption. Pilot only after support/privacy/policies/provider eligibility and owner go/no-go.

## Exit gate
T20–T22, including a repeat of T21 on authorized staging and T22 staging restore/rollback, RPO/RTO elapsed, health and smoke, TLS/private network, approved policies, verified providers and launch owner signoff. Record dry-run vs executed clearly. If only local run, gate BLOCKED for actual launch. After pilot release record digests and migration version; P11/P12 optional and not automatic.

## Deliverables and handoff
- Implement only the named phase scope. Update applicable docs and approved ADR/contract/schema/client artifacts consistently.
- Run targeted and mandatory baseline checks from actual command manifest. Record each executed command, exit status, counts and artifact path; unrun checks explicitly NOT RUN. Do not advance around a blocker.
- Update tracking/TRACEABILITY.md with requirement status and actual test locations; tracking/STATUS.md with phase, actual revision/diff, evidence, risks and remaining work. Mark READY_FOR_REVIEW only if gate truly met; else BLOCKED/IN_PROGRESS.
- Present concise result and list of owner decisions/open risks. Do not self-approve. Stop here; no automatic deployment or optional phase.
