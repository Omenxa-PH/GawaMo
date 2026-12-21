# System and engineering architecture

## Topology (pilot)
```mermaid
flowchart LR
  V[Mobile and desktop browsers] -->|HTTPS| N[Reverse proxy]
  N -->|/| W[Next.js web]
  N -->|/api/v1| A[Spring Boot modular monolith]
  W -->|server-side internal HTTP| A
  A --> P[(PostgreSQL + PostGIS)]
  A --> O[Private S3-compatible object storage]
  A --> M[Transactional mail adapter]
  A --> B[DB outbox worker]
  B --> M
  A -. optional measured cache .-> R[(Redis)]
  A -. gated future .-> PSP[Contracted payment provider]
```
Same origin for browser API requests. Next SSR forwards session cookie only to internal configured API with no caching for private responses. Next must not implement a second authentication database. Internal health/metrics not exposed publicly. Backend and database private network. Redis only if measured need or distributed rate limiter; persistent outbox uses PostgreSQL. No service discovery, gateway microservice, Kafka or Kubernetes in pilot.

## Repository target
```text
AGENTS.md, README.md, PLANS.md
docs/, prompts/, tracking/
apps/
  api/
    pom.xml, mvnw, .mvn/
    src/main/java/com/omnexa/gawamo/
      GawaMoApplication.java
      identity/, providers/, catalog/, booking/, messaging/,
      payments/, trust/, operations/
      shared/ (small value types, cross-cutting technical utilities)
    src/main/resources/db/migration/
    src/test/java/...
  web/
    app/ (route groups)
    src/features/{auth,marketplace,booking,provider,messaging,trust,admin}
    src/components/{ui,layout}
    src/lib/{api,auth,format,validation}
    src/styles/
    tests/
  mobile/ (P12 only)
packages/api-client/ (generated types + client primitives; no duplicated schemas)
contracts/openapi.yaml
infra/{compose,proxy,monitoring,scripts}
.github/workflows/
.env.example
```
Use one root pnpm workspace for web and generated packages; API independent Maven wrapper. The [root manifest](../README.md#command-manifest) lists build and verification commands. CI checks OpenAPI lint and generated TypeScript drift. P01 Compose covers the foundation services. P03 adds a [separate loopback Compose project](../infra/compose/identity.yaml) for RustFS and ClamAV, plus a private filesystem mailbox. Next rewrites same-origin API requests and renders dynamic shells without session data. The private browser client uses generated types and no-store requests.

Identity supplies actor checks and a narrow mail-token API. Providers own area lookup and decide whether a verifier has a submitted case for an asset. Operations own private objects, audit and command deduplication. Messaging owns publication and leased delivery. Shared interfaces invert dependencies without exposing repositories. No external storage or mail calls run inside business transactions.

## Ownership and dependency policy
Every domain module has api/ (public interfaces, DTOs/events exported to other modules), internal/domain, internal/application, internal/persistence and web adapter (or internal/web). No generic base service, shared entity, direct database joins across private models except explicitly approved read projection. Use plain Java domain rules and Spring transactions. Module API calls within same transaction permitted for required invariants. The [ArchUnit test](../apps/api/src/test/java/com/omnexa/gawamo/ModuleBoundariesTest.java) enforces dependency direction, public packages and acyclic modules.

| Module | Owns | Public interaction |
|---|---|---|
| identity | users, roles, sessions, tokens, addresses, privacy requests | actor reference, own address snapshot, eligibility |
| providers | profiles, applications, credential docs, service areas | approved active provider reference, areas; admin verification |
| catalog | categories, offerings, public media metadata | published listing snapshot, eligible provider/category lookup |
| booking | schedules, overrides, job requests, quotes, bookings, intervals, history | resource access/participants, state transition commands |
| messaging | conversations, messages, notifications, outbox delivery | event-driven notification, authorized participant checks via booking API |
| payments | cash records, later PSP records/refunds; no wallet | cash command status, participant via booking API |
| trust | reviews, disputes | booking completion eligibility, moderation |
| operations | admin audit and support-oriented read projections | append audited action in transaction; read cross-module through APIs |

Use directed dependencies: identity and operations audit primitives independent; providers→identity; catalog→providers; booking→identity/providers/catalog; messaging/payments/trust→booking + identity; public catalog review summary via separate read orchestration/projection, never catalog→trust→booking→catalog cycle. Booking does not depend on trust/payments/messaging. Disputes block actions involving cash and review moderation via trust-side checks orchestrated in a thin application boundary (or write a booking hold flag from trust through booking API); canonical booking hold flag disputes prevents completion and cash confirmation; no module cycle. Audit utility accepts actor/target IDs and does not query domains. Shared module may contain Clock, money, identifiers and errors, never business logic.

P07 cash delivery calls the payments reconciliation API from messaging; payments reads and locks only through the booking API. Cash application is tracked separately from notification delivery on the same outbox event. Neither booking nor messaging accesses a payments repository directly.

P08 composes the trust and payments public ports in the application root. A cash dispute locks booking and cash before trust opens the case and requests a hold from the booking API; all writes commit or roll back together. Booking-only disputes and support resolution lock booking before case and never write cash. Support case access and decisions are audited without copying case details into the audit log.

## Patterns
- REST contract /api/v1, DTO records validated, problem errors, cursor pages. Contract-first review of each vertical slice; update OpenAPI and generated types before controller/client; see docs/08-api.md.
- Transaction service per command. DB constraints protect unique/exclusion overlaps; use optimistic version and row locking where multi-object state changes. No external HTTP call inside business transaction.
- Durable outbox event in same DB transaction as domain state; worker claims batch with lock SKIP LOCKED, bounded exponential backoff, dead-letter status, operational replay only authorized/audited. At-least-once consumers dedup by event key; no "exactly once" promise. Messaging calls the providers' narrow applicant-ID API for application notices, never its repositories or evidence API.
- Producers append through a narrow transactional publication interface. Messaging owns outbox persistence and producer modules depend on the interface without a dependency on messaging internals. P03 establishes durable verification/reset mail and keeps raw tokens out of generic events. P05 appends booking events. P06 completes delivery retries, deduplication and dead letters.
- Cron/worker for pending booking/quote expiry, verification reminder, retry, privacy retention jobs; safe repeated execution and injected Clock.
- Search: area IDs, category, normalized text and public listings, indexed ILIKE/trigram only if approved; no exact home coordinates. PostGIS ready for optional provider service-area geometries later. Do not silently use location APIs.
- Photos: server-controlled private objects, authorization + scan, safe derivatives; public only consented offering/profile images after publication. No client-uploaded endpoint determines public ACL.
- Browser messaging via poll every ~10–20s while active and visibility/backoff controls; cursor retrieval and no background polling after logout. Optional WebSocket later with auth/visibility review.
- Secrets, errors, privacy, payments per docs/09-security.md and docs/10-payments.md.

## NFR starting targets (not measured)
Single region pilot, up to 100 concurrent virtual users as initial staging load test. Target p95 <500ms for core cached/indexed browse/read requests and <1s for booking command excluding external network; error rate <1% excluding expected validation/auth conflicts. Set actual dataset/network and review in P09. Page LCP target <=2.5s at agreed throttling; a11y AA. RPO 24h backup minimum, RTO 4h target; owner must approve or upgrade backup design. Single server is not HA; disk/cpu capacity based on staging load. 
