package com.paylink.paylink.integration.reconciliation;

import java.util.Optional;

/** Read-only view of a payment. Reconciliation can look, never change. */
public interface PaymentStatusLookup {

    Optional<PaymentStatus> find(String paymentReference);
}
