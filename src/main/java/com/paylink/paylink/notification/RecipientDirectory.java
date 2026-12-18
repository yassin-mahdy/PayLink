package com.paylink.paylink.notification;

import java.util.Optional;

/**
 * Where Notifications finds a customer's contact details. Accounts should provide the real
 * implementation. Until then NotificationEventConfig uses a temporary one.
 */
@FunctionalInterface
public interface RecipientDirectory {

    Optional<Recipient> find(Long customerId);
}
