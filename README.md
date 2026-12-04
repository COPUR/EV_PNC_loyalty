# EV_PNC_loyalty

Append-only EV charging loyalty ledger and gated customer-profile service that tracks earliest-expiring point lots (`O(log n)` min-heap), emits loyalty bonus events via transactional outbox semantics, and enforces fail-closed `L-02` / `RC-GRT-002` profiling opt-in consent.

## 1. Point of View and value pitch

- **Point of view:** Built for EV PnC product teams, finance controllers, compliance/DPO leads, and partner operators who need a ledger-grade loyalty engine where every point lot is auditable, idempotent, and cleanly separated from marketing or profiling consent.
- **Business value:** Drives repeat corridor charging utilization, off-peak load shifting, and coalition partner volume while protecting the platform against duplicate awards, account-takeover balance drain (KVKK Principle Decision 2026/266), unbundled-consent violations, and untracked IFRS 15 contract liability.
- **Product value:** Exposes deterministic earn/burn primitives (`HOLD -> COMMIT / RELEASE`), earliest-expiring lot consumption, read-only member tier status for chargers and trip planners, and clean `ev.loyalty.bonus-earned.v1` events without forcing consuming services to understand internal lot accounting.

## 2. Exposed services and contracts

The table below will be generated from (and validated against) the repository API manifest once the `PLT-76` two-repo CI pilot lands; CI fails on drift once enabled. Currently no `.api-manifest.yaml` / `api-manifest.yaml` exists on `main` (`PLT-70`), so entries below document the current repository state and planned contract surfaces faithfully.

