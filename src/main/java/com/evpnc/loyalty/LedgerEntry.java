package com.evpnc.loyalty;

import java.time.Instant;
import java.util.Objects;

/** Immutable append-only ledger entry persisted in {@code loyalty_ledger_entries}. */
public record LedgerEntry(
        Long id,
        String accountId,
        String lotId,
        LedgerEntryType entryType,
        long pointsDelta,
        Instant expiresAt,
        Instant createdAt) {

    public LedgerEntry {
        if (accountId == null || accountId.isBlank()) {
            throw new IllegalArgumentException("accountId must not be blank");
        }
        if (lotId == null || lotId.isBlank()) {
            throw new IllegalArgumentException("lotId must not be blank");
        }
        Objects.requireNonNull(entryType, "entryType must not be null");
        Objects.requireNonNull(expiresAt, "expiresAt must not be null");
        Objects.requireNonNull(createdAt, "createdAt must not be null");
        if (entryType == LedgerEntryType.EARN && pointsDelta <= 0) {
            throw new IllegalArgumentException("EARN entry must have positive pointsDelta");
        }
        if (entryType == LedgerEntryType.REDEEM && pointsDelta >= 0) {
            throw new IllegalArgumentException("REDEEM entry must have negative pointsDelta");
        }
    }
}
