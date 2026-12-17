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

    /** Temporary: only logs the address and subject until a real email provider is connected. */
    @Bean
    EmailGateway emailGateway() {
        return (address, subject, body) -> LOG.info("Email to {}: {}", address, subject);
    }

    /** Temporary: only logs the device and title until a real push provider is connected. */
    @Bean
    PushGateway pushGateway() {
        return (deviceToken, title, message) -> LOG.info("Push to {}: {}", deviceToken, title);
    }

    /** The retry delay setting keeps its name and now applies to all three channels. */
    @Bean
    NotificationSender notificationSender(
            SmsGateway smsGateway,
            EmailGateway emailGateway,
            PushGateway pushGateway,
            @Value("${paylink.notifications.sms.retry-delay-seconds:5}") long delaySeconds) {
        return new NotificationSender(smsGateway, emailGateway, pushGateway, Sleeper.real(),
                Duration.ofSeconds(delaySeconds));
    }
}