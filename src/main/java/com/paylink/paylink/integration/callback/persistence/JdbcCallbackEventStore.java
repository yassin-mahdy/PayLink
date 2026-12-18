package com.paylink.paylink.integration.callback.persistence;

import com.paylink.paylink.integration.callback.CallbackEventStore;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * Callback events kept in the processed_callback_events table (migration V4), so they survive a restart.
 *
 * The primary key (biller_code, event_id) is the final protection when two copies of one callback
 * arrive together: only one INSERT can succeed. Each reservation receives a unique ownership token
 * so a stale worker cannot mark or release a reservation taken over by another worker.
 */
public class JdbcCallbackEventStore implements CallbackEventStore {

    private final JdbcTemplate jdbc;
    private final Clock clock;
    private final Duration reservationTimeout;

    public JdbcCallbackEventStore(JdbcTemplate jdbc, Clock clock, Duration reservationTimeout) {
        this.jdbc = jdbc;
        this.clock = clock;
        this.reservationTimeout = reservationTimeout;
    }

    @Override
    public Optional<String> tryReserve(String billerCode, String externalEventId, String paymentReference) {
        LocalDateTime now = now();
        String token = UUID.randomUUID().toString();
        try {
            jdbc.update("INSERT INTO processed_callback_events "
                            + "(biller_code, event_id, payment_reference, event_status, reserved_at, reservation_token) "
                            + "VALUES (?, ?, ?, 'PROCESSING', ?, ?)",
                    billerCode, externalEventId, paymentReference, now, token);
            return Optional.of(token);
        } catch (DuplicateKeyException alreadyThere) {
            // Take it over only if it is a reservation that was never finished. One UPDATE assigns a new token.
            int taken = jdbc.update("UPDATE processed_callback_events "
                            + "SET reserved_at = ?, payment_reference = ?, reservation_token = ? "
                            + "WHERE biller_code = ? AND event_id = ? "
                            + "AND event_status = 'PROCESSING' AND reserved_at < ?",
                    now, paymentReference, token, billerCode, externalEventId, now.minus(reservationTimeout));
            return taken == 1 ? Optional.of(token) : Optional.empty();
        }
    }

    @Override
    public void markProcessed(String billerCode, String externalEventId, String reservationToken) {
        if (reservationToken == null) {
            return;
        }
        jdbc.update("UPDATE processed_callback_events "
                        + "SET event_status = 'PROCESSED', processed_at = ? "
                        + "WHERE biller_code = ? AND event_id = ? "
                        + "AND event_status = 'PROCESSING' AND reservation_token = ?",
                now(), billerCode, externalEventId, reservationToken);
    }

    @Override
    public void release(String billerCode, String externalEventId, String reservationToken) {
        if (reservationToken == null) {
            return;
        }
        jdbc.update("DELETE FROM processed_callback_events "
                        + "WHERE biller_code = ? AND event_id = ? "
                        + "AND event_status = 'PROCESSING' AND reservation_token = ?",
                billerCode, externalEventId, reservationToken);
    }

    private LocalDateTime now() {
        return LocalDateTime.ofInstant(clock.instant(), ZoneOffset.UTC);
    }
}
