package com.evpnc.loyalty;

import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import org.springframework.stereotype.Service;

/**
 * Append-only loyalty ledger with earliest-expiring min-heap redemption (02-tech-stack §4)
 * and strict profiling opt-in gate (L-02 / RC-GRT-002).
 */
@Service
public class LoyaltyLedgerService {
    public record PointLot(String lotId, long remainingPoints, Instant expiresAt) {}
    public record BonusOutboxEvent(String topic, String accountId, long earnedPoints, Instant occurredAt) {}

    private final Map<String, PriorityQueue<PointLot>> lotsByAccount = new ConcurrentHashMap<>();
    private final Set<String> profilingOptInDrivers = ConcurrentHashMap.newKeySet();
    private final Map<String, Integer> profileTripsCount = new ConcurrentHashMap<>();
    private final List<BonusOutboxEvent> outbox = new CopyOnWriteArrayList<>();

    public void setProfilingOptIn(String driverRef, boolean optedIn) {
        if (optedIn) {
            profilingOptInDrivers.add(driverRef);
        } else {
            profilingOptInDrivers.remove(driverRef);
            profileTripsCount.remove(driverRef);
        }
    }

    /** L-02 / RC-GRT-002: Only record customer-profile trip signals if driver explicitly opted in. */
    public boolean recordProfileSignal(String driverRef) {
        if (!profilingOptInDrivers.contains(driverRef)) {
            return false;
        }
        profileTripsCount.merge(driverRef, 1, Integer::sum);
        return true;
    }

    public int profileSignalCount(String driverRef) {
        return profileTripsCount.getOrDefault(driverRef, 0);
    }

    public void earnPoints(String accountId, String lotId, long points, Instant expiresAt) {
        if (points <= 0) {
            throw new IllegalArgumentException("Points must be positive");
        }
        lotsByAccount.computeIfAbsent(accountId, k -> new PriorityQueue<>(Comparator.comparing(PointLot::expiresAt)))
                .add(new PointLot(lotId, points, expiresAt));
        outbox.add(new BonusOutboxEvent("ev.loyalty.bonus-earned.v1", accountId, points, Instant.now()));
    }

    /** Spends earliest-expiring non-expired point lots first (O(log n) min-heap). */
    public long redeemEarliestExpiring(String accountId, long requestedPoints, Instant now) {
        PriorityQueue<PointLot> pq = lotsByAccount.get(accountId);
        if (pq == null || requestedPoints <= 0) {
            return 0;
        }
        long spent = 0;
        while (spent < requestedPoints && !pq.isEmpty()) {
            PointLot top = pq.poll();
            if (!top.expiresAt().isAfter(now)) {
                continue; // skip expired lot
            }
            long take = Math.min(requestedPoints - spent, top.remainingPoints());
            spent += take;
            if (top.remainingPoints() > take) {
                pq.add(new PointLot(top.lotId(), top.remainingPoints() - take, top.expiresAt()));
            }
        }
        return spent;
    }

    public List<BonusOutboxEvent> outboxSnapshot() {
        return List.copyOf(outbox);
    }
}