| Service | Interface (REST / event / MCP) | Version | Exposure (public / partner / internal) | Spec (Swagger / OpenAPI / AsyncAPI / MCP) | ASP catalog |
|---|---|---|---|---|---|
| `loyalty-api` *(REST surface planned; OpenAPI 3.1 walking skeleton in `INV-2` / PR #3, not yet on `main`)* | REST | `0.1.0` | `internal` *(via `EV_PNC_payments` & `EV_PNC_api-gateway`)* | Pending `INV-2` merge & `PLT-76` manifest (`components_v2_1.csv`: [`loyalty-api`](https://github.com/COPUR/EV_PNC_docs/blob/main/docs/architecture/kafka-backend/tools/components_v2_1.csv)) | Pending `PLT-76` pilot & `PLT-80` (`COPUR/Api-Souq-Plus`) |
| `ev.loyalty.bonus-earned.v1` *(currently recorded in in-memory outbox snapshot; Kafka producer pending `LOY-02`/`LOY-03`)* | event (Kafka) | `v1` | `internal` *(consumed by `EV_PNC_api-gateway`, `EV_PNC_pilot-analytics`)* | Defined in [`topics.csv`](https://github.com/COPUR/EV_PNC_docs/blob/main/docs/architecture/kafka-backend/tools/topics.csv); AsyncAPI schema pending `PLT-71` / `PLT-75` | Pending `PLT-76` pilot & `PLT-80` (`COPUR/Api-Souq-Plus`) |

## 3. ASP registration (Api-Souq-Plus)

- **Manifest:** Pending `PLT-70` schema decision and `PLT-76` two-repo pilot (no manifest file on `main` yet).
- **Last registered:** Not yet registered — gated on `PLT-76` (`EV_PnC_Consent_contracts` + pilot runtime repo) and `PLT-80` (Souq.com branding check) for `COPUR/Api-Souq-Plus`. Do not hand-edit ASP badges or SHA metadata once automated sync is enabled.
- **How it stays current:** On every push to `main` and on every **release tag**, a GitHub App scoped to `COPUR/Api-Souq-Plus` (no cross-repo write PATs) will open or update a per-service shard PR. Re-import is idempotent (same commit SHA and specs produce no spurious diff); OpenAPI 3.x is stored as 3.1 (Swagger 2.0 converted to 3.1), breaking changes are tracked via `oasdiff`, and the README badge / last-registered version update happens in that registry PR or a small release PR.

## 4. Architecture Vision (BDAT)

- **Vision last reviewed:** `2026-12-04 Europe/Istanbul` — Business: pending `business-architect` review (`INV-9`); Data: pending `data-architect` review; Application: pending `application-architect` review; Technology: pending `technology-architect` & `cicd-devsecops` review. Next review due `2027-03-04` (90 days, Target-5 domain).
- **ADRs, specs and diagrams:**
  - Programme ADRs (`COPUR/EV_PNC_docs`): [`ADR-0006` Guest pricing](https://github.com/COPUR/EV_PNC_docs/blob/main/docs/adr/0006-guest-pricing.md), [`ADR-0010` Event contracts](https://github.com/COPUR/EV_PNC_docs/blob/main/docs/architecture/kafka-backend/adr/0010-event-contracts-and-topic-conventions.md), [`ADR-0011` Delivery guarantees & sagas](https://github.com/COPUR/EV_PNC_docs/blob/main/docs/architecture/kafka-backend/adr/0011-delivery-guarantees-and-sagas.md), [`ADR-0012` Runtime & frameworks](https://github.com/COPUR/EV_PNC_docs/blob/main/docs/architecture/kafka-backend/adr/0012-runtime-and-frameworks.md), [`ADR-0013` Personal data on the log](https://github.com/COPUR/EV_PNC_docs/blob/main/docs/architecture/kafka-backend/adr/0013-personal-data-on-the-log.md), [`ADR-0020` Türkiye dual-region K8s](https://github.com/COPUR/EV_PNC_docs/blob/main/docs/adr/0020-turkiye-dual-region-managed-k8s-hosting.md), [`ADR-0021` Zero-Python guardrail](https://github.com/COPUR/EV_PNC_docs/blob/main/docs/adr/0021-zero-python-enterprise-stack-guardrail.md), [`ADR-0022` Redis/outbox resilience](https://github.com/COPUR/EV_PNC_docs/blob/main/docs/adr/0022-redis-caching-pubsub-streams-tracing-resilience-guardrail.md), [`ADR-0023` Kafka Strimzi KRaft resilience](https://github.com/COPUR/EV_PNC_docs/blob/main/docs/adr/0023-kafka-strimzi-kraft-consumer-resilience-and-tracing-guardrail.md).
  - Consent & compliance references (`COPUR/EV_PnC_Consent_docs`): [`roaming-consent-spec.md`](https://github.com/COPUR/EV_PnC_Consent_docs/blob/main/specs/roaming-consent-spec.md), [`kvkk-legal-basis-matrix.md`](https://github.com/COPUR/EV_PnC_Consent_docs/blob/main/compliance/kvkk-legal-basis-matrix.md).
  - Loyalty RC register & depth pack: [`docs/loyalty-rc-register.md`](docs/loyalty-rc-register.md) (`INV-7` / `INV-8`).
  - Platform diagram: [`platform-c4-landscape.svg`](https://github.com/COPUR/EV_PNC_docs/blob/main/docs/architecture/diagrams/platform-c4-landscape.svg) and bounded-context topology below:

```mermaid
flowchart LR
    OCPI["EV_PNC_ocpi-emsp"] -->|"ev.roaming.cdr-received.v1"| LOY["EV_PNC_loyalty\n(LedgerAccount / EarnRules / Profile)"]
    PAY["EV_PNC_payments"] -->|"ev.payment.payment-state-changed.v1\n+ Sync REST holds/redemptions"| LOY
    PLN["EV_PNC_planner"] -->|"ev.trip.trip-state-changed.v1"| LOY
    CON["EV_PnC_Consent_registry / _decision"] -->|"ev.consent.grant-changed.v1\n(L-02 / RC-GRT-002 gate)"| LOY
    GW["EV_PNC_api-gateway"] -->|"REST /v1/loyalty/*"| LOY
    LOY -->|"ev.loyalty.bonus-earned.v1"| GW
    LOY -->|"ev.loyalty.bonus-earned.v1"| AN["EV_PNC_pilot-analytics"]
    LOY -->|"Redemption instrument + paymentId (V-01)"| INV["EV_PNC_invoicing"]
```

### 4.1 Business (owner: `business-architect`)

- **Current state:** Supports append-only in-memory point-lot earn, `O(log n)` earliest-expiring redemption, `ev.loyalty.bonus-earned.v1` outbox recording, and fail-closed `L-02` / `RC-GRT-002` opt-in profiling gating (`LoyaltyLedgerService`). Recursive depth pass (`INV-7`, `INV-8`) defines 9 subdomains, 28 `RC-LOY-*` rules (26 domain + 2 NFR), 6 personas/journeys, 11 KPIs, and an IFRS 15 / KVKK / UAE PDPL / İYS regulatory matrix in [`docs/loyalty-rc-register.md`](docs/loyalty-rc-register.md).
- **Target vision:** Full Target-5 loyalty economy covering declarative `EarnRules` (kWh/session/spend/TOU/location/streak/referral/capped stacking), two-phase `HOLD -> COMMIT/RELEASE` burn with `V-01` tax-instrument tagging, `BRONZE`–`PLATINUM` tiers readable at chargers, coalition settlement, IFRS 15 contract-liability & breakage snapshots, and KVKK Principle Decision 2026/266 risk-based verification.
- **Gaps:** Earn-rule table (`RC-LOY-ERN-004`), tiers (`RC-LOY-TIR-001..003`), IFRS 15 SSP/breakage reporting (`RC-LOY-FIN-001..002`), KVKK 2026/266 risk verification (`RC-LOY-FRD-001..002`), and open Counsel/Tax/PO decisions `OQ-LOY-01..06` ([`docs/loyalty-rc-register.md`](docs/loyalty-rc-register.md#open-questions-for-legal-counsel-tax-adviser--po-do-not-invent-answers)); squad ownership confirmation awaits `DEC-2` (`X-12` / `OQ-LOY-06`).

### 4.2 Data (owner: `data-architect`)

- **Current state:** In-memory only on `main` (`ConcurrentHashMap<String, PriorityQueue<PointLot>>`, opt-in set/counter maps, and `CopyOnWriteArrayList<BonusOutboxEvent>`). No PII is stored or emitted (`accountId` and `driverRef` are opaque strings per `ADR-0013` / `DP-5`).
- **Target vision:** PostgreSQL append-only ledger (`ISSUE`, `HOLD`, `COMMIT`, `RELEASE`, `EXPIRE`, `REVERSE`, `ADJUST`) with `(account_id, expires_at)` expiry-sweep index (`LOY-02`), transactional outbox table (`ADR-0022` Tier 1; Redis Pub/Sub strictly prohibited), IFRS 15 cohort SSP/breakage snapshot records in integer minor units (`DP-8`), pseudonymous erasure tombstoning (`driverRef` unlink while preserving statutory financial ledger entries), Türkiye dual-region residency (`ADR-0020`), and jurisdiction-isolated UAE PDPL consent bases (`RC-LOY-NFR-002`).
- **Gaps:** PostgreSQL persistence & `(account_id, expires_at)` migration open on `INV-6` (`LOY-02`, PR #1); cohort SSP/breakage schema (`RC-LOY-FIN-001..002`); formal retention/tombstone runbook and `OQ-LOY-01..02` legal sign-off.

### 4.3 Application (owner: `application-architect`)

- **Current state:** Minimal Spring Boot application (`LoyaltyApplication`, `LoyaltyLedgerService`) implementing earliest-expiring min-heap redemption and fail-closed `L-02` / `RC-GRT-002` opt-in profiling on `main`. No HTTP controller or Kafka consumer adapters exist on `main` yet.
- **Target vision:** API-first `loyalty-api` (`/v1/loyalty/*`) with idempotent two-phase `HOLD -> COMMIT/RELEASE` on `(accountId, paymentId, operationType)`, transactional outbox publisher for `ev.loyalty.bonus-earned.v1`, Kafka consumers (`ev.roaming.cdr-received.v1`, `ev.payment.payment-state-changed.v1`, `ev.trip.trip-state-changed.v1`) using `AckMode.MANUAL_IMMEDIATE`, `CooperativeStickyAssignor`, `@RetryableTopic`, DLT (`ADR-0023`), W3C `traceparent` propagation, and KVKK 2026/266 risk-verified edge guards (`RC-LOY-FRD-001`).
- **Gaps:** OpenAPI 3.1 walking skeleton open on `INV-2` (PR #3); Kafka consumers (`INV-5` / `LOY-03`) blocked until `PLT-1` (`X-02`); `LoyaltyLedgerService` concurrency/balance-snapshot hardening & `EarnRules` / tier / fraud evaluators pending post-`DEC-2` delivery cards.

### 4.4 Technology (owner: `technology-architect`; `cicd-devsecops` for the pipeline)

- **Current state:** `build.gradle` sets `JavaLanguageVersion.of(26)` with Spring Boot `4.1.2` and `io.spring.dependency-management` `1.1.7`; Gradle wrapper `9.8.2` (`gradle-wrapper.properties`); zero Python (`ADR-0021`). `Dockerfile` uses pinned `eclipse-temurin:25-jre-alpine` and non-root `USER 10001`. GitHub workflows: `ci.yml` (`temurin` Java `"26"`, `./gradlew clean check --no-daemon`), `auditor.yml` (`ci-auditor.yml` + `ci-approver.yml` pinned `@f00e29f8dac1ac64220e071509e8bd3d220c6e66`, `forbid-python: true`), and `review.yml` (`ci-reviewer.yml` pinned `@36e19a311ccfc7b4b09befa247e1b9a1ea86e251`).
- **Target vision:** `ADR-0012` rev 0.5 aligned Java / Spring Boot runtime and matching container base-image/bytecode release pin, Checkstyle + JaCoCo quality gates on CI, PostgreSQL + Strimzi 1.3.1 / Apache Kafka 4.3.2 KRaft infrastructure (`ADR-0020`, `ADR-0023`), `PLT-76` automated README/manifest drift check, and idempotent `COPUR/Api-Souq-Plus` registration via scoped GitHub App.
- **Gaps:** Resolve runtime alignment between `build.gradle` (`26`), `Dockerfile` (`eclipse-temurin:25-jre-alpine`), and policy bytecode release target (`21` unless `ADR-0012` rev 0.5 explicit Java 26 approval is linked — tracked on `INV-2` PR #3); Checkstyle/JaCoCo CI gate open in `INV-2` PR #3; `PLT-76` manifest/ASP CI sync not yet wired.

## 5. Domain position, rules, KPIs and compliance

- **Domain position:** `Loyalty (incl. profile)` / `Earn, burn, tiers, expiry, breakage, fraud, consent, coalition & roaming` / `Append-only ledger & gated customer profile` (`DOM-7`, Supporting on DDD board; designated Target-5 first instance).
  - **Neighbours:** `EV_PNC_ocpi-emsp` (upstream supplier → Conformist via `ev.roaming.cdr-received.v1`), `EV_PNC_payments` (event supplier via `ev.payment.payment-state-changed.v1` + sync REST client of `loyalty-api`), `EV_PNC_planner` (upstream supplier via `ev.trip.trip-state-changed.v1` + consumer of tier view), `EV_PnC_Consent_registry` / `_decision` (supplier via `ev.consent.grant-changed.v1` / `RC-GRT-002`), `EV_PNC_invoicing` (downstream tax/invoice peer on `paymentId` + `redemptionInstrument` under `V-01`), `EV_PNC_api-gateway` (downstream REST edge + `ev.loyalty.bonus-earned.v1` consumer), `EV_PNC_pilot-analytics` (downstream KPI sink).
- **Key business rules (`28` `RC-LOY-*` rules + `L-02` / `RC-GRT-002` — see [`docs/loyalty-rc-register.md`](docs/loyalty-rc-register.md#4-rc-loy--requirement-register-testable-business-rules)):**
  - `RC-LOY-MEM-001` / `RC-LOY-MEM-002`: Opaque `accountId` / `driverRef` (zero PII on logs/Kafka) and strict separation of contract-performance ledgering from unbundled `loyalty.profiling` (`L-02` / `RC-GRT-002`) and İYS/PDPL marketing consent.
  - `RC-LOY-ERN-001..003`: Idempotent earn strictly from settled/accepted sessions, captured payments, or verified trips with anti-double-earn rules.
  - `RC-LOY-BRN-001..004`: Two-phase `HOLD -> COMMIT/RELEASE` idempotent on `(accountId, paymentId, operationType)`, earliest-expiring partial burn, and mandatory `redemptionInstrument` tagging for `V-01`.
  - `RC-LOY-EXP-001..002`: Strictly append-only ledger (`EXPIRE` events distinct from customer `COMMIT` burn; expired lots never redeemed).
  - `RC-LOY-FIN-001..002`: IFRS 15.B42 / Example 52 cohort SSP allocation in minor units and breakage true-up respecting escheatment checks (`OQ-LOY-02`).
  - `RC-LOY-FRD-001..002`: Risk-based verification on enrol/earn/burn/discount (no phone/card-number-only POS actions per KVKK Decision 2026/266) and velocity/ATO quarantine.
  - `RC-LOY-INS-001` & `RC-LOY-NFR-001..002`: Fail-closed profiling gate on withdrawal/missing consent, PostgreSQL + transactional outbox + Kafka manual-ack/DLT resilience (`ADR-0022/0023`), and Türkiye/UAE residency isolation (`ADR-0020`).
- **KPIs:** Active Members (30d/90d), Earn per kWh & per Session, Trailing 12m Burn Rate, Breakage Rate, IFRS 15 Contract Liability Outstanding, Redemption Mix, Time-to-First-Earn/Burn, Tier Distribution & Churn, Fraud & Verification Block Rate, Consent Opt-In & Withdrawal Rate, Campaign & TOU Lift — full formulas, grains, and owners in [`docs/loyalty-rc-register.md`](docs/loyalty-rc-register.md#6-kpi-dictionary).
- **Regulatory notes:** Governed by Türkiye KVKK Law No. 6698 (Art. 5/2(c) core ledger vs Art. 5/1 explicit profiling consent), KVKK Principle Decision 2026/266 (Official Gazette 28 Feb 2026), ETK/İYS for commercial electronic messages, GDPR (for EU/EEA corridor drivers), UAE PDPL (Federal Decree-Law 45/2021 Art. 5, 6, 17 with isolated consent bases and AR/EN notices), and IFRS 15 (material right & breakage). Unresolved legal/tax/PO determinations are explicitly tracked without invention in [`OQ-LOY-01..06`](docs/loyalty-rc-register.md#open-questions-for-legal-counsel-tax-adviser--po-do-not-invent-answers) (`SEC-2`, Legal Counsel, Tax Adviser `V-01`, PO).
- **Requirements:** [`docs/loyalty-rc-register.md`](docs/loyalty-rc-register.md) (`RC-LOY-*` + `L-02` / `RC-GRT-002`, `OQ-LOY-01..06`) and [`BACKLOG.md`](BACKLOG.md) (`X-12`, `LOY-01..03`, `INV-5..9`).
- **Business-depth rating:** `4 / 5` (Target `5 / 5`) — last reviewed `2026-12-04 Europe/Istanbul` by `business-architect` (`INV-7` / `INV-8`; `README.md` PoV & BDAT layer-owner reviews pending under `INV-9`). Next pass due `2027-03-04` (90 days) or upon closure of `DEC-2` (`X-12`), `V-01`, `INV-6` (`LOY-02`), `INV-5` (`LOY-03`), `INV-9`, and `OQ-LOY-01..06`.

## Verification

```bash
./gradlew clean check --no-daemon
```

## License

Apache-2.0.
