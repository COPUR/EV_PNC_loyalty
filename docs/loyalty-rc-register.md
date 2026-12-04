# Loyalty Domain Requirement Register (`RC-LOY-*`) & Recursive Depth Pack (`EL-3.5` / `EL-3.6`)

**Date:** 2026-12-04 (Europe/Istanbul)  
**Owners:** `business-architect` + Loyalty Domain Expert persona (`Invoicing squad`)  
**Status:** Candidate depth pack for PO / Engineering Lead review (Kaneo `INV-7`, `INV-8`, wired via `INV-9`) · **Not a legal, tax, or IFRS audit opinion.**  
**Source baseline:** `COPUR/EV_PNC_loyalty` (`main`), [`COPUR/EV_PnC_Consent_docs`](https://github.com/COPUR/EV_PnC_Consent_docs) ([`specs/roaming-consent-spec.md`](https://github.com/COPUR/EV_PnC_Consent_docs/blob/main/specs/roaming-consent-spec.md), [`compliance/kvkk-legal-basis-matrix.md`](https://github.com/COPUR/EV_PnC_Consent_docs/blob/main/compliance/kvkk-legal-basis-matrix.md)), [`COPUR/EV_PNC_docs`](https://github.com/COPUR/EV_PNC_docs) (`ADR-0006`, `ADR-0010..0013`, `ADR-0020..0023`, `topics.csv`, `components_v2_1.csv`).

---

## 1. Depth Rating & Exit Status

| Dimension | Baseline (pre-EL-3) | After `EL-3.5` + `EL-3.6` | Evidence / Remaining Gaps |
|---|---:|---:|---|
| Domain model (`M`) | 2 | 4 | 9 subdomains mapped to `LedgerAccount`, `EarnRules`, `Profile` aggregates & `topics.csv` |
| Business rules (`R`) | 2 | 4 | 28 testable `RC-LOY-*` rules (26 domain rules + 2 platform NFRs, plus `L-02` / `RC-GRT-002`) with failure/idempotency semantics |
| Personas & journeys (`P`) | 1 | 4 | 6 personas & 6 core operational/compliance journeys defined |
| KPIs (`K`) | 1 | 4 | 11-metric KPI dictionary with formula, grain, owner, source events |
| Regulatory (`G`) | 2 | 4 | KVKK + Decision 2026/266 + İYS + GDPR + UAE PDPL + IFRS 15 matrix; open counsel/tax items explicitly parked |
| RC register (`C`) | 2 | 4 | Full `RC-LOY-*` register cross-linked to `LOY-01..03`, `L-02/04/05/07/12`, `RC-GRT-002` |
| **Overall Depth Rating** | **2 / 5** | **4 / 5** (Target **5 / 5**) | **README PoV / BDAT:** 5-section [`README.md`](../README.md) & [`BACKLOG.md`](../BACKLOG.md) links opened under `INV-9` (`[EL-3.7]`); pending `business-architect` + BDAT layer-owner reviews |

**Next review due:** `2027-03-04` (90 days) or upon closure of `DEC-2` (`X-12`), `V-01`, `INV-6` (`LOY-02`), `INV-5` (`LOY-03`), `INV-9` (`[EL-3.7]`), and `OQ-LOY-01..06`, whichever comes first.

**Remaining gaps keeping rating at `4 / 5` (Target `5 / 5`; owners named):**
1. **`INV-9` (`[EL-3.7]`) README PoV / BDAT reviews:** PR opened with the 5-section [`README.md`](../README.md), [`BACKLOG.md`](../BACKLOG.md) links, and this register; awaiting `business-architect` narrative review plus Data / Application / Technology / CI-DevSecOps BDAT layer-owner sign-offs.
2. **`LOY-02` (`INV-6`, PR #1):** PostgreSQL persistence & `(account_id, expires_at)` index + transactional outbox — Owner: Invoicing squad.
3. **`LOY-03` (`INV-5`):** Kafka consumers (`ev.roaming.cdr-received.v1`, `ev.payment.payment-state-changed.v1`, `ev.trip.trip-state-changed.v1`) per `ADR-0023` — Owner: Invoicing squad (blocked until `PLT-1` / `X-02`).
4. **Open Counsel / Tax / PO gates (`OQ-LOY-01..06` in §7):** Owners: `SEC-2` / Legal Counsel, PO + Tax Adviser (`V-01`), `SEC` + PO.

---

## 2. Recursive Pass: Domain → Subdomain → Capability → Business Rules

**Domain:** `Loyalty` (including `customer-profile` module, Kaneo `DOM-7`, Supporting Subdomain; designated Target-5 first instance).  
**Owning Squad (interim):** `INV` (`X-12` / `DEC-2` pending PO ratification of `repos.mjs` assignment).

| # | Subdomain | Depth | Capabilities | Owning Aggregate | Inbound / Outbound Ports & Events | Mapped Rules (`RC-*`) |
|---|---|---:|---|---|---|---|
| 1 | **Membership & Identity** | 4 | Enrolment, opaque identity mapping, profiling/marketing opt-in flags, consent withdrawal handling | `Profile` / `LedgerAccount` | In: `ev.consent.grant-changed.v1` (via consent gate), `/v1/loyalty/profiles/{driverRef}/opt-in`; Out: `ProfileSignal` state | `RC-LOY-MEM-001..003`, `RC-GRT-002` |
| 2 | **Earn** | 4 | Session/CDR earn, payment-capture earn, trip-milestone earn, declarative `EarnRules` & TOU/location/streak/campaign multipliers, subscription tie-in flag | `EarnRules` / `LedgerAccount` | In: `ev.roaming.cdr-received.v1`, `ev.payment.payment-state-changed.v1`, `ev.trip.trip-state-changed.v1`; Out: `ev.loyalty.bonus-earned.v1` | `RC-LOY-ERN-001..005` |
| 3 | **Burn / Redemption** | 4 | Pre-checkout point hold (`RESERVE`), atomic `COMMIT` / `RELEASE`, partial burn, instrument tagging (wallet credit / session discount / subscription offset / partner reward) | `LedgerAccount` | In: Sync `loyalty-api` (`/v1/loyalty/accounts/{accountId}/holds`, `/redemptions`) from `EV_PNC_payments` & `api-gateway`; Out: `LedgerEntry` | `RC-LOY-BRN-001..004` |
| 4 | **Lot Inventory & Expiry** | 4 | Append-only lot ledger, earliest-expiring `O(log n)` redemption, automated expiry sweep, pre-expiry service alerts, controlled goodwill reinstatement | `LedgerAccount` | In: Scheduled expiry sweeper; Out: `EXPIRE` finance event, service notification trigger | `RC-LOY-EXP-001..004` |
| 5 | **Tiers & Benefits** | 4 | Rolling-window tier calculation (`BRONZE`/`SILVER`/`GOLD`/`PLATINUM`), charger/planner status projection, inactivity downgrade with notice | `Profile` / `LedgerAccount` | Out: Read-only tier status to `api-gateway` / `planner` / `ocpi-emsp` | `RC-LOY-TIR-001..003` |
| 6 | **Partnerships & Coalition** | 3 | Partner/roaming CDR earn tagging, partner burn authorization, gross liability & settlement tracking | `LedgerAccount` | In: Accepted hub/OCPI CDR (`ocpi-emsp`); Out: Partner settlement report | `RC-LOY-PRT-001..002` |
| 7 | **Finance & Contract Liability (IFRS 15)** | 3 | Lot-level SSP allocation, expected-redemption & breakage true-up snapshots, discount vs credit tax signal to invoicing | `LedgerAccount` | Out: Finance snapshot / `EXPIRE` & `REDEEM` events to `EV_PNC_invoicing` & accounting export | `RC-LOY-FIN-001..002` |
| 8 | **Fraud, Abuse & Risk Verification** | 3 | KVKK 2026/266 risk-based verification on enrol/earn/burn/discount, velocity & ATO circuit breakers, points-farming detection | `LedgerAccount` / `Profile` | In: Edge/auth context + velocity windows; Out: Fail-closed deny + security alert | `RC-LOY-FRD-001..002` |
| 9 | **Gated Insights** | 4 | Opt-in behavioural signal recording (`L-02` / `RC-GRT-002`), instant erasure/reset on withdrawal, KPI feed | `Profile` | In: `ev.trip.trip-state-changed.v1`, `ev.roaming.cdr-received.v1`, `ev.payment.payment-state-changed.v1`; Out: `pilot-analytics` | `RC-LOY-INS-001`, `RC-LOY-NFR-001..002` |

---

## 3. Context Map (`EV_PNC_loyalty`)

| Upstream / Downstream | Direction & Relationship | Contract / Channel | Notes |
|---|---|---|---|
| `EV_PNC_ocpi-emsp` | Upstream Supplier → `Loyalty` Conformist | `ev.roaming.cdr-received.v1` (`key=paymentId`) | Single writer of accepted CDRs (`DP-1`); includes roaming hub/CPO/kWh metadata |
| `EV_PNC_payments` | Bidirectional: Event Supplier + Sync Client (`loyalty-api`) | `ev.payment.payment-state-changed.v1`; Sync `/v1/loyalty/accounts/{id}/holds` & `/redemptions` | `payments` calls `loyalty-api` synchronously for bounded hold/redeem (`components_v2_1.csv`); `paymentId` is idempotency key |
| `EV_PNC_planner` | Upstream Supplier → `Loyalty` Conformist (and consumer of tier view) | `ev.trip.trip-state-changed.v1` (`key=tripId`) | Verified km / trip completion signals (profiling gated by `L-02`); optional tier priority hint |
| `EV_PNC_invoicing` | Downstream Customer / Tax Peer | Shared `paymentId` + redemption instrument metadata | Must align `SESSION_DISCOUNT` vs `WALLET_CREDIT` tax treatment under `V-01` |
| `EV_PnC_Consent_registry` / `_decision` | Supplier → `Loyalty` Consumer | `ev.consent.grant-changed.v1` / `RC-GRT-002` (`loyalty.profiling`) | Fail-closed profiling gate; ledger operation itself uses contract-performance basis |
| `EV_PNC_api-gateway` | Downstream Edge Client (`loyalty-api`) + Push Consumer | `/v1/loyalty/*` OpenAPI + `ev.loyalty.bonus-earned.v1` | Terminates OIDC JWT; pushes bonus/expiry notifications |
| `EV_PNC_pilot-analytics` | Downstream Sink | Reads `ev.loyalty.bonus-earned.v1` | Batch KPI-1..7 & campaign lift analytics |

---

## 4. `RC-LOY-*` Requirement Register (Testable Business Rules)

> Namespace note: `EV_PnC_Consent_docs` already uses `RC-CAT-*`, `RC-NOT-*`, `RC-GRT-*`, `RC-RCP-*`, `RC-SFG-*`, `RC-RGT-*`, `RC-REV-*`, `RC-GATE-*`, `RC-NFR-*`. Loyalty rules use `RC-LOY-*` and cross-link `RC-GRT-002` and `L-02/04/05/07/12`.

| RC ID | Subdomain | Rule / Normative Requirement | Idempotency / Fail-Closed Behaviour | Verification / Backlog Link |
|---|---|---|---|---|
| `RC-LOY-MEM-001` | Membership | All ledger accounts and events SHALL use opaque `accountId` and `driverRef` identifiers; zero PII (`VIN`, plate, TCKN, phone, email, card PAN) on Kafka or ledger rows (`ADR-0013`, `DP-5`). | Schema linter rejects `pii`-tagged fields; fail closed on missing `accountId`. | `X-09`, `LOY-02` |
| `RC-LOY-MEM-002` | Membership | Core ledger operation (enrol, balance, earn, burn, expiry notice) relies on contract performance; `loyalty.profiling` (`RC-GRT-002` / `L-02`) and commercial electronic marketing (İYS in TR; PDPL Art. 17 in UAE) SHALL be separate, unbundled, non-pre-ticked consents. | Missing consent defaults to `OPTED_OUT` (deny profiling/marketing, allow core charging & ledger). | `L-02`, `RC-GRT-002` |
| `RC-LOY-MEM-003` | Membership | Withdrawing `loyalty.profiling` or marketing consent SHALL halt profiling/nudges immediately without revoking earned tier, existing point balance, or charging access. | Idempotent opt-out mutation; profile counters cleared/frozen. | `LoyaltyLedgerServiceTest`, `L-02` |
| `RC-LOY-ERN-001` | Earn | Points SHALL be issued only from a settled, consented, identifiable session/CDR (`ev.roaming.cdr-received.v1`), captured payment (`CAPTURED`), or verified trip (`TripCompleted`). Failed/cancelled sessions and unlinked guest `AD_HOC_USER` sessions earn `0` points (unless an explicit guest-earn policy is approved; see `OQ-LOY-05`). | Missing/unverified source event -> no lot created; dead-letter invalid payloads per `ADR-0023`. | `LOY-03`, `L-04` |
| `RC-LOY-ERN-002` | Earn | One economic event SHALL produce at most one earn lot (`INSERT ... ON CONFLICT DO NOTHING` on `(source_type, ce_id)` / `paymentId`). | Duplicate Kafka redelivery is a safe no-op (`ADR-0023`). | `L-04`, `L-05`, `X-07` |
| `RC-LOY-ERN-003` | Earn | Energy delivered in one charging session SHALL NOT double-earn across both `cdr-received` and `payment-state-changed` unless the declarative `EarnRules` table explicitly defines orthogonal non-overlapping earn components. | Deterministic rule key `(paymentId, ruleId)` prevents duplicate awards. | `LOY-03` |
| `RC-LOY-ERN-004` | Earn | Declarative `EarnRules` table SHALL evaluate rules by effective timestamp (`EventTime`, `DP-8`) for: base kWh/session/spend rate, TOU/off-peak/low-carbon bonus, location boost, streak/first-charge, referral, and capped campaign multiplier stacking (explicit `maxMultiplierCap`). | Unknown/expired campaign rule -> fall back to base earn rule (never negative or unbounded multiplier). | Post-`DEC-2` rule-engine story |
| `RC-LOY-ERN-005` | Earn | Subscription tie-in bonuses or discounted monthly plans SHALL tag issued lots with `programType=SUBSCRIPTION` so finance can separate the IFRS 15 material right. | Missing `programType` rejected at rule validation. | Finance / IFRS 15 story |
| `RC-LOY-BRN-001` | Burn | Redemption SHALL use two-phase `HOLD` (with bounded TTL) -> `COMMIT` on capture/CDR or `RELEASE` on failed/cancelled start (`payments-server` sync port). | Timeout or failed start releases hold back to available balance; commit after expiry/release rejected (`409 ProblemDetail`). | `L-04`, `P2-04` |
| `RC-LOY-BRN-002` | Burn | Redemption SHALL consume earliest-expiring non-expired lots first (`(account_id, expires_at)` index / min-heap), supporting partial burn across multiple lots. | Requested > available unexpired -> either fail-closed `INSUFFICIENT_POINTS` or bounded partial burn per request flag (explicitly declared in API contract). | `LOY-01`, `LOY-02` |
| `RC-LOY-BRN-003` | Burn | Hold, commit, and release mutations SHALL be idempotent on `(accountId, paymentId, operationType)`. | Replay returns original outcome without double-debiting points. | `AP-6`, `DP-8` |
| `RC-LOY-BRN-004` | Burn | Every redemption SHALL record its `redemptionInstrument` (`WALLET_CREDIT`, `SESSION_DISCOUNT`, `SUBSCRIPTION_OFFSET`, `PARTNER_REWARD`) and minor-unit monetary equivalent (`Money`, `DP-8`) so `EV_PNC_invoicing` applies the approved `V-01` tax rule. | Unknown instrument fails validation (`400 ProblemDetail`). | `V-01`, `INV-1` |
| `RC-LOY-EXP-001` | Expiry | The ledger SHALL be strictly append-only (`ISSUE`, `HOLD`, `COMMIT`, `RELEASE`, `EXPIRE`, `REVERSE`, `ADJUST`); balances are derived or cached from immutable entries, never overwritten destructively. | Concurrent mutations serialized per `LedgerAccount` aggregate (`AP-4`). | `LOY-01`, `LOY-02` |
| `RC-LOY-EXP-002` | Expiry | Lots with `expires_at <= now` SHALL never be redeemed and SHALL emit a distinct `EXPIRE` ledger entry & finance event (never recorded as customer burn). | Expiry check enforced atomically inside commit/redeem transaction. | `LOY-01`, `LOY-02` |
| `RC-LOY-EXP-003` | Expiry | Upcoming expiry alerts SHALL trigger at configurable thresholds (`T-30d`, `T-7d`) as factual service notices (distinct from marketing nudges). | Suppressed if `accountId` opted out of notifications or balance is `0`. | Notification story |
| `RC-LOY-EXP-004` | Expiry | Expired points SHALL NOT be automatically reinstated; exception goodwill reinstatement requires `ADJUST_GOODWILL` reason code, operator role (`@PreAuthorize`), and audit trail. | Unauthorized adjustment returns `403`. | `AP-8` |
| `RC-LOY-TIR-001` | Tiers | Member tiers (`BRONZE`, `SILVER`, `GOLD`, `PLATINUM`) SHALL be computed from deterministic rolling-window thresholds (sessions, kWh, or minor-unit spend) stored as versioned policy data. | Recomputable from append-only ledger/session facts (`DP-7`). | Tier story |
| `RC-LOY-TIR-002` | Tiers | Current tier and charger/planner benefits (queue priority, reserved-bay eligibility) SHALL be exposed via read-only `loyalty-api` without implying EVSE/CPO or PSP ownership (`01-principles.md`). | Stale tier cache fails gracefully to `BRONZE` / standard queue (degrade visibly, `AP-7`). | `planner` / `ocpi-emsp` integration |
| `RC-LOY-TIR-003` | Tiers | Tier downgrades on inactivity SHALL occur only after a documented grace & notice window, and SHALL NOT be triggered by marketing consent withdrawal. | Notice timestamp required before downgrade transition. | Tier story |
| `RC-LOY-PRT-001` | Coalition | Roaming/partner earn SHALL occur only after hub/OCPI CDR acceptance (`ocpi-emsp`), and SHALL persist `hubId`, `cpoId`, `locationId`, `cdrId`, and `settlementId` on the earn lot. | Unaccepted/unmatched CDR -> hold/reject; no partner lot without `settlementId`. | `LOY-03` |
| `RC-LOY-PRT-002` | Coalition | Partner burn SHALL verify partner authority, enforce per-partner exposure caps, and record gross liability separate from proprietary points. | Exposure cap breach fails closed (`PARTNER_CAP_EXCEEDED`). | Coalition story |
| `RC-LOY-FIN-001` | Finance | Every earn lot SHALL carry cohort/SSP metadata (allocated minor-unit value per IFRS 15.B42 / Example 52) so finance can compute contract liability without altering original allocated SSP on true-up. | Integer minor units + ISO currency only (`DP-8`, never `double`/`float`). | IFRS 15 story |
| `RC-LOY-FIN-002` | Finance | Period-end true-up SHALL emit expected-redemption and breakage snapshots distinguishing `EXPIRE` vs `REDEEM`, respecting jurisdiction escheatment rules where applicable (`OQ-LOY-02`). | Breakage recognition blocked where escheatment applies (`OQ-LOY-02`). | Finance story |
| `RC-LOY-FRD-001` | Fraud / KVKK | Enrol, earn, burn, and discount flows SHALL enforce risk-based verification (authenticated OIDC session / OTP / signed token); transactions SHALL NOT succeed solely on a third party quoting a phone number, email, or card number (KVKK Principle Decision 2026/266). | Unverified third-party lookup/burn fails closed (`401`/`403`). | `SEC` + `api-gateway` |
| `RC-LOY-FRD-002` | Fraud / Abuse | Velocity limits, impossible-travel/collusive-session flags, and cross-partner arbitrage caps SHALL quarantine suspicious lots (`PENDING_REVIEW`) before burn eligibility. | Threshold breach fails closed on burn (`HOLD_FRAUD_REVIEW`) + alert. | Fraud story |
| `RC-LOY-INS-001` | Insights | Customer-profile trip/CDR/payment analytics (`Profile` aggregate) SHALL drop/ignore signals whenever `loyalty.profiling` (`L-02` / `RC-GRT-002`) is absent or revoked. | Fail closed on missing/uncertain consent (`AP-7`, `RC-GATE-002`). | `L-02`, `LoyaltyLedgerServiceTest` |
| `RC-LOY-NFR-001` | Platform NFR | Ledger state & events (`ev.loyalty.bonus-earned.v1`) SHALL persist in PostgreSQL + transactional outbox (`ADR-0022` Tier 1; Redis Pub/Sub strictly banned), consume with `AckMode.MANUAL_IMMEDIATE` + `CooperativeStickyAssignor` + `@RetryableTopic` + DLT (`ADR-0023`), and propagate W3C `traceparent`. | Dual-write prohibited; poison messages routed to DLT (`dlt_records`). | `LOY-02`, `LOY-03` |
| `RC-LOY-NFR-002` | Residency | Türkiye member/ledger/profiling personal data SHALL reside in Türkiye dual-region K8s (`ADR-0020`); UAE PDPL (Law 45/2021) launches SHALL run isolated UAE legal bases + AR/EN notices without assuming Turkish consent portability. | Cross-region transfer without verified safeguard fails closed (`RC-SFG-001..003`). | `ADR-0020`, `SEC-2` |

---

## 5. Personas & Journeys

| Persona | Goal | Pain Point | Key Capabilities Exercised |
|---|---|---|---|
| **P1: Registered Corridor EV Driver (TR)** | Earn predictable points on Istanbul–Bodrum trips and burn cleanly on charging without privacy surprises | Confusing rules, forced marketing SMS, points expiring silently | Membership, Earn (kWh/TOU), Burn (`HOLD`/`COMMIT`), Tiers, Service expiry alert |
| **P2: Tourist / Ad-hoc Guest Driver (EN/DE/NL)** | Fast transparent TL/kWh charging via `AD_HOC_USER` without forced loyalty signup (`TR-07`) | Bundled consent dark patterns, opaque pricing | Non-earning guest boundary (`OQ-LOY-05`), optional post-session clean opt-in |
| **P3: UAE / GCC EV Driver** | Bilingual AR/EN loyalty with instant direct-marketing opt-out (`PDPL Art. 17`) | Unclear data residency or bundled profiling | `RC-LOY-MEM-002/003`, `RC-LOY-NFR-002` |
| **P4: Roaming / Coalition Partner (CPO / Hub)** | Drive off-peak utilization (`TOU` / location boosts) with deterministic settlement | Double-earn disputes, unbacked burn liability | `RC-LOY-PRT-001..002`, `RC-LOY-ERN-004` |
| **P5: Finance & Tax Controller** | Auditable IFRS 15 contract liability, breakage true-up, and GİB-compliant invoice discounts | Unreconciled point balances, missing SSP/breakage data | `RC-LOY-FIN-001..002`, `RC-LOY-BRN-004`, `RC-LOY-EXP-001..002` |
| **P6: Fraud / DPO / Compliance Officer** | Prevent ATO balance drain & satisfy KVKK 2026/266 and Art. 7 erasure | Phone-number-only POS spoofing, PII leaking into Kafka logs | `RC-LOY-FRD-001..002`, `RC-LOY-MEM-001`, `RC-LOY-INS-001` |

**Core Journeys:**
1. **Enrol & Unbundled Consent:** Driver enrols -> ledger contract-performance notice accepted -> separate optional `loyalty.profiling` (`L-02` / `RC-GRT-002`) and İYS/marketing toggles (default off) -> KVKK/PDPL receipt stored.
2. **Session Earn (Idempotent):** `ocpi-emsp` publishes `ev.roaming.cdr-received.v1` -> `loyalty` deduplicates on `ce_id` -> evaluates `EarnRules` -> appends `PointLot` with `expires_at` + SSP metadata -> transactional outbox emits `ev.loyalty.bonus-earned.v1` -> `api-gateway` pushes notification.
3. **Burn at Checkout (`payments` Sync Hold -> Commit/Release):** Driver chooses burn instrument -> risk verification passes (`RC-LOY-FRD-001`) -> `payments` calls `loyalty-api` `POST /holds` (reserves earliest-expiring lots) -> payment captures -> `COMMIT` (or start fails -> `RELEASE`) -> redemption instrument passed to `invoicing` (`V-01`).
4. **Tier Progression & Charger Priority:** Rolling-window kWh/sessions cross Silver/Gold threshold -> `Profile` updates -> `planner`/`api-gateway` reads tier status; marketing consent withdrawal does not downgrade tier.
5. **Expiry & IFRS 15 True-up:** `T-30d`/`T-7d` service alert -> at `expires_at`, sweeper writes `EXPIRE` entry -> period-end job computes active liability + breakage snapshot.
6. **Opt-out / Erasure:** Driver revokes `loyalty.profiling` -> `Profile` stops recording trip/CDR signals (`RC-LOY-INS-001`); on erasure request, `driverRef` mapping is tombstoned while immutable financial ledger entries stay pseudonymous for statutory retention.

---

## 6. KPI Dictionary

| KPI | Formula / Definition | Grain | Owner | Source Event / Store |
|---|---|---|---|---|
| **Active Members (30d / 90d)** | Count of distinct `accountId` with >= 1 `ISSUE` or `COMMIT` entry in trailing 30/90 days | Daily / Tier / Region | Product (`INV`) | `LedgerEntry` (`EV_PNC_loyalty`) |
| **Earn per kWh & per Session** | `SUM(earned_points) / SUM(cdr_kwh)` and `/ COUNT(distinct session_id)` | Daily / Tariff / TOU / Tier | Product (`INV`) | `ev.loyalty.bonus-earned.v1` + `ev.roaming.cdr-received.v1` |
| **Trailing 12m Burn Rate** | `SUM(committed_points_12m) / SUM(issued_points_12m)` | Monthly / Cohort | Finance + Product | `LedgerEntry` |
| **Breakage Rate** | `(expired_points + expected_unredeemed_points) / issued_points` per cohort | Monthly / Quarter | Finance | `LedgerEntry` + IFRS 15 snapshot |
| **Contract Liability Outstanding** | `SUM(unredeemed_points * allocated_SSP_minor_units * expected_redemption_factor)` | Monthly / Currency | Finance | `LedgerAccount` / IFRS 15 job |
| **Redemption Mix** | Share of `COMMIT` value by `WALLET_CREDIT`, `SESSION_DISCOUNT`, `SUBSCRIPTION_OFFSET`, `PARTNER_REWARD` | Monthly | Product + Finance | `LedgerEntry` |
| **Time-to-First-Earn / Burn** | Median hours from enrolment to first `ISSUE` / first `COMMIT` | Weekly Cohort | Product | `LedgerAccount` |
| **Tier Distribution & Churn** | Member count & net upgrade/downgrade rate per tier | Monthly | Product | `Profile` |
| **Fraud & Verification Block Rate** | `blocked_or_quarantined_attempts / total_earn_burn_attempts` (ATO, velocity, 2026/266 failures) | Daily | Security (`SEC`) | Auth / Fraud audit log |
| **Consent Opt-In & Withdrawal Rate** | `%` of active members opted into `loyalty.profiling` & İYS; monthly withdrawal rate | Weekly | Compliance (`CON`/`SEC`) | `EV_PnC_Consent_registry` |
| **Campaign & TOU Lift** | Incremental sessions, kWh, and net margin vs control group (`CP-KPI-002`) | Per Campaign | Data (`TEL` `pilot-analytics`) | `ev.loyalty.bonus-earned.v1` + `pilot-analytics` |

---

## 7. Regulatory Matrix & Open Counsel / Tax Questions (Not Invented)

| Jurisdiction / Standard | Scope | Legal Basis / Requirement | Key Technical Control |
|---|---|---|---|
| **Türkiye KVKK (Law No. 6698)** | Core ledger, balance, expiry alerts | Art. 5/2(c) Contract performance | Opaque `driverRef`/`accountId`, Türkiye residency (`ADR-0020`), 30-day rights SLA |
| **Türkiye KVKK Principle Decision 2026/266** | Enrol, earn, burn, discount | Risk-based verification; no unverified phone/card lookup | `RC-LOY-FRD-001` (OIDC/OTP/signed token), velocity & ATO checks |
| **Türkiye KVKK Profiling (`L-02`)** | Personalized offers, trip/CDR profiling | Art. 5/1 Explicit, unbundled consent (`RC-GRT-002`) | `RC-LOY-INS-001` fail-closed gate; instant withdrawal without tier penalty |
| **Türkiye Commercial Electronic Messages (ETK / İYS)** | Promotional SMS, email, push marketing | Explicit opt-in + İYS registration (separate from KVKK) | Unbundled channel consent check before campaign send |
| **GDPR (EU/EEA tourists if in scope)** | EU drivers using corridor | Art. 6(1)(b) contract vs Art. 6(1)(a) explicit consent | Equal ease of withdrawal, data minimization (`DP-5`) |
| **UAE PDPL (Federal Decree-Law 45/2021)** | Future UAE / Api-Souq-Plus rollout | Art. 5–6 provable consent; Art. 17 absolute right to object to direct marketing/profiling | Jurisdiction-isolated consent bases + AR/EN privacy notices |
| **IFRS 15 (superseding IFRIC 13)** | Material-right points & breakage | Allocate transaction price by relative SSP; true up expected redemption without changing original SSP | `RC-LOY-FIN-001..002`, `EXPIRE` vs `REDEEM` event split |

### Open Questions for Legal Counsel, Tax Adviser & PO (Do Not Invent Answers)

| ID | Question | Impacted Rules | Owner |
|---|---|---|---|
| `OQ-LOY-01` | Does Turkish Consumer Protection Law (TKHK No. 6502) impose minimum expiry periods or restrictions on advertised point values? | `RC-LOY-EXP-002..004` | Legal Counsel (`SEC-2`) |
| `OQ-LOY-02` | Does escheatment / unclaimed-property remittance apply to unredeemed loyalty breakage in UAE mainland or target free zones, and which free-zone vs federal PDPL regime applies? | `RC-LOY-FIN-002`, `RC-LOY-NFR-002` | Legal Counsel + Finance (`SEC-2`) |
| `OQ-LOY-03` | Under `V-01`, is point redemption (`SESSION_DISCOUNT` vs `WALLET_CREDIT` vs `SUBSCRIPTION_OFFSET`) a VAT-base-reducing invoice discount or post-tax consideration in GİB e-Arşiv/e-Fatura? | `RC-LOY-BRN-004`, `EV_PNC_invoicing` | PO + Tax Adviser (`V-01`) |
| `OQ-LOY-04` | Which concrete verification factors per risk tier satisfy KVKK Principle Decision 2026/266 within the statutory 6-month window? | `RC-LOY-FRD-001` | `SEC` + Legal Counsel |
| `OQ-LOY-05` | Confirm pilot rule: `AD_HOC_USER` guest drivers (`TR-07`/`P2-04`) earn `0` points unless registered prior to session end (`business-architect` recommendation: yes, keep pilot simple). | `RC-LOY-ERN-001` | PO |
| `OQ-LOY-06` | Ratify `DEC-2` (`X-12`) and standing squad ownership (`INV` vs `PAY`) for `EV_PNC_loyalty` in `repos.mjs`. | Governance (`INV-2`) | PO |
