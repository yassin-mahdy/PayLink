package com.paylink.paylink.integration.callback.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDateTime;
import java.time.ZoneOffset;

@Entity
@Table(name = "processed_callback_events")
public class ProcessedCallbackEvent {

    @Id
    @Column(name = "event_id", nullable = false, length = 120)
    private String eventId;

    @Column(name = "payment_reference", nullable = false, length = 120)
    private String paymentReference;

    @Column(name = "processed_at", nullable = false)
    private LocalDateTime processedAt;

    protected ProcessedCallbackEvent() {
    }

    public ProcessedCallbackEvent(String eventId, String paymentReference) {
        this.eventId = eventId;
        this.paymentReference = paymentReference;
        this.processedAt = LocalDateTime.now(ZoneOffset.UTC);
    }

    public String getEventId() {
        return eventId;
    }
}
