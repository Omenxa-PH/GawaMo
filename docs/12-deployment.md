# Deployment, operations and launch

## Environments and topology
| Environment | Topology / data | Integrations |
|---|---|---|
| local | Docker Compose, synthetic PG/PostGIS, Next same-origin rewrite, RustFS, ClamAV and private local mailbox | local keys only, no real PII |
| CI | ephemeral DB via container tests, isolated synthetic data | stub official adapters; no production network |
| staging | separate VPS/project/network/DB/bucket/domain and mail/test keys; TLS, private services | real test mail/upload scanner; PSP sandbox P11 only |
| production | dedicated persistent VPS or managed components; proxy on 443/80; immutable images, private api/web/db; offsite encrypted backups | reviewed live mail/storage; online payment flag false until gated |

Proposed entry pilot VPS 2–4 vCPU/4–8 GB RAM plus persistent disk, adjust from load/DB/storage metrics; no cost or availability guarantee. Separate staging from prod. Use supported Ubuntu LTS or managed platform, patch OS and container images. Only proxy binds public ports; DB/cache/admin health private. SSH key auth/firewall/rate limit, least privilege, TLS renewal test. Never provision or alter real infrastructure without authorization.
Domain candidate gawamo.omnexaph.com, staging candidate staging-gawamo.omnexaph.com (validate DNS/cert; not created). Proxy routes /api/v1 to API, / to web; disable exposed DB, private storage. Request body/timeout/rate rules by route, trusted forwarding only.
 
## Environment contract

