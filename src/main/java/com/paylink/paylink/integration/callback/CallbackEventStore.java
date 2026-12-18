package com.paylink.paylink.integration.callback;

import java.util.Optional;

/**
 * Remembers which biller callbacks were already passed to Payments.
 * An event is identified by the biller and the event id the biller sent.
 */
public interface CallbackEventStore {

    /**
     * Tries to take an event before it is passed to Payments. Returns a unique ownership token
     * only for the one caller that now owns it. It returns empty if the event is being processed
     * by another caller, or was already processed. A reservation that was never finished (the
     * application stopped) can be taken again after the reservation timeout with a new token.
     */
    Optional<String> tryReserve(String billerCode, String externalEventId, String paymentReference);

    /** Payments took the result. Only the holder of the active reservation token may finish it. */
    void markProcessed(String billerCode, String externalEventId, String reservationToken);

    /** Payments refused the result. Only the holder of the active reservation token may release it. */
    void release(String billerCode, String externalEventId, String reservationToken);
}
