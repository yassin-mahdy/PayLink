package com.paylink.paylink.notification;

import java.time.Duration;

/** Waits between SMS attempts. A test passes its own so it never really sleeps. */
@FunctionalInterface
public interface Sleeper {

    void sleep(Duration duration);

    static Sleeper real() {
        return duration -> {
            try {
                Thread.sleep(duration.toMillis());
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        };
    }
}