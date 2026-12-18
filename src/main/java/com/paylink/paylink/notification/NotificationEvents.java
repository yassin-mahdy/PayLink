package com.paylink.paylink.notification;

/** The names the publisher (Payments) and Notifications must agree on. See docs/event-contract.md. */
public final class NotificationEvents {

    public static final String EXCHANGE = "paylink.events";
    public static final String QUEUE = "paylink.notifications";
    public static final String ROUTING_KEY = "payment.*";

    private NotificationEvents() {
    }
}
