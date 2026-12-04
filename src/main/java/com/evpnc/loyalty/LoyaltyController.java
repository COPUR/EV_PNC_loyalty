package com.evpnc.loyalty;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.time.Clock;
import java.time.Instant;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Thin REST controller exposing OpenAPI v1 loyalty balance, idempotent redemption,
 * and L-02 fail-closed profiling opt-in endpoints over {@link LoyaltyLedgerService}.
 */
@RestController
@RequestMapping("/v1/loyalty")
public class LoyaltyController {

    public record RedemptionRequest(@Positive(message = "points must be positive") long points) {}

    public record RedemptionResponse(
            String redemptionId,
            String accountId,
            String idempotencyKey,
            long requestedPoints,
            long redeemedPoints,
            long remainingBalance,
            Instant occurredAt) {}

    public record BalanceResponse(String accountId, long availablePoints, Instant asOf) {}

    public record OptInRequest(@NotNull(message = "optedIn is required") Boolean optedIn) {}

    public record OptInResponse(
            String driverRef,
            boolean optedIn,
            boolean profilingAllowed,
            int signalCount) {}

    private final LoyaltyLedgerService ledgerService;
    private final Clock clock;

    @Autowired
    public LoyaltyController(LoyaltyLedgerService ledgerService) {
        this(ledgerService, Clock.systemUTC());
    }

    LoyaltyController(LoyaltyLedgerService ledgerService, Clock clock) {
        this.ledgerService = ledgerService;
        this.clock = clock;
    }

    @PostMapping("/accounts/{accountId}/redemptions")
    public ResponseEntity<RedemptionResponse> redeemPoints(
            @PathVariable("accountId") String accountId,
            @RequestHeader("Idempotency-Key") String idempotencyKey,
            @Valid @RequestBody RedemptionRequest request) {
        LoyaltyLedgerService.RedemptionResult result = ledgerService.redeemWithIdempotency(
                accountId,
                idempotencyKey,
                request.points(),
                clock.instant());
        return ResponseEntity.ok(new RedemptionResponse(
                result.redemptionId(),
                result.accountId(),
                result.idempotencyKey(),
                result.requestedPoints(),
                result.redeemedPoints(),
                result.remainingBalance(),
                result.occurredAt()));
    }

    @GetMapping("/accounts/{accountId}/balance")
    public ResponseEntity<BalanceResponse> getAccountBalance(@PathVariable("accountId") String accountId) {
        if (accountId == null || accountId.isBlank()) {
            throw new IllegalArgumentException("accountId must not be blank");
        }
        Instant now = clock.instant();
        long availablePoints = ledgerService.balanceOf(accountId, now);
        return ResponseEntity.ok(new BalanceResponse(accountId, availablePoints, now));
    }

    @PutMapping("/profiles/{driverRef}/opt-in")
    public ResponseEntity<OptInResponse> setProfilingOptIn(
            @PathVariable("driverRef") String driverRef,
            @Valid @RequestBody OptInRequest request) {
        if (driverRef == null || driverRef.isBlank()) {
            throw new IllegalArgumentException("driverRef must not be blank");
        }
        boolean optedIn = Boolean.TRUE.equals(request.optedIn());
        ledgerService.setProfilingOptIn(driverRef, optedIn);
        return ResponseEntity.ok(new OptInResponse(
                driverRef,
                optedIn,
                ledgerService.isProfilingOptedIn(driverRef),
                ledgerService.profileSignalCount(driverRef)));
    }
}
