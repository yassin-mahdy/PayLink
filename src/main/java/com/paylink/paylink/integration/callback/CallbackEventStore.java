package com.paylink.paylink.integration.callback;

/** Remembers which biller callbacks were already passed to Payments. */
public interface CallbackEventStore {

    boolean isProcessed(String externalEventId);

    /** Records an event. Recording the same event again is not an error. */
    void markProcessed(String externalEventId, String paymentReference);
}
