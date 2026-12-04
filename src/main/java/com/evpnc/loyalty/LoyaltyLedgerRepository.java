package com.evpnc.loyalty;

import java.time.Instant;
import java.util.List;

/** Append-only persistence port for loyalty ledger entries. */
public interface LoyaltyLedgerRepository {

    /** Appends an immutable EARN or REDEEM entry and returns the persisted record. */
    LedgerEntry append(
            String accountId,
            String lotId,
            LedgerEntryType entryType,
            long pointsDelta,
            Instant expiresAt,
            Instant createdAt);

    /**
     * Returns active non-expired lots for an account ordered by earliest {@code expires_at}
     * via the {@code (account_id, expires_at)} index.
     */
    List<LoyaltyLedgerService.PointLot> findActiveLots(String accountId, Instant now);

    /** Returns all append-only ledger entries for an account ordered by {@code expires_at, id}. */
    List<LedgerEntry> findEntriesByAccount(String accountId);
}
