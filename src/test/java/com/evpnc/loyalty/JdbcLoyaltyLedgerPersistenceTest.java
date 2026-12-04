package com.evpnc.loyalty;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.ResultSet;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import javax.sql.DataSource;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;
import org.springframework.jdbc.datasource.init.ScriptUtils;

class JdbcLoyaltyLedgerPersistenceTest {

    private static final String MIGRATION_PATH = "db/migration/V1__create_loyalty_ledger_entries.sql";

    private DataSource createMigratedPostgresModeDataSource() throws Exception {
        String dbName = "loyalty_ledger_" + UUID.randomUUID().toString().replace("-", "");
        String url = "jdbc:h2:mem:" + dbName
                + ";MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DEFAULT_NULL_ORDERING=HIGH;DB_CLOSE_DELAY=-1";
        DataSource dataSource = new SingleConnectionDataSource(url, true);
        try (Connection connection = dataSource.getConnection()) {
            ScriptUtils.executeSqlScript(connection, new ClassPathResource(MIGRATION_PATH));
        }
        return dataSource;
    }

    @Test
    void migrationCreatesAccountExpiresCompositeIndex() throws Exception {
        DataSource dataSource = createMigratedPostgresModeDataSource();
        Map<Short, String> indexedColumns = new TreeMap<>();

        try (Connection connection = dataSource.getConnection()) {
            DatabaseMetaData metaData = connection.getMetaData();
            try (ResultSet rs = metaData.getIndexInfo(null, null, "loyalty_ledger_entries", false, false)) {
                while (rs.next()) {
                    String indexName = rs.getString("INDEX_NAME");
                    String columnName = rs.getString("COLUMN_NAME");
                    if ("idx_loyalty_ledger_entries_account_expires".equalsIgnoreCase(indexName)
                            && columnName != null) {
                        short position = rs.getShort("ORDINAL_POSITION");
                        indexedColumns.put(position, columnName.toLowerCase(Locale.ROOT));
                    }
                }
            }
        }

        assertEquals(List.of("account_id", "expires_at"), List.copyOf(indexedColumns.values()));
    }

    @Test
    void persistsAppendOnlyEntriesAndSurvivesServiceRestart() throws Exception {
        DataSource dataSource = createMigratedPostgresModeDataSource();
        JdbcLoyaltyLedgerRepository repository = new JdbcLoyaltyLedgerRepository(new JdbcTemplate(dataSource));
        LoyaltyLedgerService serviceBeforeRestart = new LoyaltyLedgerService(repository);

        Instant now = Instant.parse("2026-11-30T10:00:00Z");
        serviceBeforeRestart.earnPoints("acc-1", "expired", 100, now.minusSeconds(60));
        serviceBeforeRestart.earnPoints("acc-1", "later", 200, now.plusSeconds(7200));
        serviceBeforeRestart.earnPoints("acc-1", "sooner", 50, now.plusSeconds(3600));
        serviceBeforeRestart.earnPoints("acc-2", "isolated", 90, now.plusSeconds(1800));

        assertEquals(75, serviceBeforeRestart.redeemEarliestExpiring("acc-1", 75, now));
        assertEquals(4, serviceBeforeRestart.outboxSnapshot().size());

        // Simulate restart with a fresh service backed by the same database
        LoyaltyLedgerService serviceAfterRestart = new LoyaltyLedgerService(repository);
        List<LoyaltyLedgerService.PointLot> activeAfterFirstRedeem = repository.findActiveLots("acc-1", now);
        assertEquals(1, activeAfterFirstRedeem.size());
        assertEquals("later", activeAfterFirstRedeem.get(0).lotId());
        assertEquals(175, activeAfterFirstRedeem.get(0).remainingPoints());

        assertEquals(175, serviceAfterRestart.redeemEarliestExpiring("acc-1", 500, now));
        assertEquals(0, serviceAfterRestart.redeemEarliestExpiring("acc-1", 10, now));
        assertEquals(90, serviceAfterRestart.redeemEarliestExpiring("acc-2", 90, now));

        List<LedgerEntry> acc1Entries = serviceAfterRestart.ledgerEntries("acc-1");
        assertEquals(6, acc1Entries.size());
        for (LedgerEntry entry : acc1Entries) {
            assertNotNull(entry.id());
            assertEquals("acc-1", entry.accountId());
        }
        long netNonExpired = acc1Entries.stream()
                .filter(e -> e.expiresAt().isAfter(now))
                .mapToLong(LedgerEntry::pointsDelta)
                .sum();
        assertEquals(0, netNonExpired);
    }

    @Test
    void enforcesAppendOnlySignConstraintsInDomainAndDatabase() throws Exception {
        DataSource dataSource = createMigratedPostgresModeDataSource();
        JdbcTemplate jdbcTemplate = new JdbcTemplate(dataSource);
        Instant expiresAt = Instant.parse("2026-12-05T10:00:00Z");
        Instant createdAt = Instant.parse("2026-12-03T10:00:00Z");

        assertThrows(
                IllegalArgumentException.class,
                () -> new LedgerEntry(null, "acc-1", "lot-1", LedgerEntryType.EARN, -10, expiresAt, createdAt));
        assertThrows(
                IllegalArgumentException.class,
                () -> new LedgerEntry(null, "acc-1", "lot-1", LedgerEntryType.REDEEM, 10, expiresAt, createdAt));

        assertThrows(
                DataAccessException.class,
                () -> jdbcTemplate.update(
                        "INSERT INTO loyalty_ledger_entries "
                                + "(account_id, lot_id, entry_type, points_delta, expires_at, created_at) "
                                + "VALUES (?, ?, ?, ?, ?, ?)",
                        "acc-1",
                        "lot-bad",
                        "EARN",
                        -10L,
                        OffsetDateTime.ofInstant(expiresAt, ZoneOffset.UTC),
                        OffsetDateTime.ofInstant(createdAt, ZoneOffset.UTC)));
    }
}
