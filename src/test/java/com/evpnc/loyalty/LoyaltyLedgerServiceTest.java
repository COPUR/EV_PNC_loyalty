package com.evpnc.loyalty;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import org.junit.jupiter.api.Test;

class LoyaltyLedgerServiceTest {
    @Test
    void spendsEarliestExpiringLotsFirstAndSkipsExpired() {
        LoyaltyLedgerService svc = new LoyaltyLedgerService();
        Instant now = Instant.parse("2026-11-30T10:00:00Z");
        svc.earnPoints("acc-1", "expired", 100, now.minusSeconds(60));
        svc.earnPoints("acc-1", "later", 200, now.plusSeconds(7200));
        svc.earnPoints("acc-1", "sooner", 50, now.plusSeconds(3600));

        assertEquals(75, svc.redeemEarliestExpiring("acc-1", 75, now));
        assertEquals(175, svc.redeemEarliestExpiring("acc-1", 500, now));
        assertEquals(3, svc.outboxSnapshot().size());
    }

    @Test
    void profilingSignalsStrictlyGatedByOptIn() {
        LoyaltyLedgerService svc = new LoyaltyLedgerService();
        assertFalse(svc.recordProfileSignal("drv-9"));
        svc.setProfilingOptIn("drv-9", true);
        assertTrue(svc.recordProfileSignal("drv-9"));
        assertEquals(1, svc.profileSignalCount("drv-9"));
        svc.setProfilingOptIn("drv-9", false);
        assertEquals(0, svc.profileSignalCount("drv-9"));
        assertFalse(svc.isProfilingOptedIn("drv-9"));
    }

    @Test
    void validatesEarnRedeemBalanceAndIdempotencyEdgeCases() {
        LoyaltyLedgerService svc = new LoyaltyLedgerService();
        Instant now = Instant.parse("2026-12-04T10:00:00Z");

        assertThrows(IllegalArgumentException.class, () -> svc.earnPoints("acc-2", "lot-0", 0, now));
        assertEquals(0, svc.balanceOf("missing-acc", now));
        assertEquals(0, svc.redeemEarliestExpiring("missing-acc", 10, now));
        assertEquals(0, svc.redeemEarliestExpiring("acc-2", 0, now));

        svc.earnPoints("acc-2", "lot-1", 150, now.plusSeconds(600));
        assertEquals(150, svc.balanceOf("acc-2", now));

        LoyaltyLedgerService.RedemptionResult first = svc.redeemWithIdempotency("acc-2", "k-1", 60, now);
        assertEquals(60, first.redeemedPoints());
        assertEquals(90, first.remainingBalance());

        LoyaltyLedgerService.RedemptionResult replay = svc.redeemWithIdempotency("acc-2", "k-1", 60, now);
        assertEquals(first.redemptionId(), replay.redemptionId());

        assertThrows(LoyaltyLedgerService.IdempotencyConflictException.class,
                () -> svc.redeemWithIdempotency("acc-2", "k-1", 70, now));
        assertThrows(IllegalArgumentException.class,
                () -> svc.redeemWithIdempotency("acc-2", " ", 10, now));
        assertThrows(IllegalArgumentException.class,
                () -> svc.redeemWithIdempotency(" ", "k-2", 10, now));
        assertThrows(IllegalArgumentException.class,
                () -> svc.redeemWithIdempotency("acc-2", "k-2", 0, now));
    }
}
