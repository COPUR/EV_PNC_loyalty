# EV_PNC_loyalty

Java 26 + Spring Boot 4.1.2 (Gradle `9.8.2`, zero Kotlin per `ADR-0012 rev 0.4`) append-only loyalty ledger with `O(log n)` earliest-expiring min-heap redemption, PostgreSQL append-only ledger persistence (`LOY-02`), strict `L-02` / `RC-GRT-002` opt-in customer profiling gate, and `ev.loyalty.bonus-earned.v1` transactional outbox (`X-12` Wave 2 commercial repository).

## PostgreSQL Ledger Persistence (`LOY-02`)

- Migration: [`src/main/resources/db/migration/V1__create_loyalty_ledger_entries.sql`](src/main/resources/db/migration/V1__create_loyalty_ledger_entries.sql)
- Table: `loyalty_ledger_entries` (append-only `EARN` with `points_delta > 0`, `REDEEM` with `points_delta < 0`)
- Composite index: `idx_loyalty_ledger_entries_account_expires` on `(account_id, expires_at)` for earliest-expiring active lot lookups
- Configuration: provide `SPRING_DATASOURCE_URL` (`jdbc:postgresql://...`), `SPRING_DATASOURCE_USERNAME`, and `SPRING_DATASOURCE_PASSWORD` via environment variables.

```mermaid
flowchart LR
    Svc["LoyaltyLedgerService"] -->|earnPoints / redeemEarliestExpiring| Repo["JdbcLoyaltyLedgerRepository"]
    Repo -->|"INSERT EARN (+delta) / REDEEM (-delta)"| Table[("PostgreSQL: loyalty_ledger_entries")]
    Repo -->|"WHERE account_id = ? AND expires_at > ?"| Index["Index (account_id, expires_at)"]
    Index --> Table
```

## Verification
```bash
./gradlew clean check --no-daemon
```

Apache-2.0.
