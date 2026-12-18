package com.paylink.paylink.wallet.api;

import java.util.Optional;

/**
 * Resolves the persisted payment ID behind a payment reference.
 */
public interface PaymentReferenceResolver {

    Optional<Long> resolvePaymentId(String paymentReference);
}
