package com.paylink.paylink.fraud.persistence;

import java.time.Instant;
import java.util.Optional;

public interface FraudActivityStore {

    void lockCustomer(long customerAccountId);

    Optional<Instant> blockedUntil(long customerAccountId);

    void recordAttempt(long customerAccountId, String paymentReference, Instant attemptedAt);

    long countAttempts(
            long customerAccountId,
            Instant start,
            Instant end,
            boolean includeStart,
            boolean includeEnd);

    void blockUntil(long customerAccountId, Instant blockedUntil);
}
