package com.evpnc.loyalty;

import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.Set;
import java.util.UUID;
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

    public record RedemptionResult(
            String redemptionId,
            String accountId,
            String idempotencyKey,
            long requestedPoints,
            long redeemedPoints,
            long remainingBalance,
            Instant occurredAt) {}

    public static final class IdempotencyConflictException extends RuntimeException {
        private static final long serialVersionUID = 1L;

        public IdempotencyConflictException(String message) {
            super(message);
        }
    }

    private final Map<String, PriorityQueue<PointLot>> lotsByAccount = new ConcurrentHashMap<>();
    private final Map<String, RedemptionResult> idempotentRedemptions = new ConcurrentHashMap<>();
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

    public boolean isProfilingOptedIn(String driverRef) {
        return profilingOptInDrivers.contains(driverRef);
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
        PriorityQueue<PointLot> pq = lotsByAccount.computeIfAbsent(
                accountId, k -> new PriorityQueue<>(Comparator.comparing(PointLot::expiresAt)));
        synchronized (pq) {
            pq.add(new PointLot(lotId, points, expiresAt));
        }
        outbox.add(new BonusOutboxEvent("ev.loyalty.bonus-earned.v1", accountId, points, Instant.now()));
    }

    public long balanceOf(String accountId, Instant now) {
        PriorityQueue<PointLot> pq = lotsByAccount.get(accountId);
        if (pq == null) {
            return 0;
        }
        synchronized (pq) {
            return sumNonExpired(pq, now);
        }
    }

    /** Spends earliest-expiring non-expired point lots first (O(log n) min-heap). */
    public long redeemEarliestExpiring(String accountId, long requestedPoints, Instant now) {
        PriorityQueue<PointLot> pq = lotsByAccount.get(accountId);
        if (pq == null || requestedPoints <= 0) {
            return 0;
        }
        synchronized (pq) {
            return redeemFromQueue(pq, requestedPoints, now);
        }
    }

    public RedemptionResult redeemWithIdempotency(
            String accountId,
            String idempotencyKey,
            long requestedPoints,
            Instant now) {
        if (accountId == null || accountId.isBlank()) {
            throw new IllegalArgumentException("accountId must not be blank");
        }
        if (idempotencyKey == null || idempotencyKey.isBlank()) {
            throw new IllegalArgumentException("Idempotency-Key must not be blank");
        }
        if (requestedPoints <= 0) {
            throw new IllegalArgumentException("points must be positive");
        }
        String compositeKey = accountId + "\0" + idempotencyKey;
        return idempotentRedemptions.compute(compositeKey, (key, existing) -> {
            if (existing != null) {
                if (existing.requestedPoints() != requestedPoints) {
                    throw new IdempotencyConflictException(
                            "Idempotency-Key already used with a different requestedPoints value");
                }
                return existing;
            }
            PriorityQueue<PointLot> pq = lotsByAccount.get(accountId);
            long spent = 0;
            long remaining = 0;
            if (pq != null) {
                synchronized (pq) {
                    spent = redeemFromQueue(pq, requestedPoints, now);
                    remaining = sumNonExpired(pq, now);
                }
            }
            return new RedemptionResult(
                    "rdm-" + UUID.randomUUID(),
                    accountId,
                    idempotencyKey,
                    requestedPoints,
                    spent,
                    remaining,
                    now);
        });
    }

    private long redeemFromQueue(PriorityQueue<PointLot> pq, long requestedPoints, Instant now) {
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

    private long sumNonExpired(PriorityQueue<PointLot> pq, Instant now) {
        long total = 0;
        for (PointLot lot : pq) {
            if (lot.expiresAt().isAfter(now)) {
                total += lot.remainingPoints();
            }
        }
        return total;
    }

    public List<BonusOutboxEvent> outboxSnapshot() {
        return List.copyOf(outbox);
    }
}
