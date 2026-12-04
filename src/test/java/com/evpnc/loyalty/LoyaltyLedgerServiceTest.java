package com.evpnc.loyalty;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.concurrent.atomic.AtomicReference;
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

    @Test
    void auditsRedemptionsInOutboxAndBoundsIdempotencyAndOutboxCapacity() {
        AtomicReference<Instant> clockNow = new AtomicReference<>(Instant.parse("2026-12-04T10:00:00Z"));
        Clock mutableClock = new Clock() {
            @Override
            public ZoneOffset getZone() {
                return ZoneOffset.UTC;
            }

            @Override
            public Clock withZone(java.time.ZoneId zone) {
                return this;
            }

            @Override
            public Instant instant() {
                return clockNow.get();
            }
        };

        LoyaltyLedgerService svc = new LoyaltyLedgerService(
                mutableClock,
                Duration.ofMinutes(10),
                2,
                3
        );

        svc.earnPoints("acc-3", "lot-1", 500, clockNow.get().plusSeconds(3600));
        assertEquals(1, svc.outboxSnapshot().size());
        assertEquals(clockNow.get(), svc.outboxSnapshot().get(0).occurredAt());

        LoyaltyLedgerService.RedemptionResult r1 = svc.redeemWithIdempotency("acc-3", "k-1", 50, clockNow.get());
        assertEquals(50, r1.redeemedPoints());
        assertEquals(2, svc.outboxSnapshot().size());
        assertEquals("ev.loyalty.bonus-redeemed.v1", svc.outboxSnapshot().get(1).topic());
        assertEquals(-50, svc.outboxSnapshot().get(1).earnedPoints());

        // Idempotent replay must not emit a duplicate outbox audit event
        LoyaltyLedgerService.RedemptionResult r1Replay =
                svc.redeemWithIdempotency("acc-3", "k-1", 50, clockNow.get());
        assertEquals(r1.redemptionId(), r1Replay.redemptionId());
        assertEquals(2, svc.outboxSnapshot().size());

        // Fill capacity (2) and outbox (max 3 -> oldest evicted on 4th event)
        svc.redeemWithIdempotency("acc-3", "k-2", 25, clockNow.get());
        svc.redeemWithIdempotency("acc-3", "k-3", 25, clockNow.get());
        assertEquals(3, svc.outboxSnapshot().size());
        assertEquals("ev.loyalty.bonus-redeemed.v1", svc.outboxSnapshot().get(0).topic());

        // After TTL expires, k-1 is evicted and re-executing generates a fresh redemptionId
        Instant afterTtl = clockNow.get().plus(Duration.ofMinutes(11));
        LoyaltyLedgerService.RedemptionResult r1AfterTtl =
                svc.redeemWithIdempotency("acc-3", "k-1", 50, afterTtl);
        assertFalse(r1.redemptionId().equals(r1AfterTtl.redemptionId()));
    }
}
