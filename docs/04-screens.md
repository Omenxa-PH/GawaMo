# Screen, route and interaction contract

Next.js App Router; route groups may organize source but must not change public URL. Public pages crawlable without private payload; protected account pages no-store/noindex. No private IDs/PII in SEO metadata. Server rendering where useful; client components for interactivity. Auth redirect allowlisted relative path.

P03 loads private data only after a same-origin session check. Staff see the authenticator challenge before operational queues. Unauthorized roles get an access message with no queue data. The account page lists privacy request receipts. A pending deactivation request leaves the account active. [Local walkthrough](P03-identity.md)

| Route | User | Content / primary action | Special state |
|---|---|---|---|
| / | public | Location picker, service search, actual service categories/profiles | Pilot area only; no fabricated recommendations |
| /services | public | Search/filter by city/category/price mode; cursor-based list of offerings | Empty area/change filters; retry |
| /services/[offeringId] | public | Offering photo/category, price/duration, provider profile, service area; request a fixed slot or request quotes | Unpublished 404; unavailable schedule |
| /professionals/[providerId] | public | Verification explanation, published offerings, paged verified reviews and visible rating summary | Empty or retry state; not approved/suspended 404 |
| /login | public | Email/password, reset/new registration links | Generic failures, rate limits |
| /register | public | Name/email/password, terms/version and privacy notice | Verification required, resend |
| /verify-email | public | Token verification flow | expired/invalid/resend |
| /forgot-password, /reset-password | public | Email/token and new password | no account enumeration, expiry |
| /account | verified | Profile, role switch, security, privacy request | logout confirmation and separate staff-reviewed deactivation request |
| /account/addresses | customer | Saved service addresses; add/edit/delete | Exact address private |
| /book/[offeringId] | customer | Date, available start/time, address, notes, snapshot and confirm | 409 reselect, duplicate prevention |
| /bookings | customer | Pending/upcoming/past list | empty explore link |
| /bookings/[bookingId] | customer | State/timeline, party, confirmed address, cash status, chat, cancellation, completion, review/dispute | server `allowedActions`; review offer disappears after submission |
| /requests/new | customer | Category, area, desired window, description, select address | quote request with privacy note |
| /requests | customer | My posted requests and quote counts | expiry/close |
| /requests/[requestId] | customer | Request detail, comparison of eligible quotes, accept/close | stale quote/slot conflict |
| /messages | verified | My conversations, unread | empty state |
| /messages/[conversationId] | participant | Text messages, send, pagination | unauthorized 404, failure/retry |
| /notifications | verified | In-app notifications, mark read | no private content in notification previews |
| /provider/apply | verified | Provider profile + credentials upload + submit | synthetic files only in local testing, edit draft or start again after rejection |
| /provider | approved provider or applicant | Application state/actual next jobs/requests | pending/rejected with reason; no false KPI |
| /provider/profile | provider owner | Bio, areas, profile image, verification state | publication gating |
| /provider/offerings | approved provider | List, create/edit/publish or unpublish, delete never-published drafts | category/price validation |
| /provider/calendar | approved provider | Weekly schedule, exceptions, confirmed slots | conflicts and readonly past |
| /provider/requests | approved provider | Direct requests (pending booking) and eligible custom job leads | filtered mode, expiry |
| /provider/requests/[requestId] | eligible provider | Custom job description, coarse area, submit or withdraw quote | security: own quote only |
| /provider/bookings | provider owner | Upcoming/active/past bookings, accepts/declines | allowed actions |
| /provider/bookings/[bookingId] | provider owner | State/timeline, service info, confirmed address, start, completion, cash record | disputed action disabled per domain |
| /admin | admin | Operational queue counts derived from data, access controlled | admin MFA |
| /admin/verifications | admin verifier | Queue and detail via /admin/verifications/[applicationId], approve/reject, reason | audited private attachment download for submitted evidence only |
| /admin/categories | admin ops | Category label/slug/active/credential rules | no deletion of referenced category |
| /admin/providers | admin ops | Provider status, detail via /admin/providers/[providerId], suspend/reinstate | audited reason |
| /admin/disputes | admin support | Queue/detail /admin/disputes/[disputeId], status/reason/resolution | no arbitrary payment edits |
| /admin/reviews | admin support | Moderate/hide/restore reviews with reason | audit |
| /admin/privacy-requests | admin privacy | Open and assigned metadata; claim then review at /admin/privacy-requests/[id] | local/test, MFA, no self-cases; confirm requester verification and preservation, explicit disablement confirmation |
| /admin/audit | MFA ADMIN_AUDITOR | Search by exact action, target UUID and Manila time range; newest events with ID, time, action and target type | Empty, retry, clear and pagination; no actor, target ID in results, reason, metadata or export |
| /help | public | Links to participant bookings and disputes; emergency-service notice | Published support channels and hours remain launch gated |
| /privacy, /terms | public | Policy reviewed by owner | Launch gated |
| /404 and global error | all | clear recovery links, request id when present | no stack trace |

## Design-to-API mapping
All forms bind API DTOs from docs/08-api.md. Generated TS types and a centralized client handle error codes (not ad-hoc fetch types). Frontend permissions are convenience only; server authorizes. Provider and admin screens must not load private data before authentication. Public provider review listing returns only allowed display fields.
- P02 implements design routes as unconnected shells and isolated stories; later phases replace shells with functional integrations; no fake "booking successful" UI.
- Public experience: browsing without account, auth when action needs it, manual area selection. Responsive results should show the total price for fixed offering as snapshot before submission (no hidden fee).
- Quote request detail: only customer sees all quotes; a provider sees own quote and coarse request if currently eligible.
- Customer cash acknowledgement follows provider report; if incorrect show dispute option. Cash status not presented as platform payment received.
- P07 shows a read-only cash record on both booking detail views. Due shows the agreed PHP amount and “Pay provider directly.” A void record states that no cash is due; a cancellation without prior confirmation shows no record. Pending reconciliation offers a retry. Report, acknowledge and dispute controls wait for P08.
- Booking details consume server `allowedActions` list computed per actor. API still enforces all guards.
- Review surface: only after completion, one review per booking, moderation states never expose private admin notes.
- Notifications link only to authorized internal resource; access can be revoked after notification delivery.
- P06 conversations show participant history, unread state, older messages, and a labelled text composer. Pending sends show queued feedback; a failed send can retry the same message or return to editing. Read-only threads keep history and omit the composer. Quote-origin bookings link to the previous discussion.
- The inbox has an unread filter and mark-as-read control. Preview labels contain no address or chat text. Booking and quote notices open the recipient's customer or provider view. Conversations and inbox poll only while visible, back off after errors, and stop on lost access; no WebSocket is enabled.
- P02 and P09 screenshot checklist: public home/search/mobile, provider detail, auth form errors, both booking form states, quote comparison, provider queue/calendar, messaging, admin queue/detail; verify 360/390/768/1024/1440 widths.

## User feedback standard
Every async page: loading (layout-stable skeleton), success/data, empty, error/retry, permission denied or missing, offline where applicable. Every mutation: pending, success based on actual response, idempotent retry, conflict, validation, expired session. Every action that changes job/money state presents consequence and confirmation where appropriate; do not block keyboard navigation.
