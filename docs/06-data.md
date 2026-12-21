# Persistence specification (logical schema)

This document is the canonical schema design; P01 establishes Flyway, later phases create ordered additive SQL migrations. It is not executable SQL. Confirm naming/types/constraints in migration review. PostgreSQL UUID PK, timestamptz for instants, BIGINT centavos, DATE/TIME for local schedules, TEXT with CHECK or validated stable enum; all non-null unless explicitly optional (?). All tables include created_at; mutable aggregate roots also updated_at and version bigint default 0. FK deletion RESTRICT unless explicit child cascade; never cascade bookings, audit, cash, disputes or verification history. Use UUIDs created server-side; database uniqueness is authoritative.

## Module schemas (physical tables, representative columns; infer no additional business fields)
| Module / table | Fields beyond id/timestamps | Constraints / indexes |
|---|---|---|
| identity.users | email_normalized, password_hash, display_name, status (UNVERIFIED/ACTIVE/DISABLED), email_verified_at?, terms_version, privacy_notice_version | unique normalized email; never expose password; status idx |
| identity.user_roles | user_id, role (CUSTOMER/PROVIDER/ADMIN_* roles from domain) | composite unique(user_id,role); no self-admin |
| identity.sessions | user_id? (null for short-lived pre-auth session), token_hash, csrf_token_hash, expires_at, last_seen_at, revoked_at?, mfa_verified_at? | unique token_hash; expires/user idx; server stores hash only |
| identity.one_time_tokens | user_id, purpose (VERIFY_EMAIL/RESET_PASSWORD), token_hash, expires_at, consumed_at? | unique hash, purpose + expiry idx |
| identity.mail_delivery | id FK to one_time_tokens, ciphertext | one per token, AES-GCM with token ID as associated data, removed after use or expiry |
| identity.admin_factors | user_id, ciphertext, last_step | one encrypted TOTP seed per staff account, increasing replay counter |
| identity.mfa_challenges | session_id, expires_at, consumed_at? | unique outstanding challenge per session |
| identity.rate_limits | bucket, hits, expires_at | unique hashed scope and subject, atomic counters with expiry |
| identity.addresses | user_id, area_id, label, line1, line2?, postal_code?, latitude?, longitude? | index user; exact address private; coords optional paired/range-checked, not required MVP |
| identity.privacy_requests | user_id, kind (ACCESS/CORRECTION/DELETION/DEACTIVATION), description?, status (OPEN/IN_REVIEW/RESOLVED), resolved_at? | user/status idx; instructions/retention review |
| providers.areas | slug, label, municipality, province, active | unique slug; initial approved area seed only, no fake provider |
| providers.profiles | user_id, public_name, slug, bio, status (DRAFT/PENDING/APPROVED/REJECTED/SUSPENDED), approved_at?, profile_asset_id? | unique user/slug; status idx |
| providers.applications | provider_id, status (DRAFT/SUBMITTED/APPROVED/REJECTED), submitted_at?, reviewer_user_id?, reason?, decided_at? | one active draft/submitted per provider partial unique; history preserved |
| providers.verification_documents | application_id, document_type (P03 SYNTHETIC_ID), asset_id, expires_on, review_status (PENDING/ACCEPTED/REJECTED) | unique(application_id,asset_id); private |
| providers.service_areas | provider_id, area_id | composite unique; area/provider idx |
| operations.assets | owner_user_id, storage_key, media_type, byte_size, purpose (VERIFICATION/PROFILE/OFFERING/DISPUTE), scan_status (PENDING/CLEAN/REJECTED), visibility (PRIVATE/PUBLIC_DERIVATIVE), checksum, deleted_at? | unique storage_key; no unscanned asset served; access controls |
| operations.image_derivatives | asset_id, jpeg | 1 byte to 2 MiB per encoded copy, source ownership via asset; serve only via authorized catalog routes |
| catalog.categories | slug,label, description?, active, credential_rule? | unique slug, active-page index |
| catalog.offerings | provider_id,category_id,title,description,price_mode (FIXED/QUOTE),fixed_price_centavos?,duration_minutes?,status (DRAFT/PUBLISHED/UNPUBLISHED),image_asset_id?,image_consent | fixed 1–10,000,000 centavos with duration; QUOTE fixed null; durations positive multiples of 15; indexed public browse and search |
| booking.calendars | provider_id | unique(provider_id); aggregate lock/version row for schedule commands and booking confirmation |
| booking.weekly_availability | provider_id, day_of_week (1–7 ISO), start_local, end_local | start<end; validate no local overlap within day; intervals not overnight; split at midnight |
| booking.availability_overrides | provider_id, local_date, closed bool, intervals_json (array of local start/end) | unique(provider_id,local_date); replace whole day; closed implies empty intervals |
| booking.job_requests | customer_user_id,category_id,area_id,address_snapshot_json,description,window_start,window_end,status (OPEN/BOOKED/CLOSED/EXPIRED),expires_at,accepted_quote_id? | window_end>window_start; eligibility idx(area,category,status,expires_at); snapshot private |
| booking.quotes | request_id,provider_id,offering_id?,amount_centavos,start_at,end_at,scope,status (SUBMITTED/ACCEPTED/WITHDRAWN/REJECTED/EXPIRED),expires_at | positive amount, interval valid; partial unique(request_id,provider_id) where SUBMITTED; lock request to ensure unique acceptance, partial unique(request_id) where ACCEPTED |
| booking.bookings | customer_user_id,provider_id,offering_id?,request_id?,quote_id?,category_id,service_title_snapshot,price_centavos,currency (PHP),scope_snapshot,address_snapshot_json,area_id,start_at,end_at,status (see domain),expires_at?,note?,hold_flag bool default false, initiated_via (DIRECT/QUOTE) | positive price, valid interval, exactly DIRECT→offering or QUOTE→request+quote; unique request_id and quote_id when non-null; customer/provider time/status indexes |
| booking.reservations | booking_id,provider_id,start_at,end_at,active bool | unique booking_id; partial exclusion on provider_id + tstzrange(start_at,end_at,'[)') && when active; extension btree_gist |
| booking.booking_history | booking_id,from_status?,to_status,actor_user_id?,reason?,occurred_at | append only; booking/time idx |
| messaging.conversations | booking_id?,request_id?,customer_user_id,provider_id,provider_user_id,last_message_at? | one conversation per booking OR per request/provider pair; XOR and partial unique indexes; participants fixed |
| messaging.messages | conversation_id,sender_user_id,body,client_message_id | unique(conversation_id,sender_user_id,client_message_id); index(conversation_id,created_at,id); text only |
| messaging.conversation_reads | conversation_id,user_id,last_read_message_id | one monotonic pointer per reader and conversation; composite FK requires a message from that thread |
| messaging.contact_pairs | first_user_id,second_user_id,first_blocked,second_blocked | ordered pair key; locking serializes block/unblock and send |
| messaging.message_reports | conversation_id,reporter_user_id,message_id,reason,assignee_user_id? | one report per reporter/message; same-thread FK; evidence body stays in messages |
| messaging.notifications | user_id,type,resource_type,resource_id,read_at?,event_id | unique per recipient/event/type; event-time inbox and unread indexes; resource type preserves recipient perspective |
| messaging.outbox | event_id,event_type,aggregate_id,payload_json,attempts,next_attempt_at,lease_until?,status (PENDING/PROCESSING/SENT/DEAD),last_error_code?,cash_applied_at?,cash_retry_at? | unique event_id; separate notification and cash claim indexes; no raw sensitive payload |
| messaging.delivery_receipts | event_id,channel,recipient_ref,status,attempts | unique(event_id,channel,recipient_ref); `IN_APP` or `LOCAL_MAIL`, `QUEUED`/`SENT`/`FAILED`; no stored email or transport response |
| payments.cash_records | booking_id,expected_centavos,currency,version,reported_centavos?,status (CASH_DUE/CASH_REPORTED/CASH_CONFIRMED/CASH_DISPUTED/CASH_VOID),reported_by?,reported_at?,confirmed_by?,confirmed_at? | booking_id primary key; immutable expected price and PHP currency; report must equal agreed amount; P08 dispute is a separate command; no money movement |
| payments.cash_history | booking_id,version,status,actor_user_id?,occurred_at | append-only; primary key (booking_id,version); runtime cannot update or delete history |
| trust.reviews | booking_id,customer_user_id,provider_id,rating,comment?,visibility (VISIBLE/HIDDEN),moderation_reason?,version,created_at | V10: unique booking, check 1..5; visible provider pagination index; runtime can update only visibility, reason and version |
| trust.disputes | booking_id,opened_by,reason (1–500),details (1–2000),status (OPEN/IN_REVIEW/RESOLVED),assignee_user_id?,resolution? (1–500),resolved_at?,version | V9: partial unique booking for active dispute; indexed by booking or status with created_at,id; runtime cannot delete cases |
| operations.audit_log | actor_user_id?,action,target_type,target_id,reason?,request_id,metadata_redacted,occurred_at | append only; index(target_type,target_id,occurred_at); restrict access |
| operations.idempotency_keys | actor_user_id,route_scope,key_hash,request_hash,response_code?,response_reference?,expires_at | unique(actor,route_scope,key_hash); payload hash; expiry idx; no PII response blob |
| payments.payment_attempts (P11) | booking_id,psp,external_id?,amount_centavos,currency,status,idempotency_key_hash | unique(psp,external_id), unique idempotency; partial unique active attempt per booking |
| payments.webhook_inbox (P11) | psp,external_event_id,received_at,body_digest,event_type,status,attempts,next_attempt_at,encrypted_payload_ref? | unique(psp,external_event_id); bounded retention |
| payments.refunds (P11) | payment_attempt_id,external_id?,amount_centavos,status,reason,initiator_id | unique external ref; transaction cap cumulative refunds at captured amount |
| payments.settlement_records (P11) | payment_attempt_id,external_settlement_ref,amount_centavos,fee_centavos,status,reconciled_at? | unique external ref; no internal custody/wallet |

