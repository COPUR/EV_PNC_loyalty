# EV_PNC_loyalty — Backlog

**Requirement register (`INV-7` / `INV-8`):** [`docs/loyalty-rc-register.md`](docs/loyalty-rc-register.md) (28 `RC-LOY-*` rules + `L-02` / `RC-GRT-002`, 6 personas/journeys, 11 KPIs, regulatory matrix, and open counsel/tax/PO gates `OQ-LOY-01..06`).

## Core & Wave 2 Delivery Items

- [x] **X-12 / LOY-01 (`L-02`, `L-07`, `RC-LOY-EXP-001..002`, `RC-LOY-BRN-002`, `RC-LOY-INS-001`)**: Append-only in-memory ledger, `O(log n)` earliest-expiring min-heap redemption, opt-in profiling gate, `ev.loyalty.bonus-earned.v1` outbox.
- [ ] **LOY-02 (`INV-6`, `RC-LOY-MEM-001`, `RC-LOY-BRN-002`, `RC-LOY-EXP-001..002`, `RC-LOY-NFR-001`)**: Persist PostgreSQL ledger entries with `(account_id, expires_at)` index and transactional outbox.
- [ ] **LOY-03 (`INV-5`, `RC-LOY-ERN-001..003`, `RC-LOY-PRT-001`, `RC-LOY-NFR-001`)**: Connect `ev.roaming.cdr-received.v1`, `ev.payment.payment-state-changed.v1`, and `ev.trip.trip-state-changed.v1` consumers with manual ack + `@RetryableTopic` + DLT (`ADR-0023`, blocked on `PLT-1` / `X-02`).

## Architecture, Depth & Governance Items (`EL-3` / `RC-LOY-*`)

- [x] **INV-7 / INV-8 (`EL-3.5`, `EL-3.6`)**: Author the Loyalty domain requirement register (`RC-LOY-MEM-*`, `RC-LOY-ERN-*`, `RC-LOY-BRN-*`, `RC-LOY-EXP-*`, `RC-LOY-TIR-*`, `RC-LOY-PRT-*`, `RC-LOY-FIN-*`, `RC-LOY-FRD-*`, `RC-LOY-INS-*`, `RC-LOY-NFR-*`), context map, personas/journeys, KPI dictionary, and regulatory matrix in [`docs/loyalty-rc-register.md`](docs/loyalty-rc-register.md).
- [ ] **INV-9 (`EL-3.7`)**: Add 5-section PoV / ASP / BDAT Architecture Vision to [`README.md`](README.md), wire `RC-LOY-*` register links here, and complete `business-architect` + BDAT layer-owner reviews.
- [ ] **Post-`DEC-2` Domain Depth Extensions (`docs/loyalty-rc-register.md` §4 & §7)**:
  - `RC-LOY-ERN-004..005`: Declarative `EarnRules` table (kWh/session/spend/TOU/location/streak/referral/capped stacking) and `programType=SUBSCRIPTION` IFRS 15 tag.
  - `RC-LOY-BRN-001, 003, 004`: Two-phase `HOLD -> COMMIT/RELEASE` sync `loyalty-api` + `redemptionInstrument` tax tagging (`V-01`, `OQ-LOY-03`).
  - `RC-LOY-EXP-003..004`: `T-30d`/`T-7d` service expiry alerts and operator-audited `ADJUST_GOODWILL` (`OQ-LOY-01`).
  - `RC-LOY-TIR-001..003`: Rolling-window `BRONZE`/`SILVER`/`GOLD`/`PLATINUM` tier engine and read-only charger/planner status projection.
  - `RC-LOY-PRT-002`: Partner burn authority, exposure caps, and gross coalition liability tracking.
  - `RC-LOY-FIN-001..002`: IFRS 15.B42 / Example 52 cohort SSP allocation, breakage true-up snapshots, and `EXPIRE` vs `REDEEM` split (`OQ-LOY-02`).
  - `RC-LOY-FRD-001..002`: KVKK Principle Decision 2026/266 risk-based verification (`OQ-LOY-04`) and velocity/ATO quarantine controls.
  - Open Counsel / Tax / PO decisions: `OQ-LOY-01..06` (`SEC-2`, Tax Adviser `V-01`, `SEC`, PO `DEC-2` / `X-12`).
