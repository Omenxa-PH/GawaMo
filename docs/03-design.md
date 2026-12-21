# UI/UX art direction — original, human-designed marketplace

## Design intent
GawaMo should feel like an established Filipino home-services brand: practical, warm, trustworthy, and restrained. Clear service selection, local search and booking are the visual hierarchy. Avoid imitation of any specific existing marketplace. Product should remain usable on entry-level Android devices and slow Philippine mobile connections.

### Mood and typography
Clean editorial layout with warm paper backgrounds, deep evergreen navigation/CTAs and real service photography. A single family: Manrope (if licensed and self-hosted) with system sans fallback. Use normal human-scale text, no poster-size dashboard headlines. Headings weight 650–700, body 400–500. Use tabular numerals for prices and dates. Keep text in sentence case. Filipino-friendly copy, English MVP, translation-ready strings. Example actual copy: "Find a service", "Where do you need help?", "Request a quote", "No time slots available", "Your request was sent". Not "Transform your everyday journey", "unlock endless possibilities" or decorative taglines at every turn.

### Tokens (implement CSS variables + theme; test contrast, adjust by approval)
| Token | Value / intended use |
|---|---|
| --brand / primary | #10594C |
| --brand-hover | #0C483E |
| --brand-soft | #E3F0E9 |
| --ink | #182A25 |
| --muted | #52645D |
| --canvas | #F7F7F3 |
| --surface | #FFFFFF |
| --border | #DCE3DD |
| --accent | #E8B95A (small illustration/detail, not low-contrast text) |
| --danger | #A52C30 |
| --warning | #8A5215 |
| --success | #16634B |
| --focus | #087B69 |
| Radius | 6 (controls), 10–12 (cards), 16 (feature area); no blanket pill aesthetic |
| Spacing | 4/8/12/16/24/32/48/64px; max content 1200px |
| Type | 12 caption, 14 supporting, 16 body, 18 card title, 24 section, 32–40 page/hero desktop, 28 mobile; line-height 1.45–1.6 body |
| Borders/shadow | 1px neutral border; subtle shadow only raised overlay/dropdown |
| Icons | One coherent Lucide-style outline set; 20–24px, paired with label when unclear |
| Motion | 120–200ms state feedback, reduced-motion support; no decorative parallax |
| Focus | Visible 2px high-contrast focus with offset; never remove outlines |

### Visual quality checklist — specifically avoid AI-looking UI
- No excessive rounded card mosaics, stacked dashboard KPI cards on every page, neon gradients, glassmorphism, 3D blobs, starry backgrounds, fabricated trust badges, generic illustrations, decorative numbers or filler chips. A section title must help navigation.
- Real local lifestyle/service photos with consent or properly licensed stock, crop subjects at natural eye level; choose distinct photos appropriate to each service; no misleading implied provider endorsement. One strong hero photo if it helps, not ten random stock thumbnails. Use meaningful alt; decorative photos empty alt. During dev use local assets/placeholders labeled only in design/test environment. Do not scrape people's profiles.
- Use alternating surface/whitespace, aligned grid, purposeful hierarchy and consistent baselines. One primary action per page; secondary link or outline. Use compact editorial service tiles (photo/label) instead of rainbow icons.
- Avoid generic landing page filler ("Why choose us?" claims, fake reviews/metrics, duplicated CTAs). Show only verifiable trust info: verified status with explanation, actual completed-job review count, price mode, service area.
- Public browsing feels like marketplace, not admin dashboard. Provider/admin operational views are dense and practical with list/table and filters.
- Do not ship UI mocks or lorem ipsum; fixtures live in tests/storybook only, no fake production categories/providers/reviews. Empty states must point to real actions.
- Visual review at 360, 390, 768, 1024, 1440px; compare screenshot gallery against tokens and wireframes; inspect every state, no clipping/overlap. Use browser screenshots as QA artifacts, do not claim review if not run.