P01 binds the database, migration, environment, public origin, cookie and online-payment settings. Use the [local template](../.env.example) and [startup instructions](../README.md#first-run). The internal SSR URL is reserved for the first server-side call. Add the remaining feature settings when their adapters exist.
| Env | Purpose |
|---|---|
| APP_ENV | local/test/staging/prod |
| APP_PUBLIC_BASE_URL | allowlisted origin HTTPS staging/prod |
| APP_DB_URL, APP_DB_USER, APP_DB_PASSWORD | Server-only PostgreSQL URL and runtime login |
| APP_MIGRATION_USER, APP_MIGRATION_PASSWORD | Separate Flyway role and password on the same database |
| POSTGRES_PASSWORD | Local Compose database bootstrap only |
| APP_INTERNAL_API_URL | Next SSR internal backend URL; server only |
| APP_SESSION_COOKIE_SECURE | true staging/prod; startup reject false in prod |
| APP_MAIL_FROM, APP_MAIL_HOST, APP_MAIL_PORT, APP_MAIL_USER, APP_MAIL_PASSWORD | server only, sandbox local |
| APP_STORAGE_ENDPOINT, APP_STORAGE_BUCKET, APP_STORAGE_ACCESS_KEY, APP_STORAGE_SECRET_KEY | server only, private |
| APP_SCAN_ENABLED | Future deployment setting. No P03 bypass flag or production storage adapter exists. |
| APP_MAIL_KEY, APP_MFA_KEY | Separate 32-byte Base64 keys for authenticated encryption, generated locally outside the checkout |
| APP_OBJECT_USER, APP_OBJECT_PASSWORD | Local object store credentials from the same protected directory |
| APP_LOCAL_MAIL_DIR | Private local mailbox. Delivery accepts local mode only. |
| APP_OBJECT_PORT, APP_SCAN_PORT | Loopback RustFS and ClamAV defaults 59000 and 53310, overridden for isolated tests |
| APP_BOOKING_TTL_MINUTES, APP_QUOTE_TTL_MINUTES, APP_REQUEST_TTL_MINUTES, APP_LEAD_MINUTES, APP_HORIZON_DAYS | validated policy defaults 1440/1440/4320/120/30 |
| APP_ONLINE_PAYMENTS_ENABLED | false for the pilot, reject activation before P11 approval |
| APP_OUTBOX_ENABLED, APP_LOG_LEVEL | worker controls; no debug in prod |
| APP_PSP_SECRET, APP_PSP_WEBHOOK_SECRET (P11) | optional, server only, validated only when gated enabled |

The [P03 launch blockers](P03-identity.md#launch-blockers) apply even after local checks pass. No credentials in .env.example; sample names/placeholders. Use actual property binding and startup validation, no fallback default admin password. Environment differences config only, same tested image digest. Production profile must reject synthetic seeds, mail catcher, bypass auth, fake scanner or online PSP adapter. Keep client-public values only explicitly safe.

## CI/CD design (GitHub Actions)
PR pipeline: checkout/pinned actions, setup approved runtimes/cache lockfiles → backend verify + Testcontainers → OpenAPI lint/generated types drift → frontend lint/typecheck/unit/a11y → build web/API → E2E with synthetic compose → scan deps/images/secrets/SBOM → upload sanitized logs and screenshot artifacts. Required checks + branch protection. Avoid exposing secrets to untrusted fork PRs; minimize workflow token permissions; pin action versions/SHAs after validation.
Main release pipeline after reviewed merge: build immutable images once with Git SHA tag, scan, push to approved registry (e.g. GHCR), record digests and migration range → deploy staging with restricted credentials → run migrations once using migration role → health/readiness → smoke + UAT → manual environment approval for prod. No arbitrary shell SSH with unchecked interpolation or deploy on every push. Use checked-in scripts with dry run, explicit environment, image digest and redacted output; secrets from protected env/secret manager.

## Staging runbook / production gate
1. Confirm approved ADRs, release SHA, target env, credentials owner provided securely, DNS/TLS, firewall, sufficient disk/memory and healthy current services.
2. Verify latest encrypted backup/restore evidence, migration compatibility and rollback plan. Back up DB plus object metadata/files before changes. Do not run destructive migration without approval.
3. Pull exact image digests; run one migration job (Flyway) and validate. Apply Compose stack; wait readiness with timeout. API liveness only process, readiness database/critical dependencies (not public). Inspect redacted logs, feature flags and private storage ACL.
4. Smoke public browse, synthetic customer→provider booking on staging; verify outbox, mail, scan, auth, cash flag and admin access. No synthetic bookings/customer creation in prod without explicit purpose and approval.
5. Rollback on failed health, migration, auth, booking conflict or error threshold: stop new deploy, restore prior compatible app image, preserve changed data and diagnose. If DB schema incompatible, do not blindly revert; forward fix or owner-approved tested restore after understanding data-loss window. Disable public write/maintenance mode if necessary.
6. Record release digest, migration version, health results, smoke evidence, operator/date, rollback target, support contact. Owner authorizes production deploy and actual domain/public launch separately.

## Observability and ops
Structured JSON logs: correlation/request ID, route/status, time, actor/aggregate IDs only if necessary, redacted errors; retention approved. Metrics: HTTP p50/p95/error rate, DB connection/locks/query latency, disk/memory, outbox pending/dead/oldest, booking conflict and acceptance count, mail failure, upload scan errors, uptime, backup age. Secure internal metrics/access. Alerts starting values: >1% unexpected 5xx over 5m with minimum volume, outbox oldest >5m, dead letters >0, disk >80%, backup age >26h, certificate expiry threshold, DB unhealthy. Tune by real traffic. Avoid PII in alert content.
Backups: daily encrypted PostgreSQL backups plus private object store backup/versioning to independent storage. Confirm the proposed 30-day retention with the owner before real data. Test restore on staging monthly and before launch. Verify checksums, migrations and sample sanitized record/file integrity. Record RPO actual backup age and RTO elapsed. Test failure recovery and restore in staging only. Rotate secrets with rollback; admin recovery/emergency access documented and audited.
Runbooks: incident, notification retry (dead letter authorized), backup/restore, account disable, provider suspension, payment disputes, privacy requests, DNS/cert expiry, escalation contact. Document actual commands from implemented infra, not guesses.

### P06 notification recovery

- Start with `messaging.outbox`: inspect event ID/type, status, attempt count, lease expiry and `last_error_code`. Compare `messaging.delivery_receipts` by event/channel/recipient ID. Do not export payload bodies, mail files, addresses or credentials into an incident record.
- Claims expire after 60 seconds. A new claim increments the version; an expired or stale worker cannot acknowledge it. Transient failure schedules exponential retry. The sixth failed attempt makes the event `DEAD`. An in-app notice may already be available when local mail fails. Check the per-channel receipt before treating delivery as missing.
- For local capture failures, verify local mode, a private `APP_LOCAL_MAIL_DIR`, permissions and disk capacity. `APP_OUTBOX_ENABLED=false` pauses scheduled notification processing, not the identity-mail worker. The catcher has no production relay or marketing transport. Never send local captures to recipients.
- Replay only with explicit operator authorization and an incident/audit record. After correcting the cause, use privileged, reviewed maintenance to move only the selected `DEAD` notice event back to `PENDING`, clear its lease and error, reset the retry budget, make it due now and increment its version in the same transaction. Preserve event IDs, inbox rows, `SENT` receipts and existing captures. Do not replay identity verification/reset events by this procedure. Verify the reprocessed event and per-channel receipts; document the outcome without copying user content.

## Launch checklist (go/no-go)
- Owner approves name/domain, target categories/credential policy, terms/privacy/PIA, cancellation/disputes, provider/customer support and fee disclosures; no regulatory/legal claim without review.
- Pilot participants real opted-in verified providers, no fake reviews/prices, legitimate listings. Support/admin staff and tested access control/MFA.
- R01–R14 pass, T01–T22 + T25/T26 evidence; critical defects zero, acknowledged noncritical exceptions documented; performance, a11y and redaction review.
- Staging release validated, HTTPS, private DB/files, secrets scan, backup/restore and alerts tested, no online payment enabled.
- Owner gives explicit release authorization, pilot limited area and feedback plan, rollback owner on call. P11/P12 not required for pilot.
