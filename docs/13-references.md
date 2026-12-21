# Official reference register

Planning sources retrieved 2026-12-20. Use official docs matched to actual installed/contracted versions; do not treat a web example or this blueprint as proof that a dependency is compatible. For dynamic APIs verify before implementing, record link/date/version and relevant endpoint in ADR/handoff. No copied code from sources is required.

- OpenAI Codex workflow: https://developers.openai.com/cookbook/examples/codex/iterating-development-workflows-with-codex — durable repository guidance and plan files. This pack uses concise AGENTS.md, PLANS.md and phase prompts, not a giant repeated prompt.
- Spring Modulith verification: https://docs.spring.io/spring-modulith/reference/verification.html — module dependency verification. P01 choose compatible Modulith or ArchUnit and check official reference for installed version.
- OWASP API Security Top 10: https://api-security.owasp.org/editions/2023/en/0x11-t10/ — authorization, authentication and property-level controls. Apply negative coverage on object routes.
- Philippine National Privacy Commission PIA guide: https://privacy.gov.ph/wp-content/uploads/2022/01/NPC_PIA_0618.pdf — early data inventory, risk assessment and stakeholder review. Obtain current qualified compliance review; do not infer certification.
- PayMongo official webhook setup: https://docs.paymongo.com/docs/developer-tools-webhook-setup-management — verify raw-body signature with mode-specific timestamp/signature. Only relevant if contracted adapter chosen.
- PayMongo webhook testing: https://docs.paymongo.com/docs/developer-tools-testing — sandbox exercise and retry/dedup. Does not establish marketplace escrow, split payout, settlement or fee capabilities for GawaMo.
- Other primary documentation entry points to verify during P00/P01/P09 as relevant: Spring Boot reference https://docs.spring.io/spring-boot/ ; Next.js https://nextjs.org/docs ; PostgreSQL https://www.postgresql.org/docs/ ; PostGIS https://postgis.net/documentation/ ; OpenAPI https://spec.openapis.org/oas/latest.html ; WCAG https://www.w3.org/TR/WCAG22/ ; Docker Compose https://docs.docker.com/compose/ ; Expo https://docs.expo.dev/ . These entry points are starting places, not claims about a particular release.

## P01 tooling verification

