package com.paylink.paylink.notification;

import java.time.Duration;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class NotificationConfig {

    private static final Logger LOG = LoggerFactory.getLogger(NotificationConfig.class);

    /** Temporary: only logs the message until a real SMS provider is connected. */
    @Bean
    SmsGateway smsGateway() {
        return (phoneNumber, message) -> LOG.info("SMS to {}: {}", phoneNumber, message);
    }

    @Bean
    NotificationSender notificationSender(
            SmsGateway gateway,
            @Value("${paylink.notifications.sms.retry-delay-seconds:5}") long delaySeconds) {
        return new NotificationSender(gateway, Sleeper.real(), Duration.ofSeconds(delaySeconds));
    }
}