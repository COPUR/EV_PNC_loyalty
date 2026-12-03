package com.evpnc.loyalty;

import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.PriorityQueue;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Append-only loyalty ledger with earliest-expiring min-heap redemption (02-tech-stack §4),
 * optional PostgreSQL persistence via {@link LoyaltyLedgerRepository} (LOY-02),
 * and strict profiling opt-in gate (L-02 / RC-GRT-002).
 */
@Service
public class LoyaltyLedgerService {
    public record PointLot(String lotId, long remainingPoints, Instant expiresAt) {}
    public record BonusOutboxEvent(String topic, String accountId, long earnedPoints, Instant occurredAt) {}

    private static final Comparator<PointLot> EARLIEST_EXPIRY =
            Comparator.comparing(PointLot::expiresAt).thenComparing(PointLot::lotId);

    private final LoyaltyLedgerRepository ledgerRepository;
    private final Map<String, Object> accountLocks = new ConcurrentHashMap<>();
    private final Map<String, PriorityQueue<PointLot>> lotsByAccount = new ConcurrentHashMap<>();
    private final Set<String> profilingOptInDrivers = ConcurrentHashMap.newKeySet();
    private final Map<String, Integer> profileTripsCount = new ConcurrentHashMap<>();
    private final List<BonusOutboxEvent> outbox = new CopyOnWriteArrayList<>();

    public LoyaltyLedgerService() {
        this((LoyaltyLedgerRepository) null);
    }

    @Autowired
    public LoyaltyLedgerService(ObjectProvider<LoyaltyLedgerRepository> ledgerRepositoryProvider) {
        this(ledgerRepositoryProvider != null ? ledgerRepositoryProvider.getIfAvailable() : null);
    }

    public LoyaltyLedgerService(LoyaltyLedgerRepository ledgerRepository) {
        this.ledgerRepository = ledgerRepository;
    }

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

    @Transactional
    public void earnPoints(String accountId, String lotId, long points, Instant expiresAt) {
        if (accountId == null || accountId.isBlank()) {
            throw new IllegalArgumentException("accountId must not be blank");
        }
        if (lotId == null || lotId.isBlank()) {
            throw new IllegalArgumentException("lotId must not be blank");
        }
        if (points <= 0) {
            throw new IllegalArgumentException("Points must be positive");
        }
        Objects.requireNonNull(expiresAt, "expiresAt must not be null");
        Instant occurredAt = Instant.now();
        synchronized (accountLock(accountId)) {
            if (ledgerRepository != null) {
                ledgerRepository.append(
                        accountId, lotId, LedgerEntryType.EARN, points, expiresAt, occurredAt);
            } else {
                lotsByAccount.computeIfAbsent(accountId, k -> new PriorityQueue<>(EARLIEST_EXPIRY))
                        .add(new PointLot(lotId, points, expiresAt));
            }
            outbox.add(new BonusOutboxEvent("ev.loyalty.bonus-earned.v1", accountId, points, occurredAt));
        }
    }

    /** Spends earliest-expiring non-expired point lots first (O(log n) min-heap). */
    @Transactional
    public long redeemEarliestExpiring(String accountId, long requestedPoints, Instant now) {
        if (accountId == null || accountId.isBlank() || requestedPoints <= 0) {
            return 0;
        }
        Objects.requireNonNull(now, "now must not be null");
        synchronized (accountLock(accountId)) {
            if (ledgerRepository != null) {
                return redeemPersistent(accountId, requestedPoints, now);
            }
            return redeemInMemory(accountId, requestedPoints, now);
        }
    }

    /** Returns persisted append-only ledger entries for an account, or empty list in memory-only mode. */
    public List<LedgerEntry> ledgerEntries(String accountId) {
        if (ledgerRepository == null) {
            return List.of();
        }
        return ledgerRepository.findEntriesByAccount(accountId);
    }

    public List<BonusOutboxEvent> outboxSnapshot() {
        return List.copyOf(outbox);
    }

    private long redeemPersistent(String accountId, long requestedPoints, Instant now) {
        List<PointLot> activeLots = ledgerRepository.findActiveLots(accountId, now);
        if (activeLots.isEmpty()) {
            return 0;
        }
        PriorityQueue<PointLot> pq = new PriorityQueue<>(EARLIEST_EXPIRY);
        pq.addAll(activeLots);
        long spent = 0;
        while (spent < requestedPoints && !pq.isEmpty()) {
            PointLot top = pq.poll();
            if (!top.expiresAt().isAfter(now)) {
                continue; // skip expired lot
            }
            long take = Math.min(requestedPoints - spent, top.remainingPoints());
            ledgerRepository.append(
                    accountId, top.lotId(), LedgerEntryType.REDEEM, -take, top.expiresAt(), now);
            spent += take;
        }
        return spent;
    }

    private long redeemInMemory(String accountId, long requestedPoints, Instant now) {
        PriorityQueue<PointLot> pq = lotsByAccount.get(accountId);
        if (pq == null) {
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

    private Object accountLock(String accountId) {
        return accountLocks.computeIfAbsent(accountId, k -> new Object());
    }
}
