# Delivery plan / phase gates

All phases depend on the previous phase's approved gate. A phase is not a sprint duration guarantee. A single developer can run each in several small Codex sessions; target MVP work approximately 12–22 part-time weeks, depending on availability, testing and user research. Do not schedule live launch based on a date alone.

| Phase | Role lead | Dependency | Deliverable / gate | Indicative effort |
|---|---|---|---|---|
| [P00](prompts/P00-kickoff.md) | Architect / product owner | none | Repository inspection; owner-approved decisions, versions, unresolved gates | 1–2 days |
| [P01](prompts/P01-foundation.md) | Platform engineer | P00 | Monorepo, local DB, contracts tooling, CI skeleton, deterministic health smoke | 2–4 days |
| [P02](prompts/P02-design.md) | Product designer / frontend | P01 | Design system, route shells, fixtures in isolated UI tests, responsive/a11y review | 3–6 days |
| [P03](prompts/P03-identity.md) | Security / full stack | P02 | Real auth, role and verification flows, private file access, admin queue | 4–7 days |
| [P04](prompts/P04-catalog.md) | Full stack / geospatial | P03 | Provider offerings, areas, prices, public discovery and search | 3–6 days |
| [P05](prompts/P05-booking.md) | Domain engineer | P04 | Direct booking, job request, quotes, authoritative transitions and no overlap | 5–10 days |
| [P06](prompts/P06-communication.md) | Full stack / reliability | P05 | Authorized conversation, notifications, outbox and retry | 3–6 days |
| [P07](prompts/P07-payment.md) | Payments engineer | P06 | Cash due and void records, reconciliation, authorized reads and guards | 3–6 days |
| [P08](prompts/P08-trust.md) | Trust & safety / full stack | P07 | Completion, cash report and acknowledgment, disputes and holds, review and moderation | 4–7 days |
| [P09](prompts/P09-quality.md) | QA lead / security reviewer | P08 | Regression, concurrency, accessibility, performance, security and launch defects resolved | 4–8 days |
| [P10](prompts/P10-deployment.md) | DevOps / SRE | P09 | Staging deploy/restore rehearsal, UAT, explicit production approval, pilot | 3–6 days |
| [P11](prompts/P11-online-payments.md) | Payments architect | P10 + PSP/business approval | Optional gated online PSP, webhooks, refunds, settlement reconciliation | separate |
| [P12](prompts/P12-mobile-growth.md) | Mobile engineer / growth PM | P10 + owner scope approval | Optional native app and growth features; no prerequisite for MVP | separate |

## Gates
For every phase: affected requirements have evidence in tracking/TRACEABILITY.md; all mandatory tests pass; no secrets or personal data in repo; docs/contract agree; no hidden regressions; diff reviewed. Record approval in tracking/STATUS.md. If hardware, integrations or accounts are unavailable, mark the exact check NOT RUN/BLOCKED. Do not advance to dependent phases. Live provider/PSP account tasks require owner action; build local functionality with disabled adapters, but do not claim an incomplete external gate is complete.

## Branch strategy
Main protected; feature branch per phase or requirement. Review before merging. Never force-push or overwrite user modifications. Commit message e.g. feat(booking): enforce non-overlap for confirmed slots. Use one clean baseline tag after pilot launch. Each phase may be split into small commits; no sweeping reformats.

## Product release scope
- Pilot: P00–P10, residential services, one operating region, responsive web, in-platform contact, quotes, cash paid directly to provider, admin manual verification. No online fees collected from users or providers until monetization is approved.
- Public general availability: pilot metrics, ops capacity, policy/legal/privacy review, verified providers, tested restore, support process and owner approval.
- Growth: optional online payment and native app only as separate increments. P12 does not require P11 unless native online checkout is included.