## Responsive layout
- Mobile <768px: 16px side padding, simple top bar, optional 4-item bottom nav customer (Explore, Requests, Messages, Account), safe-area bottom inset and no overlap. Search input full width, category grid 2–3 columns, provider result single column. Sticky booking CTA only if accessible and does not cover content.
- Tablet 768–1023: 24px side padding, 2-column result grid, filters in drawer when needed. Desktop >=1024: 32px padding, centered 1200px, public top nav (brand, area, search, bookings, account), 240px search filter panel + results; profile split with sticky summary (about 360px).
- Provider/admin desktop: 220–248px side nav, content 24–32px; mobile collapsible navigation, tables adapt to key-value rows without hiding critical actions. Admin verification images never cached publicly.
- Use semantic landmarks, skip-to-content link, scroll restoration and stable nav state. Browser back restores filters. Mobile input types, correct autocorrect/autocomplete. Avoid modal nesting.

## Low-fidelity wireframes
Home desktop:
```text
[ GawaMo ] [ Cabuyao ▾ ] [ search services             ] [Log in]
----------------------------------------------------------------
Find a professional for your home          | Real service photo
[ What do you need?      ] [ Area ▾ ] [Find services]
----------------------------------------------------------------
Popular services (actual categories)       [View all]
[Aircon photo] [Plumbing photo] [Cleaning photo] [Electrical photo]
Available professionals in Cabuyao  (only approved actual list)
[profile + service + area + price mode + genuine reviews] ...
[How bookings work / safety link / support / policies]
```
Search desktop:
```text
[Search text] [Area] [Category]  Results (real)
[Filter panel]  [Provider / offering photo] name, area, verified details
[Price mode  ]  price or Quote required, next available if known [View]
[Reset       ]  loading skeleton / zero results / retry / paginated list
```
Booking mobile:
```text
< Back                 Request booking
Provider + offering + price snapshot
Service address (private)
Date & start (select slot; show timezone and duration)
Notes [                                  ]
Price breakdown (fixed amount or explicit quote required)
Cancellation / cash payment instructions
[ Request booking ]  (sticky only when keyboard not obscuring)
```
Provider work queue:
```text
Requests  [Pending] [Confirmed] [History]
Date/time | service | area | customer display | price | status | action
Open request → detail, private address only after confirmation
[Accept] [Decline + reason] → result confirmation / slot conflict
```

## Components and behavior
Implement button variants, input/textarea/select, form field with inline error and hint, avatar/photo with fallback, price PHP formatter, status badge + text, provider card, service tile, calendar/time list, filter drawer, accessible dialog, toast and inline feedback, empty state, skeleton, pagination "Load more", message row, booking timeline and confirmation dialog. Use accessible primitives, not dozens of bespoke components. Use design fixtures for visual testing only. Always show text labels for statuses and icons (not color alone).
- Booking price and date confirmation: display authoritative server snapshot, show conflict inline and let user reselect. Preserve user-entered notes on network error; never imply success on timeout. Prevent duplicate submissions with idempotency key.
- Search/filter stores in URL, no exact GPS in URL. Option to pick area manually, no forced geolocation. Location permissions not required for MVP.
- Quote comparison uses equivalent columns: amount, schedule, scope, expiry, provider profile. Don't rank by paid placement in pilot.
- Chat shows sent/failed/loading; polling cursor; pending messages do not imply delivered/read. Never expose exact address in push/email; backend controls participant.
- Errors: field-level validation, general retry, auth expiration returns to safe internal path; prevent open redirects. Empty states give next available action. Connection loss: offline banner, no queued booking/payment mutations silently.
- Accessibility target WCAG 2.2 AA (test keyboard, labels, contrast, 200% zoom, screen reader critical flows, reduced motion, focus trap/restore, 44px mobile target where practical). Never use placeholder as only label. No inaccessible calendar interaction; offer keyboard-operable date/slot list.
