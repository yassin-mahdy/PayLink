package com.paylink.paylink.notification;

import static org.junit.jupiter.api.Assertions.assertNotNull;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest
class NotificationConfigTest {

    @Autowired
    private NotificationSender sender;

    @Test
    void theApplicationHasANotificationSender() {
        assertNotNull(sender);
    }
}