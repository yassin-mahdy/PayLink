package com.paylink.paylink.notification;

/** The way PayLink talks to an SMS provider. A failed send throws a RuntimeException. */
@FunctionalInterface
public interface SmsGateway {

    void send(String phoneNumber, String message);
}
