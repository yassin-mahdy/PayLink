package com.paylink.paylink.notification;

/** How to reach a customer. A channel the customer has not set up is null and is skipped. */
public record Recipient(String phoneNumber, String email, String deviceToken) {
}
