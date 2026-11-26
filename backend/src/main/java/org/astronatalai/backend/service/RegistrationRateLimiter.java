package org.astronatalai.backend.service;

import java.time.Clock;
import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Limita la creacion de cuentas por IP. El registro publico no tenia ningun
 * control y cada cuenta puede consumir recursos de motor e IA.
 */
@Component
public class RegistrationRateLimiter {

    static final Duration WINDOW = Duration.ofHours(1);

    private final SlidingWindowLimiter delegate;

    public RegistrationRateLimiter(Clock clock,
                                   @Value("${app.auth.registration-limit:20}") int maxAttempts) {
        this.delegate = new SlidingWindowLimiter(maxAttempts, WINDOW, clock);
    }

    public void checkAndRecord(String key) {
        delegate.checkAndRecord(key);
    }
}
