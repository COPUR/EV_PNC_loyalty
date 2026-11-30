package com.evpnc.loyalty;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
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
    }
}
