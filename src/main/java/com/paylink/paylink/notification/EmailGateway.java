package com.paylink.paylink.notification;

/** The way PayLink talks to an email provider. A failed send throws a RuntimeException. */
@FunctionalInterface
public interface EmailGateway {

    void send(String address, String subject, String body);
}