Checked on 2026-12-20 against the resolved artifacts and [local gate](../tracking/STATUS.md#p01-foundation-handoff).

| Tool | Constraint and source |
|---|---|
| Maven 3.10.3, Wrapper 3.3.4 | The script-only distribution verifies the Maven ZIP using SHA-256. The ZIP also matched Apache's SHA-512. [Wrapper](https://maven.apache.org/tools/wrapper/index.html) · [Published checksum](https://downloads.apache.org/maven/maven-3/3.10.3/binaries/apache-maven-3.10.3-bin.zip.sha512) |
| Spring Boot 4.2.1 | Use a distinct management port for the loopback bind. Include the database in readiness. Flyway uses its own credentials and PostgreSQL module. [Management](https://docs.spring.io/spring-boot/reference/actuator/monitoring.html) · [Health groups](https://docs.spring.io/spring-boot/4.2/reference/actuator/endpoints.html) · [Initialization](https://docs.spring.io/spring-boot/4.2/how-to/data-initialization.html) |
| ArchUnit 1.5.1, Testcontainers 2.0.5 | Import production bytecode and check package slices. Use the PostgreSQL container with the pinned compatible image and the Compose bootstrap SQL. [ArchUnit](https://www.archunit.org/userguide/html/000_Index.html) · [Testcontainers](https://java.testcontainers.org/modules/databases/postgres/) |
| PostgreSQL 18.7, PostGIS 3.7.0 | The trusted extension needs database CREATE. Compose 5.0.2 pins amd64 and the PostgreSQL 18 volume root. On the original Debian image, the installed PGDG package `3.7.0+dfsg-2.pgdg13+1` records a Nov 24 rebuild. The running server reports `composite_type_mismatch=error`. [Privileges](https://www.postgresql.org/docs/18/sql-createextension.html) · [PGDG source changelog archive](https://apt.postgresql.org/pub/repos/apt/pool/main/p/postgis/postgis_3.7.0%2Bdfsg-2.pgdg13%2B1.debian.tar.xz) · [Compose](https://docs.docker.com/reference/compose-file/services/) |
| OpenAPI 3.1.1, Redocly CLI 2.97.0, openapi-typescript 7.13.0 | Empty paths are allowed. Lint and bundle before exercising an in-memory schema change. Use `--check` for drift. The generator declares TypeScript ^5.x. [Specification](https://spec.openapis.org/oas/v3.1.1.html) · [Lint](https://redocly.com/docs/cli/commands/lint) · [Generator](https://openapi-ts.dev/cli) · [Peer metadata](https://registry.npmjs.org/openapi-typescript/7.13.0) |
| pnpm 12.30.1, Next.js 16.5.3, Vitest 5.1.2 | Strict peers and one frozen lockfile. Generate route types before TypeScript checks. Run Vitest once in CI. [pnpm](https://pnpm.io/settings) · [Next CLI](https://nextjs.org/docs/app/api-reference/cli/next) · [Vitest](https://vitest.dev/guide/) |
| CI and scanning | Pin actions to reviewed commit IDs. Use read-only checkout, explicit Node version, actionlint 1.7.12 and Trivy 0.77.0 checksummed downloads. [Checkout 7.0.1](https://raw.githubusercontent.com/actions/checkout/v7.0.1/action.yml) · [Setup Node 7.2.0](https://raw.githubusercontent.com/actions/setup-node/v7.2.0/action.yml) · [actionlint](https://github.com/rhysd/actionlint/releases/tag/v1.7.12) · [Trivy filesystem](https://trivy.dev/docs/v0.77/guide/target/filesystem/) · [Image scan](https://trivy.dev/docs/v0.77/guide/target/container_image/) |

### P01 database image · 2026-12-20

- The [PostGIS 18-3.7-alpine registry record](https://hub.docker.com/v2/repositories/postgis/postgis/tags/18-3.7-alpine) returned index `sha256:c4a1cca6bb0bc00169f4956a5b67e89d209babb43fab1771c3a8dffdfc7155f8`. The linux/amd64 runtime reported PostgreSQL 18.7 and PostGIS 3.7.0. The [Alpine 3.24 main index](https://dl-cdn.alpinelinux.org/alpine/v3.24/main/x86_64/) supplied busybox, busybox-binsh and ssl_client 1.37.0-r35, krb5-libs 1.22.5-r0 and sqlite-libs 3.54.1-r1. Recheck package availability, rebuild and rescan before changing these pins.
- The [gosu 1.20 source archive](https://codeload.github.com/tianon/gosu/tar.gz/refs/tags/1.20) matched the SHA-256 in the [Dockerfile](../infra/compose/Dockerfile). Keep upstream module checksums and CGO disabled. The original binary reported Go 1.24.6. The replacement reported [Go 1.27.5](https://go.dev/dl/?mode=json) and dropped privileges to postgres. [Builder image index](https://hub.docker.com/v2/repositories/library/golang/tags/1.27.5-alpine3.24) · [Dockerfile checksum validation](https://docs.docker.com/reference/dockerfile/#add---checksum)
- [BuildKit 0.27.1](https://github.com/moby/buildkit/blob/v0.27.1/docs/build-repro.md) uses a fixed source epoch and export-time layer timestamp rewriting. Export a Docker archive before loading it. With the [containerd image store](https://docs.docker.com/engine/storage/containerd/), Docker 29.2.1 exposes the manifest digest used by the [verification script](../infra/scripts/build-db.sh). CI selects [Docker 29.2.1](https://download.docker.com/linux/static/stable/x86_64/) through [setup-docker-action 5.8.0](https://github.com/docker/setup-docker-action/tree/73d4724fbf5a35e09681793722cf06186c27f833) and exports the daemon socket for Testcontainers.

## P04 image reproducibility

Checked on 2026-12-21 for the P04 hosted build.

- [Alpine 3.24 BusyBox post-upgrade script](https://raw.githubusercontent.com/alpinelinux/aports/3.24-stable/main/busybox/busybox.post-upgrade) creates the non-login `klogd` account. The pinned upgrade from 1.37.0-r31 to 1.37.0-r35 wrote the build day into the third field of its shadow entry. Compared local image exports from two UTC dates.
- [BuildKit 0.27.1 reproducibility guide](https://raw.githubusercontent.com/moby/buildkit/v0.27.1/docs/build-repro.md) describes `SOURCE_DATE_EPOCH` and exporter timestamp rewriting. File contents need separate handling. The [database build](../infra/scripts/build-db.sh) supplies epoch `1797724800`, which gives day `20807` for that entry.
- [Alpine 3.25 BusyBox post-upgrade script](https://raw.githubusercontent.com/alpinelinux/aports/3.25-stable/main/busybox/busybox.post-upgrade) adds the same account in the scanner build with BusyBox 1.38.0-r13. The [identity build](../infra/scripts/build-identity.sh) uses the same epoch.
- [BuildKit 0.27.1 temporary mounts](https://github.com/moby/buildkit/blob/v0.27.1/frontend/dockerfile/docs/reference.md#run---mounttypetmpfs) keep the build command's cache writes out of exported layers. Compared two clean exports of each local image and the native PostGIS layer IDs from the [hosted check](https://github.com/Omenxa-PH/GawaMo/actions/runs/50757703388).

## P00 verification log · 2026-12-20

All rows were checked on the date above. The [approved pins](../tracking/STATUS.md#approved-pins) for ADR-003 and ADR-004 use published release and declared range evidence. Dependency resolution, lockfile, image runtime and vulnerability scan checks belong to P01. See the [decision review](../tracking/P00-REVIEW.md).

### API and database

| Candidate | Primary evidence | Constraint and consequence |
|---|---|---|
| Amazon Corretto JDK **21.0.13.1.2** | [AWS Java 21 LTS](https://docs.aws.amazon.com/corretto/latest/corretto-21-ug/what-is-corretto-21.html) · [release builds](https://github.com/corretto/corretto-21/releases/tag/21.0.13.1.2) | macOS arm64 and Linux builds exist. Select Java 21 explicitly in the wrapper environment and CI. The installed Corretto build differs. |
| Spring Boot **4.2.1** | [Release](https://github.com/spring-projects/spring-boot/releases/tag/v4.2.1) · [tagged requirements](https://raw.githubusercontent.com/spring-projects/spring-boot/v4.2.1/documentation/spring-boot-docs/src/docs/antora/modules/ROOT/pages/system-requirements.adoc) · [version properties](https://raw.githubusercontent.com/spring-projects/spring-boot/v4.2.1/gradle.properties) | Java 17–27 and Maven ≥3.6.3 include the pins. Framework 7.1.1 addresses [CVE-2026-59451](https://spring.io/security/cve-2026-59451/). ADR-016 records the move to managed Jupiter **6.1.3**. |
| Apache Maven **3.10.3** · Wrapper **3.3.4** | [Maven release](https://maven.apache.org/docs/3.10.3/release-notes.html) · [wrapper release](https://maven.apache.org/tools/wrapper/download.cgi) · [wrapper compatibility](https://maven.apache.org/tools/wrapper/index.html) | Maven needs Java ≥8. Wrapper supports Maven 3.x. Verify the distribution and pin its checksum at bootstrap. |
| Flyway **12.11.0** · pgJDBC **42.7.15** · Testcontainers **2.0.5** | [Boot 4.2.1 dependency management](https://raw.githubusercontent.com/spring-projects/spring-boot/v4.2.1/platform/spring-boot-dependencies/build.gradle) · [Flyway PostgreSQL support](https://documentation.red-gate.com/flyway/reference/database-driver-reference/postgresql-database) | Follow Boot's managed versions. Redgate lists PG18 and requires the PostgreSQL module in addition to core. Verify fresh migration, upgrade and module boundaries in P01. |
| PostgreSQL **18.7** | [Supported through 2030-11-14](https://www.postgresql.org/support/versioning/) · [18.7 release notes](https://www.postgresql.org/docs/release/18.7/) · [GiST](https://www.postgresql.org/docs/18/btree-gist.html) · [range constraints](https://www.postgresql.org/docs/18/rangetypes.html) | UUID equality plus timestamp range exclusion supports the reservation design. A migration role with database CREATE can install trusted `btree_gist`. Confirm C extensions were rebuilt for the 18.7 security fix before relying on that protection. |
| PostGIS **3.7.0** | [Release prerequisites](https://postgis.net/2026/10/PostGIS-3.7.0/) · [image project](https://github.com/postgis/docker-postgis) | Supports PostgreSQL 14–19. Check GEOS ≥3.10, PROJ ≥6.1 and libgmp in the build. The project recommends the PG18 image and mounts data at `/var/lib/postgresql`. |

**Image evidence.** The [Docker Hub registry response](https://hub.docker.com/v2/repositories/postgis/postgis/tags/18-3.7) for `postgis/postgis:18-3.7`, pushed 2026-12-14, identified one Linux platform. Record both digests to distinguish the index from the platform manifest.

| Object | Observed digest |
|---|---|
| OCI index | `sha256:7ef5be7f9886f2e5d47862ab9beb1f69e773e72d0148efaf77354784ed532142` |
| linux/amd64 | `sha256:3b9f5534fa580e70d024efc8737a03a2f32f5f30b70cc9f7f614066abf664ff8` |

The tag can move. Pin by reviewed digest and inspect the actual database patch, extension builds and scan findings before adoption. The metadata alone cannot establish them. [Docker's platform guide](https://docs.docker.com/build/building/multi-platform/) explains the emulation requirement on arm64. [Compose v5](https://docs.docker.com/compose/intro/history/) uses the Compose Specification. No engine or emulation test ran. Other service images remain unselected. The [MinIO community repository](https://github.com/minio/minio) was archived on 2026-04-25. Resolve ADR-008 before choosing a local store.

### Web workspace

| Candidate | Primary evidence | Constraint and consequence |
|---|---|---|
| Node.js **26.15.1** · pnpm **12.30.1** | [Node 26.15.1 LTS release](https://nodejs.org/en/blog/release/v26.15.1) · [Node release schedule](https://nodejs.org/en/about/previous-releases) · [pnpm release](https://github.com/pnpm/pnpm/releases/tag/v12.30.1) · [pnpm registry metadata](https://registry.npmjs.org/pnpm/12.30.1) | The pnpm package requires Node ≥18 to install. Next.js requires Node ≥20.9. ESLint 10.17.0 supports Node ≥24. Pin the runtime and package manager and verify one frozen workspace lockfile in CI. |
| Next.js **16.5.3** · React and React DOM **19.3.1** | [Next release](https://github.com/vercel/next.js/releases/tag/v16.5.3) · [support policy](https://nextjs.org/support-policy) · [package peers](https://raw.githubusercontent.com/vercel/next.js/v16.5.3/packages/next/package.json) · [React release](https://github.com/react/react/releases/tag/v19.3.1) · [DOM peers](https://raw.githubusercontent.com/react/react/v19.3.1/packages/react-dom/package.json) | Next 16 is active LTS, requires Node ≥20.9 and accepts matching React 19 packages. This patch is above the 16.5.2 fix for the [self-hosted image advisory](https://github.com/vercel/next.js/security/advisories/GHSA-7v27-pfr2-q832). |
| Strict TypeScript **6.0.3** | [Release](https://github.com/microsoft/TypeScript/releases/tag/v6.0.3) · [Next 16 minimum](https://nextjs.org/docs/app/guides/upgrading/version-16) · [Next lint peers](https://raw.githubusercontent.com/vercel/next.js/v16.5.3/packages/eslint-config-next/package.json) | Next requires ≥5.1. Its lint preset expects ≥4.8.4 and <6.1. Use separate lint, typecheck and build jobs. |
| ESLint **10.17.0** · typescript-eslint **8.76.0** · Next ESLint plugin **16.5.3** | [ESLint engines](https://raw.githubusercontent.com/eslint/eslint/v10.17.0/package.json) · [TS peers](https://raw.githubusercontent.com/typescript-eslint/typescript-eslint/v8.76.0/packages/typescript-eslint/package.json) · [plugin release](https://registry.npmjs.org/@next%2feslint-plugin-next/16.5.3) · [direct configuration](https://nextjs.org/docs/app/api-reference/config/eslint) | Node 26 and TS 6.0.3 fit the declared ranges. Try the direct Next plugin in P01. Its metadata gives no ESLint 10 peer guarantee. Verify rule loading and coverage before locking. |

The Next preset pulls `eslint-plugin-react`. [Version 7.37.5](https://raw.githubusercontent.com/jsx-eslint/eslint-plugin-react/v7.37.5/package.json) declares peers only through ESLint 9, which is [end of life](https://eslint.org/version-support/). Avoid peer overrides. Recheck the resolved tree, advisories and supporting test tools in P01. No package was installed.

### Latest stable release recheck · 2026-12-20

The owner requested the latest stable compatible versions. The [Spring Boot project](https://spring.io/projects/spring-boot/), [Maven downloads](https://maven.apache.org/download.cgi), [Wrapper downloads](https://maven.apache.org/tools/wrapper/download.cgi) and [Corretto 21 releases](https://github.com/corretto/corretto-21/releases) confirm the API versions. Use the Spring Boot BOM for its managed dependencies. The owner approved the JUnit move in [ADR-016](02-decisions.md).

- Node 26.15.1 is the proposed LTS runtime and `node --version` reported that version in this workspace. The npm registry's `latest` metadata confirmed pnpm 12.30.1, Next.js 16.5.3, React and React DOM 19.3.1, ESLint 10.17.0 and typescript-eslint 8.76.0. Their declared Node and React ranges include the proposed runtime and React pair. [Next.js registry metadata](https://registry.npmjs.org/next/16.5.3) · [React DOM package](https://raw.githubusercontent.com/facebook/react/v19.3.1/packages/react-dom/package.json) · [ESLint package](https://raw.githubusercontent.com/eslint/eslint/v10.17.0/package.json)
- TypeScript 7.1.2 is the stable registry release. Next's lint preset and typescript-eslint 8.76.0 both require TypeScript below 6.1. Keep 6.0.3 as the latest supported pin for the proposed lint path. [TypeScript 7.1.2 release](https://github.com/microsoft/TypeScript/releases/tag/v7.1.2) · [Next lint peers](https://raw.githubusercontent.com/vercel/next.js/v16.5.3/packages/eslint-config-next/package.json) · [typescript-eslint peers](https://raw.githubusercontent.com/typescript-eslint/typescript-eslint/v8.76.0/packages/typescript-eslint/package.json)
- PostgreSQL 19.0 is the newest stable major. Boot's Flyway 12.11.0 uses major 18 as its tested ceiling, and the PostGIS image project recommends 18-3.7 for production. Keep PostgreSQL 18.7 and PostGIS 3.7.0. The registry recheck returned the same amd64 digest and index recorded above. [PostgreSQL version policy](https://www.postgresql.org/support/versioning/) · [Flyway 12.11.0 PostgreSQL check](https://raw.githubusercontent.com/flyway/flyway/flyway-12.11.0/flyway-database/flyway-database-postgresql/src/main/java/org/flywaydb/database/postgresql/PostgreSQLDatabase.java#L46-L50) · [PostGIS image guidance](https://github.com/postgis/docker-postgis) · [Docker Hub registry response](https://hub.docker.com/v2/repositories/postgis/postgis/tags/18-3.7)

### Security and product checks

- [RFC 6238 section 5.2](https://www.rfc-editor.org/rfc/rfc6238.html#section-5.2), [NIST SP 800-63B-4](https://pages.nist.gov/800-63-4/sp800-63b.html) and [OWASP MFA guidance](https://cheatsheetseries.owasp.org/cheatsheets/Multifactor_Authentication_Cheat_Sheet.html) inform the admin proposal. Reject reuse of accepted codes, protect factor replacement and account for OTP phishing risk. These references confer no certification.
- [NPC privacy impact assessment guide](https://privacy.gov.ph/wp-content/uploads/2022/01/NPC_PIA_0618.pdf) supports assessing data flows and harms before real records. It does not establish a GawaMo retention period. [WCAG 2.2](https://www.w3.org/TR/WCAG22/) is the proposed AA review baseline. Product policy, conformance and vendor capabilities remain unverified.

## P02 visual tooling · 2026-12-20

The [asset register](P02-design-review.md#asset-register) records photography, font files and licensing. The [web manifest](../apps/web/package.json) pins these development tools. No production integration or change to the Next build.

| Tool | Constraint used |
|---|---|
| [Vite JavaScript API](https://vite.dev/guide/api-javascript.html) 8.4.4 | Reuse the version already locked for Vitest. Start the isolated test directory on loopback, close it after checks and set production mode explicitly for the separate Next process. |
| [Playwright Page](https://playwright.dev/docs/api/class-page) 1.66.1 | Install its matching Chromium headless shell. Set the viewport before navigation and wait for local fonts and image decoding before full-page screenshots. |
| [axe-core API](https://github.com/dequelabs/axe-core/blob/develop/doc/API.md) 4.14.1 | Inject the pinned local source per page. Inspect violations after rendering. Automated scans cannot establish full accessibility. |

## P03 identity and private uploads · 2026-12-20 to 2026-12-21

Verified against the packaged JAR and [pinned local services](../infra/compose/identity.yaml). These checks cover local behavior only.

| Component | Official material inspected | Constraint applied |
|---|---|---|
| Spring Security Crypto 7.2.1 | [Password storage](https://docs.spring.io/spring-security/reference/features/authentication/password-storage.html) and [release source](https://repo.maven.apache.org/maven2/org/springframework/security/spring-security-crypto/7.2.1/spring-security-crypto-7.2.1-sources.jar) | Use Argon2PasswordEncoder with explicit salt, hash, parallelism, memory and iteration parameters. Supply Bouncy Castle 1.86. |
| java-otp 1.0.0 and Commons Codec 1.22.1 | [Generator source](https://repo.maven.apache.org/maven2/com/eatthepath/java-otp/1.0.0/java-otp-1.0.0-sources.jar) and [Base32 source](https://repo.maven.apache.org/maven2/commons-codec/commons-codec/1.22.1/commons-codec-1.22.1-sources.jar) | Default 30-second HMAC-SHA1 step, six decimal digits with leading zeros. Encode the supervised enrollment seed as Base32. Persist the accepted step to prevent replay. |
| MinIO Java SDK 9.0.4 | [Sources](https://repo.maven.apache.org/maven2/io/minio/minio/9.0.4/minio-9.0.4-sources.jar) and [POM](https://repo.maven.apache.org/maven2/io/minio/minio/9.0.4/minio-9.0.4.pom) | Pass long size and part-size arguments for stream upload. Add the matching OkHttp JVM 5.5.1 artifact for Maven. Use an explicit region and bucket location. |
| RustFS 1.1.0 | [Image metadata](https://hub.docker.com/v2/repositories/rustfs/rustfs/tags/1.1.0), [release Compose](https://raw.githubusercontent.com/rustfs/rustfs/1.1.0/docker-compose-simple.yml) and [bucket code](https://raw.githubusercontent.com/rustfs/rustfs/1.1.0/rustfs/src/app/bucket_usecase/core.rs) | Pin the image, supply generated credentials, disable console and update checks, and align store region and create-bucket constraint on ap-southeast-1. |
| ClamAV 1.5.5 Alpine | [Image metadata](https://hub.docker.com/v2/repositories/clamav/clamav/tags/1.5.5), [image instructions](https://raw.githubusercontent.com/Cisco-Talos/clamav-docker/main/clamav/README-alpine.md) and [clamd protocol](https://raw.githubusercontent.com/Cisco-Talos/clamav-documentation/main/src/manual/Usage/ClamdProtocol.md) | Isolated local tests use bundled definitions. Send NUL-terminated zINSTREAM, network-order lengths and a zero-length terminator. Only a complete, exact clean response releases data. |
| Alpine amd64 packages | [v3.24 main](https://dl-cdn.alpinelinux.org/alpine/v3.24/main/x86_64/) and [v3.25 main](https://dl-cdn.alpinelinux.org/alpine/v3.25/main/x86_64/) | Pin busybox, busybox-binsh and ssl_client to 1.37.0-r35 for objects and 1.38.0-r13 for scanner. Verify final local image digests and rerun vulnerability checks. |
| Next.js 16.5.3 | [Rewrite configuration](https://nextjs.org/docs/app/api-reference/config/next-config-js/rewrites) | Route only /api/v1 to the configured API. Packaged browser checks verify same-origin cookies and no-store headers. |


## P04 catalog reference check · 2026-12-21

- PostgreSQL 18.7 text search indexes require an explicit text configuration for the indexed expression. P04 uses a generated vector and `simple` for both the index source and the text query. [PostgreSQL 18 text search tables and indexes](https://www.postgresql.org/docs/18/textsearch-tables.html).
- PostgreSQL 18.7 B-tree indexes can satisfy ordered limited results, subject to the planner and data distribution. P04 uses a creation time and UUID keyset and a separate GIN path for text matching. [PostgreSQL 18 indexes and ORDER BY](https://www.postgresql.org/docs/18/indexes-ordering.html).
- Java 21 Image I/O writes a new JPEG from decoded pixels. P04 resizes into a new RGB image and passes no metadata from the source. [Java SE 21 ImageWriter](https://docs.oracle.com/en/java/javase/21/docs/api/java.desktop/javax/imageio/ImageWriter.html).

## P05 reservation integrity

Checked 2026-12-21 against PostgreSQL 18.7. [PostgreSQL 18 range constraints](https://www.postgresql.org/docs/18/rangetypes.html#RANGETYPES-CONSTRAINT) combine equality and range overlap. [btree_gist](https://www.postgresql.org/docs/18/btree-gist.html) supports UUID equality. [Row locks](https://www.postgresql.org/docs/18/explicit-locking.html#LOCKING-ROWS) last through transaction end. [SQLSTATE 23P01](https://www.postgresql.org/docs/18/errcodes-appendix.html) identifies exclusion violations. Use half-open timestamp ranges for adjacent appointments.