Use physical schemas per module. The [local bootstrap](../infra/compose/20-roles.sql) assigns the Flyway history schema `foundation` and trusted extension schema `extensions` to the migration role. The image administrator installs PostGIS. [V1](../apps/api/src/main/resources/db/migration/V1__foundation.sql) checks PostGIS and installs `btree_gist` with the migration role's database CREATE privilege. P01 granted runtime CONNECT and schema usage. [V2](../apps/api/src/main/resources/db/migration/V2__identity_and_verification.sql) adds P03 tables and scoped runtime grants. [V3](../apps/api/src/main/resources/db/migration/V3__revocation_and_integrity.sql) enforces revocation on disable, draft-only evidence insertion and column privileges. For areas FK, avoid cyclic domain dependency: location taxonomy is reference data accessed via a read-only shared area lookup, not a provider repository; owner providers module may manage it operationally. Assets owned by operations with narrow authorization APIs; provider/catalog use authorized asset refs. No cross-module direct repos.

## P03 persistence rules

The only seed is the [approved citywide area](02-decisions.md#p03-identity-decisions). The web role can insert customer and provider roles only, advance an MFA replay counter and append audit records. Enrollment uses a separate local privileged console. Final application decisions and their evidence are immutable. The active-application index serializes conflicting draft creation with profile locks. Disablement revokes sessions and tokens and discards pending delivery copies without deleting other records.

Outbox email payloads must equal `{"tokenId": aggregate_id}` in PostgreSQL. The generic worker has no need to persist raw tokens, email addresses or ciphertext there. Command replay stores a hash and authorized resource reference for 24 hours. Rate limit rows expire independently of rolled-back attempts.

## P04 persistence rules

[V4](../apps/api/src/main/resources/db/migration/V4__catalog.sql) adds catalog records without seeding categories or offers. The public catalog joins provider-owned views of active service areas and eligible profiles. Providers build those views using the identity-owned active-provider account view. These SQL interfaces expose the publishable fields and asset references needed to serve a derivative. They contain no private application or identity payload. Catalog never reads provider or identity tables directly. Removing a referenced image is denied under the asset lock. Derivative bytes are bounded and stored in operations for local/test use. Source files stay in private object storage.

B-tree indexes support category, mode, provider and keyset access. PostgreSQL GIN indexes normalized title and description terms for published offerings. The area filter uses the existing service-area index. Public scans apply eligibility at read time and use the same visibility predicate for listing, detail and offering images. Deactivation, expiration and suspension hide records without destroying them.

## P05 persistence rules

[V5](../apps/api/src/main/resources/db/migration/V5__booking.sql) stores booking-owned snapshots. Request and quote histories follow the append-only booking history model. Quote rows retain the offering title and provider display name at submission. Booking rows retain both participant display names. Catalog owns the eligible quote coverage view. The calendar version protects edits. Calendar locks serialize edits and confirmations, and PostgreSQL enforces non-overlap independently. Reservations retain the original half-open interval after cancellation. Reads never expire database rows.

## Data integrity
- Insert booking/reservation/history/outbox/idempotency in one transaction. Confirmation and quote acceptance take provider-level transaction lock (row lock on calendar aggregate or approved advisory key) plus exclusion constraint. Schedule edits use same lock and refuse removal of booked intervals. No database overlap relying only on pre-query. Unique request+quote ensures one accepted booking; concurrent loser receives 409. Do not reserve DIRECT pending; first confirmed wins.
- Reservation active for CONFIRMED, IN_PROGRESS, COMPLETION_REQUESTED; release on CANCELLED and COMPLETED. Past jobs cannot be newly booked (start > now), so release past interval OK. Terminal historical row remains.
- Snapshot price, scope, time, address; never mutate historical booking when offering/profile changes. Snapshot address visible to customer, assigned provider from confirmed through completed (not declined/expired/cancelled), support when necessary; apply approved retention. Store minimal address and guard access; encryption at rest, restricted exports.
- Currency always PHP; server calculates price centavos. No floats. Use safe JS integer constraints (validate positive bounded totals), server long. Display via Intl.NumberFormat('en-PH',{style:'currency',currency:'PHP'}).
- Use UUID stable tie-breaker keyset pagination, order created_at,id or approved search sort. No unbounded list. Indexes validated via EXPLAIN in staging.
- P08 public ratings derive from visible reviews only. Providers with no visible reviews project a count of zero and a null average.
- Use Flyway forward-only, Hibernate ddl-auto=validate, migration checksum unchanged after merge. Test migrate fresh DB and upgrade from previous release. Expand/contract for breaking schema changes. Back up before prod changes, rollback via compatible app or approved restore; no destructive auto-down scripts.
- Initial approved categories/areas are reference seeds, not providers; dev synthetic profiles/jobs separate profile/seed script, blocked in prod.
