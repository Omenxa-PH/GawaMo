# P03 local identity and verification guide

Use only generated names, test addresses, unique test passwords, synthetic files and reserved `.test` email addresses. **Never use a real ID, photo of a person, credential or customer record.** Calling a document synthetic does not establish that its contents are fictitious. The operator must control test inputs. P03 does not seed provider fixtures. [P04](02-decisions.md#p04-catalog-decisions) allows synthetic listings locally with an eligible profile and an active synthetic category.

## Start and exercise the pilot

Follow [first run](../README.md#first-run) using the project pins. Start the services from the repository root.

```sh
pnpm db:up
pnpm identity:up
(. infra/scripts/identity-env.sh && docker compose -f infra/compose/identity.yaml logs --tail=15 scanner)
```

Wait for the scanner startup message. Run `pnpm api:start` and `pnpm web:dev` in separate terminals. Use [the loopback web origin](http://127.0.0.1:3000/) exactly as configured. The API rejects other origins.

1. Register, then open the new `.eml` in the private mailbox at `~/.gawamo-local/mail`. Open its link in the browser and confirm. Links use a URL fragment which the page clears before submitting. Keep mailbox files, links, terminal output, authentication codes and credentials out of chat, screenshots, logs and Git.
2. Log in and edit the account. Add a made-up street address in Cabuyao, Laguna. Request a staff review under Privacy requests. The receipt stays open. Deactivation and deletion are distinct and both require staff follow-up in P09.
3. Choose Apply. Confirm the fictional adult solo profile, select the citywide area and save. Save an empty draft or attach one synthetic file with a future expiry, then submit. Use a locally generated shape or blank image. An applicant can edit a draft or start a new one after rejection. Submission locks the evidence and leaves the profile pending.
4. Use separate browser sessions for the verifier and operations staff below. An approved local application confers no permission to perform real trade work. A suspended provider remains visible to the owner. Operations can reinstate only with a valid approval.
5. Try Forgot password and open the new local email. Successful reset invalidates existing sessions. Stop application processes with Ctrl+C, then run `pnpm identity:stop` and `pnpm db:stop`. Both retain their volumes.

For the repeatable customer journey, stop any foreground web and API processes, keep the DB and upload services running, install [Playwright Chromium](../README.md#design-preview) and use the packaged builds from first run.

```sh
pnpm --filter @gawamo/web test:identity
```

The check owns ports 3173, 8080 and 8081 while running. Set `IDENTITY_OUTPUT` to a private absolute path for optional synthetic captures. It creates a new local customer and submitted application. Never point this check at a shared or live database.

## Supervised staff check

The local console uses the migration credential, a local PostgreSQL URL, the packaged JAR and an interactive terminal. Restrict it to a trusted operator working with the owner. The runtime role cannot enroll staff. Use an unrecorded private terminal and an isolated authenticator for synthetic accounts.

1. Verify the staff identity and approved scope offline with the owner. Obtain the review record UUID. Run `infra/scripts/identity.sh enroll`. Supply a new verified synthetic `.test` staff email, the reference, one role and a new test password at the prompts. No default staff account exists.
2. Enter the displayed Base32 seed into the authenticator under supervision. Select TOTP, SHA-1, six digits and 30 seconds. Confirm the current code. Wait for the next code before logging in. The console records the scope, target and owner reference. Keep the seed private and clear terminal scrollback after enrollment.
3. Log in as ADMIN_VERIFIER. Complete the challenge, open a submitted application, download the private sample, inspect its contents and expiry and record a document decision. Supply an applicant-safe reason to approve or reject. A closed case no longer authorizes verifier downloads. ADMIN_OPS uses its own enrollment, can suspend and reinstate with reasons, and has no verification access. Support and auditor workflows belong to later phases.
4. For lost-factor recovery, independently verify identity and obtain a separate review record before using `infra/scripts/identity.sh recover`. Supply the verified synthetic staff address, owner approval UUID and distinct independent review UUID. Replace both password and authenticator and confirm the new code. Recovery revokes old sessions and tokens and records the review reference without changing roles. If either review is missing, stop. The console records attestations. It cannot authenticate the offline reviewers. Production requires independently enforceable controls.

## Security and operating limits

- Local launch creates a protected `~/.gawamo-local/keys.env` once. `GAWAMO_LOCAL_DIR` can select a different private directory for all launchers. Retain it with the corresponding volumes. Never print it or run Compose config without `--quiet` or `--no-interpolate`. Separate AES-256-GCM keys protect MFA factors and delivery copies. The associated data is the user or token UUID.
- Argon2id uses 19,456 KiB, three iterations and one lane. Passwords require 12 characters and allow up to 256 UTF-16 units. Session, CSRF and email tokens use 32 random bytes with SHA-256 digests in PostgreSQL. Verification lasts 24 hours and reset lasts 30 minutes. Reissuing supersedes outstanding links for that purpose.
- Pre-auth lasts 10 minutes. Customer idle and absolute limits are 30 minutes and seven days. Staff limits are 15 minutes and eight hours. The three-minute MFA challenge is bound to the session. Wrong answers consume it, and a time step can succeed only once. A missing or unreadable factor prevents privileged access, including on an elevated session.
- The database enforces per-minute limits. The connecting peer has 120 CSRF requests, 60 auth mutations and 60 upload attempts. Per email there are eight login attempts and four requests each for registration, resend and forgot password. Staff have six challenges and five answers per account. Each uploader has ten attempts. Repeated denials extend the window. The local Next proxy shares the peer budget. Client-supplied forwarding headers carry no authority.
- A private upload has a 10 MiB ceiling and each owner has 20 active files or 50 MiB total. JPEG and PNG undergo decode and dimension checks up to 12 megapixels. Verification also allows simple PDF files with signature, trailer and active-content checks. The server ignores supplied filenames, uses opaque keys, scans the bytes and rechecks the SHA-256 checksum on download. Every allowed download is audited and served as an attachment. Verification evidence is never used for a public derivative. P04 restricts catalog derivatives to consented offering and profile images.
- Only a complete ClamAV clean reply permits use. Malware stays REJECTED. A timeout, missing scanner or unrecognized reply leaves PENDING. Neither state can be downloaded or attached. Remove unused files and upload a fresh synthetic sample after recovery. There is no automatic rescan. Missing storage denies uploads and downloads.
- Mail events and token records commit with the request. The local worker claims up to eight rows with a one-minute lease and retries with exponential delay. Six failed attempts mark a row DEAD. Only the local file mailbox receives links. Its filenames deduplicate by token ID. Consumed and expired tokens cannot be delivered again. The worker clears the encrypted copy on successful delivery or consumption and purges expired or superseded copies periodically. Provider events remain pending for P06.

## Launch blockers

- Staging and production have no real mail, object storage, scanning or staff enrollment adapter. Registration, link issuance, local file delivery, local object access and synthetic verification cannot be enabled there by a scanner or MFA bypass flag. No public rollout is authorized.
- The pinned local ClamAV image uses bundled signatures with background updates disabled. Its signature-age warning makes it unsuitable for real evidence. Require managed updates, freshness enforcement, rescan and quarantine handling, file format hardening, image metadata removal, private storage encryption, retention and orphan cleanup before accepting real uploads. Local PDF checks do not replace a hardened parser or content disarm process.
- Establish independently authenticated staff supervision and recovery, secret custody and rotation, approved transactional email, monitored retries, HTTPS and trusted proxy rate limiting. Review local password cost, session cleanup and capacity under representative load.
- Approve real provider eligibility, category and document rules, consent, terms, retention and privacy procedures. P09 must process requests, handle open jobs and holds, preserve required records, exercise export and deletion procedures and audit staff access. P10 covers staging and launch validation.
