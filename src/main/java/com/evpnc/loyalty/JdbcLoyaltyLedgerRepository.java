package com.evpnc.loyalty;

import java.sql.PreparedStatement;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Objects;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Repository;

/**
 * PostgreSQL JDBC implementation of {@link LoyaltyLedgerRepository}.
 *
 * <p>All mutations are strictly append-only inserts into {@code loyalty_ledger_entries}.
 * Active lot queries filter on {@code (account_id, expires_at)} to use
 * {@code idx_loyalty_ledger_entries_account_expires}.
 */
@Repository
public class JdbcLoyaltyLedgerRepository implements LoyaltyLedgerRepository {

    private static final String INSERT_SQL = """
            INSERT INTO loyalty_ledger_entries (
                account_id, lot_id, entry_type, points_delta, expires_at, created_at
            ) VALUES (?, ?, ?, ?, ?, ?)
            """;

    private static final String FIND_ACTIVE_LOTS_SQL = """
            SELECT lot_id, SUM(points_delta) AS remaining_points, expires_at
            FROM loyalty_ledger_entries
            WHERE account_id = ? AND expires_at > ?
            GROUP BY lot_id, expires_at
            HAVING SUM(points_delta) > 0
            ORDER BY expires_at ASC, lot_id ASC
            """;

    private static final String FIND_ENTRIES_BY_ACCOUNT_SQL = """
            SELECT id, account_id, lot_id, entry_type, points_delta, expires_at, created_at
            FROM loyalty_ledger_entries
            WHERE account_id = ?
            ORDER BY expires_at ASC, id ASC
            """;

    private final JdbcTemplate jdbcTemplate;

    public JdbcLoyaltyLedgerRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = Objects.requireNonNull(jdbcTemplate, "jdbcTemplate must not be null");
    }

    @Override
    public LedgerEntry append(
            String accountId,
            String lotId,
            LedgerEntryType entryType,
            long pointsDelta,
            Instant expiresAt,
            Instant createdAt) {
        LedgerEntry validated = new LedgerEntry(
                null, accountId, lotId, entryType, pointsDelta, expiresAt, createdAt);
        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbcTemplate.update(connection -> {
            PreparedStatement ps = connection.prepareStatement(INSERT_SQL, new String[] {"id"});
            ps.setString(1, validated.accountId());
            ps.setString(2, validated.lotId());
            ps.setString(3, validated.entryType().name());
            ps.setLong(4, validated.pointsDelta());
            ps.setObject(5, OffsetDateTime.ofInstant(validated.expiresAt(), ZoneOffset.UTC));
            ps.setObject(6, OffsetDateTime.ofInstant(validated.createdAt(), ZoneOffset.UTC));
            return ps;
        }, keyHolder);
        Number generatedKey = keyHolder.getKey();
        Long id = generatedKey != null ? generatedKey.longValue() : null;
        return new LedgerEntry(
                id,
                validated.accountId(),
                validated.lotId(),
                validated.entryType(),
                validated.pointsDelta(),
                validated.expiresAt(),
                validated.createdAt());
    }

    @Override
    public List<LoyaltyLedgerService.PointLot> findActiveLots(String accountId, Instant now) {
        if (accountId == null || accountId.isBlank()) {
            throw new IllegalArgumentException("accountId must not be blank");
        }
        Objects.requireNonNull(now, "now must not be null");
        return jdbcTemplate.query(
                FIND_ACTIVE_LOTS_SQL,
                ps -> {
                    ps.setString(1, accountId);
                    ps.setObject(2, OffsetDateTime.ofInstant(now, ZoneOffset.UTC));
                },
                (rs, rowNum) -> new LoyaltyLedgerService.PointLot(
                        rs.getString("lot_id"),
                        rs.getLong("remaining_points"),
                        rs.getObject("expires_at", OffsetDateTime.class).toInstant()));
    }

    @Override
    public List<LedgerEntry> findEntriesByAccount(String accountId) {
        if (accountId == null || accountId.isBlank()) {
            throw new IllegalArgumentException("accountId must not be blank");
        }
        return jdbcTemplate.query(
                FIND_ENTRIES_BY_ACCOUNT_SQL,
                ps -> ps.setString(1, accountId),
                (rs, rowNum) -> new LedgerEntry(
                        rs.getLong("id"),
                        rs.getString("account_id"),
                        rs.getString("lot_id"),
                        LedgerEntryType.valueOf(rs.getString("entry_type")),
                        rs.getLong("points_delta"),
                        rs.getObject("expires_at", OffsetDateTime.class).toInstant(),
                        rs.getObject("created_at", OffsetDateTime.class).toInstant()));
    }
}
