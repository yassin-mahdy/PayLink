package com.paylink.paylink.notification;

/** Thrown by an SmsGateway when the provider could not send the message. */
public class SmsDeliveryException extends RuntimeException {

    public SmsDeliveryException(String message) {
        super(message);
    }

    public SmsDeliveryException(String message, Throwable cause) {
        super(message, cause);
    }
}
