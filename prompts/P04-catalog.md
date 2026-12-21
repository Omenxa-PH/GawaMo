# P04 — Catalog

**Role:** Senior Marketplace Backend Engineer, Geospatial Engineer and Frontend Developer.

**Dependency:** Complete and owner-approve [P03-identity](./P03-identity.md).

**Requirements:** R01,R04 public catalog.

## Mandatory context (read before work)
- [AGENTS.md](../AGENTS.md), [PLANS.md](../PLANS.md)
- [tracking/STATUS.md](../tracking/STATUS.md), [tracking/TRACEABILITY.md](../tracking/TRACEABILITY.md)
- [docs/01-product.md](../docs/01-product.md)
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
Implement approved active areas/categories and category admin management, provider service areas, fixed/quote offering CRUD + safe publication, approved image derivative. Implement public listing/search/discovery filters and provider profile, indexed stable pagination, exclude suspended/unapproved/inactive listings. PostGIS extension already available but use area IDs; do not add unapproved live geocoder or exact tracking. Add public home/search/service detail/provider detail, provider offering/profile routes and admin categories; use real data or intentional empty states, no fabricated ratings. Prepare review summary projection behind API; count=0 with null average until real reviews. Do not implement booking yet. Contract fields and price modes aligned with schema.

## Exit gate
T01/T04/T16: hidden listing cannot be fetched by direct ID, area/category/quote/fixed filters and paging stable, invalid price/duration and pending provider rejected; current UI screenshot review; actual query/index check; fresh/upgrade migration and CI. R04 schedule remains P05.

## Deliverables and handoff
- Implement only the named phase scope. Update applicable docs and approved ADR/contract/schema/client artifacts consistently.
- Run targeted and mandatory baseline checks from actual command manifest. Record each executed command, exit status, counts and artifact path; unrun checks explicitly NOT RUN. Do not advance around a blocker.
- Update tracking/TRACEABILITY.md with requirement status and actual test locations; tracking/STATUS.md with phase, actual revision/diff, evidence, risks and remaining work. Mark READY_FOR_REVIEW only if gate truly met; else BLOCKED/IN_PROGRESS.
- Present concise result and list of owner decisions/open risks. Do not self-approve. After explicit owner approval, next phase: [P05-booking](./P05-booking.md).
