# GawaMo visual review

Start with the [screenshot gallery](../tracking/p02/index.html). Open the HTML file locally, then select an image for the full capture. Each row shows the same state at 360, 390, 768, 1024 and 1440 CSS pixels. Only the first two rows come from the production build.

## Design direction

The [house mark](../apps/web/public/mark.svg) joins a roof, a check stroke and a small gold endpoint. Pair it with the Manrope wordmark. The mark identifies GawaMo and conveys no credential or individual endorsement. Use evergreen for actions and headings, white for working surfaces and warm paper for the surrounding page. Keep the gold accent decorative. The [token sheet](../apps/web/src/styles/tokens.css) implements the [approved palette and scales](03-design.md). Use the dark muted token for input boundaries. The lighter border is for layout dividers.

Text starts at 16px with 1.55 line height. Labels and supporting text use 14px. Mobile titles start at 28px and the public heading stops at 40px. Body numerals line up in schedules and amounts. Focus has a 2px outline with 3px separation. Controls target at least 44px and transitions respect reduced motion. All production assets are local.

## From wireframe to screen

| Surface | Narrow layout in reading order | Wider layout |
|---|---|---|
| Public | Brand and pilot area → closed status → explanation → jump to questions → service photo → disclosures | Copy beside photo, section heading beside questions |
| Customer | Four labeled links → search → tiles → single list → detail → date, slots and notes → summary | Two result columns from 768px, 240px filters at 1024px, detail beside a summary up to 360px |
| Provider and admin | Menu → queue filter → labeled values and action per row → detail | Aligned columns from 768px, 224px navigation from 1024px |

The [wireframes](03-design.md#low-fidelity-wireframes) describe the destination after integration. The P02 public page omits discovery, login, recommendations and booking actions. It has a fixed location label, a skip link, an in-page link and four native disclosures. The preview uses navigation below the masthead on small screens so it cannot cover a form field. Content gutters are 16, 24 and 32px with a 1200px maximum width.

## Component inventory

| Editable source | Use |
|---|---|
| [Brand](../apps/web/src/components/layout/brand.tsx) and [icons](../apps/web/src/components/ui/icon.tsx) | Brand, Area, Masthead, SkipLink and original 20px outline icons. Decorative SVGs are hidden from assistive technology. |
| [Shell](../apps/web/src/components/layout/shell.tsx) and [layout styles](../apps/web/src/styles/layout.css) | Caller provides available destinations and active path. Customer header or operational sidebar with modal mobile menu. No role assignment or permission checks. |
| [Controls](../apps/web/src/components/ui/controls.tsx) and [UI styles](../apps/web/src/styles/ui.css) | Button variants and busy state, Field for text, email, password, date, select and textarea with linked hints and errors, Badge, inline Feedback and toast, Empty, Skeleton and LoadMore. |
| [Dialog](../apps/web/src/components/ui/dialog.tsx) | Native modal with visible title, close, optional confirmation and drawer layout. Escape restores focus. The conflict example moves focus to date when the original trigger disappears. |
| [Service components](../apps/web/src/components/ui/service.tsx) | Avatar with initial fallback, ServiceTile, ProviderCard, integer centavo formatting, ManilaTime, keyboard radio SlotList, Timeline and MessageRow. |
| [Public styles](../apps/web/app/globals.css) and [preview compositions](../apps/web/tests/preview/preview.css) | Public split layout and disclosure styling. Sample queues, filters, profile split, comparison and fixture labels stay in the test tree. |

## Route map

For interactive review run `pnpm --filter @gawamo/web preview:design` and open [the local preview](http://127.0.0.1:4172/). All paths in the preview column use this separate port. The [test entry](../apps/web/tests/preview/main.tsx) selects [customer](../apps/web/tests/preview/customer.tsx) or [operations](../apps/web/tests/preview/operations.tsx) compositions. The colored sample banner switches views. Use synthetic input only. There are no business requests, private files, sign-in sessions or saved decisions.

| Screen contract | Next production build | Isolated preview | Capture names |
|---|---|---|---|
| `/` | [Pilot availability](../apps/web/app/page.tsx) | `/` | home, explore |
| Missing page and route failure | [404](../apps/web/app/not-found.tsx) and [retry boundary](../apps/web/app/error.tsx) | `/states` for feedback examples | missing, states |
| `/services` | 404 | `/services` with query and pricing filters | search |
| `/professionals/[providerId]` | 404 | `/professionals/sample` | professional |
| `/login` | 404 | `/login` | login |
| `/book/[offeringId]` | 404 | `/book/sample` and `/book/sample?conflict` | booking, conflict |
| `/requests/[requestId]` | 404 | `/requests/sample` | quotes |
| `/messages/[conversationId]` | 404 | `/messages/sample` | messages |
| `/provider/requests` and `/provider/calendar` | 404 | Same paths | requests, calendar |
| `/admin/verifications` and `/admin/verifications/[applicationId]` | 404 | `/admin/verifications` and `/admin/verifications/A` | verifications, application |

Other [planned routes](04-screens.md) stay unmounted until their feature phase. Sample paths identify screens only. Domain IDs, statuses, permissions, amounts, cursor data and allowed actions must come from the applicable contracts at integration.

## Asset register

Reviewed 2026-12-20. The [Pexels license](https://www.pexels.com/license/) allows free use and adaptation. Do not resell the images unaltered or imply endorsement. These images illustrate the work. They depict no claimed local provider or customer. No attribution is required.

| Local file | Source and use |
|---|---|
| [sweeping.webp](../apps/web/public/sweeping.webp) | cottonbro studio, [Pexels 4108711](https://www.pexels.com/photo/brown-wooden-brush-on-brown-wooden-table-4108711/), 1200px WebP. Public housekeeping illustration and sample cleaning tile. |
| [6419128.webp](../apps/web/tests/preview/6419128.webp) | [Pexels 6419128](https://images.pexels.com/photos/6419128/pexels-photo-6419128.jpeg), 800px WebP. Plumbing sample only. |
| [6195275.webp](../apps/web/tests/preview/6195275.webp) | [Pexels 6195275](https://images.pexels.com/photos/6195275/pexels-photo-6195275.jpeg), 800px WebP. Vacuum cleaning sample only. |
| [manrope.woff2](../apps/web/public/manrope.woff2) | [Manrope](https://fontsource.org/fonts/manrope) v23 Latin variable from [Fontsource 5.3.2](https://registry.npmjs.org/@fontsource-variable/manrope/-/manrope-5.3.2.tgz), unchanged. Manrope Project Authors, [SIL OFL 1.1 and copyright notice](../apps/web/public/manrope-license.txt). |

## Owner review

Compare mobile and desktop in the gallery. Check the mark, type, service imagery and closed-booking wording, then review customer navigation, slot conflict recovery and the density of both queues. The [phase gate](../tracking/STATUS.md#p02-design-handoff) awaits an explicit decision on this revision. No workflow approval, launch or identity implementation follows automatically.
