package com.paylink.paylink.integration.callback;

/**
 * Remembers which biller callbacks were already passed to Payments.
 * An event is identified by the biller and the event id the biller sent.
 */
public interface CallbackEventStore {

    /**
     * Tries to take an event before it is passed to Payments. Returns true only for the one caller
     * that now owns it. It returns false if the event is being processed by another caller, or was
     * already processed. A reservation that was never finished (the application stopped) can be
     * taken again after the reservation timeout.
     */
    boolean tryReserve(String billerCode, String externalEventId, String paymentReference);

    /** Payments took the result. The event is never passed again. */
    void markProcessed(String billerCode, String externalEventId);

    /** Payments refused the result. The callback can be sent again. */
    void release(String billerCode, String externalEventId);
}
