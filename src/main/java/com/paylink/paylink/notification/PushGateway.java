package com.paylink.paylink.notification;

/** The way PayLink talks to a push provider. A failed send throws a RuntimeException. */
@FunctionalInterface
public interface PushGateway {

    void send(String deviceToken, String title, String message);
}