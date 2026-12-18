package com.paylink.paylink.wallet.api;

import java.util.Optional;

/**
 * Resolves a completed payment and its persisted agent account for commission crediting.
 */
public interface CompletedAgentPaymentResolver {

    Optional<CompletedAgentPayment> resolveCompletedAgentPayment(String paymentReference);
}
