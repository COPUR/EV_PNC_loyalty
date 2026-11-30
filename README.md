# EV_PNC_loyalty

Java 26 + Spring Boot 4.1.2 (Gradle `9.8.2`, zero Kotlin per `ADR-0012 rev 0.4`) append-only loyalty ledger with `O(log n)` earliest-expiring min-heap redemption, strict `L-02` / `RC-GRT-002` opt-in customer profiling gate, and `ev.loyalty.bonus-earned.v1` transactional outbox (`X-12` Wave 2 commercial repository).

## Verification
```bash
./gradlew clean check --no-daemon
```

Apache-2.0.
