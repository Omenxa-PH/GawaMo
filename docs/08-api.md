# REST API contract (canonical baseline)

## Executable surface through P09

[OpenAPI 3.1.1](../contracts/openapi.yaml) version 0.9.0 and the [generated client](../packages/api-client/index.d.ts) define 105 operations including communication, completion, cash, reviews, disputes, the local/test privacy workflow and [redacted audit search](#redacted-audit-search). The private management listener serves liveness and database readiness. The API generates a UUID in `X-Request-ID` for each request. Missing routes return the problem format below with the same ID and a `urn:uuid:` instance. Caller-supplied IDs, query values and exception details stay out of the problem body.

Base /api/v1, UTF-8 JSON except upload stream. For each phase, write/update executable contracts/openapi.yaml with exact schemas, examples, auth and errors for that phase; generate client; lint and test. Do not expose a route from later phase until implemented. Routes below are relative to base. Clients do not construct IDs, statuses, currency, ownership or totals.

## Conventions
- IDs UUID strings, timestamps ISO-8601 UTC, date YYYY-MM-DD, local time HH:mm, enum strings uppercase. Money integer centavos, currency PHP. No floats. Fixed offerings and quotes are capped at 10,000,000 centavos (₱100,000). Limits include 2,000 characters for descriptions and messages, 100 for titles and search, 80 for display names, 500 for reasons and 1,000 for review comments. Reject malformed/unexpected write fields; validate lengths/ranges.
- GET single returns resource object, list {items:[],nextCursor:string|null}; default limit 20 max 50. Sort stable by createdAt DESC/id DESC unless search name sort documented. Cursor opaque, reject invalid cursor. Filter allowlist, never raw query.
- Create returns 201 resource, command 200 resource (204 if explicitly marked), errors application/problem+json {type,title,status,code,detail,instance,requestId,fieldErrors?:[{field,code,message}]}. Do not leak stack, private object existence, raw DB/PSP details.
- 400 INVALID_INPUT / INVALID_CURSOR; 401 AUTH_REQUIRED; 403 FORBIDDEN / EMAIL_NOT_VERIFIED / CSRF_INVALID; 404 NOT_FOUND (including objects not visible to actor); 409 STALE_VERSION / INVALID_TRANSITION / SLOT_UNAVAILABLE / REQUEST_ALREADY_BOOKED / QUOTE_EXPIRED / IDEMPOTENCY_CONFLICT / DUPLICATE_REVIEW; 413 FILE_TOO_LARGE; 415 UNSUPPORTED_MEDIA; 429 RATE_LIMITED (Retry-After); 503 DEPENDENCY_UNAVAILABLE. Map expected unique/exclusion constraint violations to stable errors.
- Web cookie session on same origin; CSRF header X-CSRF-Token for all authenticated mutations, pre-auth origin check + CSRF bootstrap for login/register/reset/verify. GET /auth/csrf returns token bound to anonymous or authenticated session, private/no-store. Mutations require JSON except upload.
- Idempotency-Key required for marked * commands; UUID per intentional action, reused on retry; scope actor+route+key; request hash compare, resource reference and safe response status stored transactionally (not whole private body). Same key same payload yields same authorized result; different payload 409. TTL proposed 24h; DB uniqueness on business entities remains beyond TTL. Concurrent same key waits or returns retryable conflict. Redo auth on replay. Mutable updates send expectedVersion integer; stale 409 and refetch. IDs for actors taken from session. Every route with ID checks role, ownership, state.
- P=public; U=verified active user; C=customer; V=provider owner (approved where action requires); E=eligible verified provider; AV=admin verifier; AO=ops; AS=support; AA=auditor. ALL admin require MFA. Participant means assigned customer/provider, or allowed scoped support action. Read operations only return allowed fields.

## Core DTO shapes
Notation: ? optional; [] array. All response fields mapped explicitly; internal entities never serialized.
- Actor {id,email,displayName,status,roles[],emailVerified,version}; session cookie only, no password/hash/tokens.
- Area {id,slug,label,municipality,province}; Category {id,slug,label,description?}; Address {id,areaId,label,line1,line2?,postalCode?,version}; exact address private.
- PublicProvider {id,slug,publicName,bio,profileImageUrl?,verified,areaIds[],reviewCount,averageRating}; average is null if count is zero. OwnerProvider adds status, version and profileImageConsent. The application is a separate resource.
- Offering {id,provider:PublicProvider (summary id/name/image/verified),categoryId,title,description,priceMode,fixedPriceCentavos,durationMinutes,imageUrl?,areaIds[],status?,imageAssetId?,imageConsent? (owner only),version (public safe revision)}. Price and duration are nullable as determined by the mode.
- Slot {startAt,endAt}; Schedule {version,weekly:[{dayOfWeek,startLocal,endLocal}],overrides:[{localDate,closed,intervals:[{startLocal,endLocal}]}]}.
- JobRequest {id,categoryId,areaId,description,windowStart,windowEnd,status,expiresAt,createdAt,version,allowedActions[],quoteCount? (customer),acceptedQuoteId? (customer),address? (customer only)}.
- Quote {id,requestId,provider:PublicProvider(summary),offeringId,amountCentavos,currency,scope,startAt,endAt,status,expiresAt,version,allowedActions[]}.
- Booking {id,status,initiatedVia,providerId,providerName,customerDisplayName,categoryId,offeringId?,requestId?,quoteId?,serviceTitle,scope,priceCentavos,currency,areaId,address? (customer; assigned provider from confirmed through completed, not declined/expired/cancelled; support scoped case),startAt,endAt,expiresAt?,note? (same visibility as address),holdFlag,version,allowedActions[],history:[{fromStatus?,toStatus,occurredAt,reason?}]}.
- Application {id,providerId,status,documents:[{id,assetId,documentType,expiresOn,reviewStatus}],submittedAt?,reason?,version}; no storage key; admin retrieval audited.
- Asset {id,scanStatus,mediaType,byteSize}; private file via authorized GET, never raw storage key. Public URL only for approved derivative.
- Conversation {id,bookingId?,requestId?,providerId,counterpartyDisplayName,lastMessageAt?,unreadCount,readOnly}; Message {id,conversationId,senderDisplayName,senderId,body,createdAt,clientMessageId}; Notification {id,type,resourceType,resourceId,createdAt,readAt?}.
- CashRecord {bookingId,expectedCentavos,reportedCentavos?,currency,status,reportedAt?,confirmedAt?,version}. `bookingId` identifies the one record for that booking. Omit unset optional fields.
- Review {id,providerId,reviewerDisplayName,rating,comment?,createdAt}; no moderation metadata. AdminReview adds {visibility,moderationReason?,version} and is returned only by the MFA-verified `ADMIN_SUPPORT` moderation endpoints.
- Dispute {id,bookingId,reason,details,status,createdAt,resolution?,version}; only participants+scoped admin.
- Standard change commands contain expectedVersion and reason where required; client mutation never supplies target status directly.

## Auth / account / assets (P03)

Send the configured Origin and get a fresh csrfToken before a write, including pre-auth, empty commands and DELETE. Send JSON content type even for empty commands. The `GAWAMO_SESSION` cookie is HttpOnly and rotates on login and MFA. Unverified or pending staff can inspect their own Actor and log out. They cannot use private operational endpoints. An actor's role list alone provides no proof of elevation. Email links carry a fragment, consumed by an explicit POST. Local test consents use `local-v1`.

Privacy kinds are ACCESS, CORRECTION, DELETION and DEACTIVATION. Create and list return receipts with only id and status. See [staff processing](#privacy-operations-p09). Asset creation returns 201 with a scan result. Only CLEAN permits access and attachment. A scanner failure leaves PENDING. Verification files are available as private downloads to the owner or an eligible verifier while submitted. Status checks follow the same scope. See [P03 limits](P03-identity.md#security-and-operating-limits).

| Method path | Actor | Input → result |
|---|---|---|
| GET /auth/csrf | P | → {csrfToken} |
| POST /auth/register | P | {email,password,displayName,termsVersion,privacyNoticeVersion} → 202 {message} generic; verify email |
| POST /auth/verify-email | P | {token} → 204 |
| POST /auth/resend-verification | P | {email} → 202 generic |
| POST /auth/login | P | {email,password} → Actor + session cookie; unverified actor limited to verification/logout |
| POST /auth/logout | signed in | → 204 revoke session |
| POST /auth/forgot-password | P | {email} → 202 generic |
| POST /auth/reset-password | P | {token,newPassword} → 204 revoke existing sessions |
| POST /auth/admin-mfa/challenge | admin pending MFA | → {challengeId}; challenge for the enrolled authenticator app |
| POST /auth/admin-mfa/verify | admin pending MFA | {challengeId,code} → Actor; verify the TOTP code and rotate session on elevation |
| GET /me | signed in | Actor |
| PATCH /me | U | {displayName,expectedVersion} → Actor |
| GET /me/addresses | C | page Address |
| POST /me/addresses | C | {areaId,label,line1,line2?,postalCode?} → Address |
| PATCH /me/addresses/{id} | C | address fields + expectedVersion → Address |
| DELETE /me/addresses/{id} | C | expectedVersion query → 204; snapshots preserved per retention |
| POST /me/privacy-requests * | U | {kind,description?} → {id,status} |
| GET /me/privacy-requests | U | page own privacy requests |
| POST /assets | C | multipart file,purpose (PROFILE, OFFERING or VERIFICATION) → Asset, subject to quotas |
| GET /assets/{id} | authorized | safe clean file stream or short-lived access; audit verification read |
| GET /assets/{id}/status | authorized | Asset |
| DELETE /assets/{id} | owner if unused | → 204; reference/retention checks |

## Provider onboarding & public reference (P03/P04)

In P03 a draft has zero or one document. Submit requires exactly one valid document. Approval requires a decision of ACCEPTED on that document. Rejection also requires a document decision. The admin provider detail page resolves the authorized queue item. Owner profile photos use authenticated file paths. Public viewers can only receive consented derivatives through the eligible catalog resource. Unconsented photos remain private.

| Method path | Actor | Input → result |
|---|---|---|
| GET /areas | P | active areas page |
| GET /categories | P | active categories page |
| POST /providers/me/profile | C | {publicName,bio,areaIds[]} → OwnerProvider; provider role granted |
| GET /providers/me/profile | V | OwnerProvider |
| PATCH /providers/me/profile | V | {publicName,bio,areaIds[],profileAssetId?,profileImageConsent?,expectedVersion} → OwnerProvider |
| POST /providers/me/applications | V | {documents:[{assetId,documentType:SYNTHETIC_ID,expiresOn}]} → Application DRAFT |
| GET /providers/me/applications | V | page Application |
| PATCH /providers/me/applications/{id} | V | {documents[],expectedVersion} → Application DRAFT only |
| POST /providers/me/applications/{id}/submit * | V | {expectedVersion} → Application |
| GET /admin/verifications | AV | ?status,cursor,limit → page Application summary |
| GET /admin/verifications/{id} | AV | Application |
| POST /admin/verifications/{id}/approve * | AV | {expectedVersion,reason,documentDecisions:[{documentId,decision}]} → Application |
| POST /admin/verifications/{id}/reject * | AV | same input, required reason → Application |
| GET /admin/providers | AO | ?status,cursor → page OwnerProvider |
| POST /admin/providers/{id}/suspend * | AO | {reason,expectedVersion} → OwnerProvider |
| POST /admin/providers/{id}/reinstate * | AO | {reason,expectedVersion} → OwnerProvider |
| POST /providers/me/offerings | V approved | {categoryId,title,description,priceMode,fixedPriceCentavos?,durationMinutes?,imageAssetId?,imageConsent?} → Offering DRAFT |
| GET /providers/me/offerings | V | page Offering |
| PATCH /providers/me/offerings/{id} | V approved | same editable fields + expectedVersion → Offering |
| DELETE /providers/me/offerings/{id} | V | expectedVersion query → 204 for own never-published draft |
| POST /providers/me/offerings/{id}/publish | V approved | {expectedVersion} → Offering |
| POST /providers/me/offerings/{id}/unpublish | V | {expectedVersion} → Offering |
| GET /offerings | P | ?areaId,categoryId,providerId,q,priceMode,cursor,limit → page Offering |
| GET /offerings/{id} | P | Offering |
| GET /providers/{id} | P | PublicProvider with up to 20 published offerings |
| GET /providers/{id}/image | P | JPEG derivative only while eligible and consented |
| GET /offerings/{id}/image | P | JPEG derivative only while the offering is visible and consented |
| GET /admin/categories | AO | all statuses page |
| POST /admin/categories | AO | {slug,label,description?,credentialRule?,active} → Category admin |
| PATCH /admin/categories/{id} | AO | {label,description?,credentialRule?,active,expectedVersion} → Category admin |

Public searches match normalized terms in the title and description. Keyset pages use creation time and UUID descending. Search validates the area, price mode, cursor and allowed parameters. Provider pages return the first 20 offerings. Use the provider filter for further pages. Ineligible or hidden resource and derivative IDs return 404. Catalog reads include no private IDs, addresses or identity evidence. The review projection returns `reviewCount: 0` and `averageRating: null` until P08.

Fixed offerings require a positive price and a positive duration in 15-minute increments. Quote-mode offerings have a null price and can omit duration. An offering edit replaces editable fields, so an absent image ID detaches the photo. A profile edit without photo fields preserves the existing photo and consent. Replacing the profile photo without consent clears consent. Public image responses use no-store and JPEG content. Staging and production keep the synthetic catalog closed. Provider scheduling belongs to P05.

## Scheduling, direct booking, quote (P05)

Schedules use ISO weekdays 1–7 and HH:mm local intervals. Each override replaces an entire Manila date. Both slot query dates are inclusive. Use UTC instants ending in Z for commands. In the example below the customer requests a start at 09:00 Manila. A direct request stays pending until explicit provider acceptance.

Booking summaries omit address, note, scope and history. Request addresses, counts and accepted quote IDs are customer-only. Actions are ACCEPT, DECLINE or CANCEL on bookings, CLOSE or SUBMIT_QUOTE on requests and WITHDRAW or ACCEPT on quotes. Commands recheck guards. Versions belong to the resource being changed. Quote submission does not change the request version. Slot conflicts return 409 SLOT_UNAVAILABLE, expired quotes return QUOTE_EXPIRED and a losing acceptance returns REQUEST_ALREADY_BOOKED. Other expired commands return INVALID_TRANSITION. Provider lists contain eligible open leads only. A participating provider can retrieve its own quote history after closure without reading private request details.

Example schedule replacement

```json
{"expectedVersion":0,"weekly":[{"dayOfWeek":1,"startLocal":"09:00","endLocal":"17:00"}],"overrides":[{"localDate":"2027-01-04","closed":true,"intervals":[]}]}
```

| Method path | Actor | Input → result |
|---|---|---|
| GET /providers/me/schedule | V approved | Schedule |
| PUT /providers/me/schedule | V approved | {weekly[],overrides[],expectedVersion} → Schedule (aggregate lock; no removal of existing reservation) |
| GET /offerings/{id}/slots | P | ?from=YYYY-MM-DD&to=YYYY-MM-DD (max 7 days) → {timeZone:"Asia/Manila",items:Slot[]} FIXED only |
| POST /bookings * | C | {offeringId,addressId,startAt,notes?,offerVersion} → Booking PENDING; version uses safe public offering revision number (expose version for published offering) |
| GET /bookings | C or V | ?as=customer/provider,status,cursor,limit → page own Booking summary |
| GET /bookings/{id} | participant | Booking |
| POST /bookings/{id}/accept * | assigned V | {expectedVersion} → CONFIRMED |
| POST /bookings/{id}/decline * | assigned V | {expectedVersion,reason} → DECLINED |
| POST /bookings/{id}/cancel * | permitted participant | {expectedVersion,reason} → CANCELLED |
| POST /bookings/{id}/start * | assigned V | {expectedVersion} → IN_PROGRESS; at or after startAt, no hold |
| POST /bookings/{id}/request-completion * | assigned V | {expectedVersion,note} → COMPLETION_REQUESTED; note 1–500 chars, no hold |
| POST /bookings/{id}/confirm-completion * | C owner | {expectedVersion} → COMPLETED; releases reservation, no hold |
| POST /job-requests * | C | {categoryId,addressId,description,windowStart,windowEnd} → JobRequest OPEN |
| GET /job-requests | C or E | ?as=customer/provider,status,categoryId,cursor → page scoped JobRequest |
| GET /job-requests/{id} | owner or E | JobRequest (provider view redacted) |
| POST /job-requests/{id}/close * | C | {expectedVersion,reason} → CLOSED |
| POST /job-requests/{id}/quotes * | E | {offeringId,amountCentavos,scope,startAt,endAt} → Quote SUBMITTED |
| GET /job-requests/{id}/quotes | C or E | page all customer or own provider |
| POST /quotes/{id}/withdraw * | V owner | {expectedVersion} → Quote |
| POST /quotes/{id}/accept * | C request owner | {expectedVersion,requestVersion} → Booking CONFIRMED |

## Messages / notifications (P06)
| Method path | Actor | Input → result |
|---|---|---|
| GET /conversations | U | ?cursor,limit → page of own conversations |
| POST /conversations * | authorized participant | exactly {bookingId} or {requestId,providerId} → 201 Conversation; unique per scope |
| GET /conversations/{id} | participant | Conversation, including unread count, read-only state and previous quote conversation if present |
| GET /conversations/{id}/messages | participant | ?cursor,limit,afterId → page of ChatMessage; history newest first, polling oldest first; cursor and afterId are mutually exclusive |
| POST /conversations/{id}/messages * | participant with a writable thread | {body,clientMessageId} → 201 ChatMessage; a changed body with the same ID is 409 |
| POST /conversations/{id}/read | participant | {lastReadMessageId} → 204 |
| PUT /conversations/{id}/block | participant | {blocked} → Conversation; changes only the actor's flag for the pair |
| POST /conversations/{id}/reports * | participant | {messageId,reason} for an incoming message → 201 receipt |
| GET /admin/message-reports | MFA-elevated ops | ?cursor,limit → report metadata only |
| PUT /admin/message-reports/{id}/assignment | MFA-elevated ops | {assigneeId} → 204; one active support assignee, audited |
| GET /admin/message-reports/{id} | MFA-elevated assigned support | Reported message and reason only, audited |
| GET /notifications | U | ?unread,cursor,limit → page |
| POST /notifications/{id}/read | owner | → 204 |

Notification destinations use `resourceType` and `resourceId`. `BOOKING` and `REQUEST` select customer pages; `PROVIDER_BOOKING` and `PROVIDER_REQUEST` select provider pages. `CONVERSATION` selects the private thread; `APPLICATION` selects the actor's application. Destinations follow the recipient's part in the event, not the account's roles. The destination still authorizes each read. See [OpenAPI](../contracts/openapi.yaml) for exact wire shapes and [ADR-020](02-decisions.md) for the approved policy.

## Cash, completion, reviews, disputes (P07/P08)
| Method path | Actor | Input → result |
|---|---|---|
| GET /bookings/{id}/cash | verified participant | CashRecord; `503 CASH_RECORD_PENDING` if due/void reconciliation is pending; `404` for nonparticipants and ineligible bookings |
| POST /bookings/{id}/cash/report * | assigned V | {expectedVersion,reportedCentavos} → CashRecord; `409 CASH_AMOUNT_MISMATCH` without a write, use the booking dispute route to request a hold while cash is due |
| POST /bookings/{id}/cash/confirm * | C owner | {expectedVersion} → CashRecord |
| POST /bookings/{id}/cash/dispute * | participant | {expectedVersion,reason,details} → Dispute, booking hold and CASH_DISPUTED atomically; requires CASH_REPORTED or CASH_CONFIRMED |
| POST /bookings/{id}/reviews * | C owner | {rating,comment?} → Review |
| GET /providers/{id}/reviews | P | page visible Review |
| POST /bookings/{id}/disputes * | participant | {reason,details} → Dispute and booking hold; does not change cash |
| GET /bookings/{id}/disputes | participant | page own-booking Dispute |
| GET /admin/disputes | AS | ?status,cursor → page Dispute |
| GET /admin/disputes/{id} | AS | {dispute,booking:{status,holdFlag}}; access audited |
| POST /admin/disputes/{id}/start-review | AS | {expectedVersion} → Dispute |
| POST /admin/disputes/{id}/resolve * | AS | {expectedVersion,resolution} → Dispute (clear hold only; no cash override) |
| GET /admin/reviews | AS | ?visibility,cursor → page AdminReview |
| POST /admin/reviews/{id}/hide | AS | {expectedVersion,reason} → AdminReview |
| POST /admin/reviews/{id}/restore | AS | {expectedVersion,reason} → AdminReview |
| GET /admin/audit | AA | ?action,targetId,from,to,cursor,limit → page redacted Audit |

P07 introduced `GET /api/v1/bookings/{id}/cash`. It never inserts, updates or repairs records on read. A cancellation before confirmation has no record. The client can retry the same GET when reconciliation is pending. P08 adds exact-centavo cash report and acknowledgment and participant/support disputes. Dispute `reason` and `resolution` are 1–500 characters; `details` is 1–2,000. Cash commands check the cash record's version, and support commands check the case version. Support cannot set a booking or cash status directly. P08 also implements completed-customer reviews, public aggregates and support moderation.

## Redacted audit search

ADR-025: elevated `ADMIN_AUDITOR` only. Optional exact `action`, `targetId` UUID, inclusive `from` and exclusive `to` UTC instants; require `from < to` when both are supplied. Newest `occurredAt`, then event `id`, descending. Opaque cursor; limit defaults to 20, range 1-50. Each item contains only `id`, `occurredAt`, `action`, `targetType`. Successful page reads append an audit event without filters. No export, actor, target ID, reason, request ID or metadata in the response. Private, no-store.

## Privacy operations (P09)

[ADR-023](02-decisions.md#p09-candidate-decisions): local/test synthetic records only, elevated ADMIN_PRIVACY, no self-cases. Queue and detail reads are audited. No export or erasure endpoint. Commands return metadata only, require CSRF, Origin, idempotency and expectedVersion. Refetch on stale conflict.

| Method path | Input and result |
|---|---|
| GET /admin/privacy-requests | cursor,limit; open and own in-review metadata (id,kind,status,createdAt,version) |
| POST /admin/privacy-requests/{id}/claim * | expectedVersion; atomically assign to caller |
| GET /admin/privacy-requests/{id} | assigned in-review case only; metadata plus optional description |
| POST /admin/privacy-requests/{id}/resolve * | expectedVersion, outcome, reason (1-500); HANDOFF for access/correction, PRESERVED for deletion, DEACTIVATED for guarded deactivation or REFUSED for any |

## Example direct booking (illustrative UUID placeholders; use valid UUID fixtures)
```json
{"offeringId":"11111111-1111-4111-8111-111111111111","addressId":"22222222-2222-4222-8222-222222222222","startAt":"2027-02-02T01:00:00Z","notes":"Indoor split unit","offerVersion":3}
```
Server derives duration, price and customer from fixed offering + session; 09:00 Manila. On acceptance collision:
```json
{"type":"about:blank","title":"Requested slot unavailable","status":409,"code":"SLOT_UNAVAILABLE","detail":"Choose another available time.","instance":"/api/v1/bookings/33333333-3333-4333-8333-333333333333/accept","requestId":"sample-request"}
```
UI retains inputs and suggests available times, never silently substitutes price/time.

## P11 optional (not current executable contract)
Only after approved PSP capabilities/ADR, define /bookings/{id}/checkout, /bookings/{id}/payment, /webhooks/{approvedPsp}, /admin/payments/.../refund with documented exact PSP events, auth/signature and mapping. Do not invent event names or SDK calls here. P12 native token endpoints require separate approved auth contract.
