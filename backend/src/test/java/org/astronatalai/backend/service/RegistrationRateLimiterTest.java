package org.astronatalai.backend.service;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import org.astronatalai.backend.exception.TooManyRequestsException;
import org.junit.jupiter.api.Test;

class RegistrationRateLimiterTest {

    private final RegistrationRateLimiter limiter = new RegistrationRateLimiter(
            Clock.fixed(Instant.parse("2026-11-24T12:00:00Z"), ZoneOffset.UTC), 5);

    @Test
    void blocksAfterTheConfiguredLimit() {
        for (int attempt = 0; attempt < 5; attempt++) {
            limiter.checkAndRecord("192.0.2.1");
        }

        assertThatThrownBy(() -> limiter.checkAndRecord("192.0.2.1"))
                .isInstanceOf(TooManyRequestsException.class);
    }

    @Test
    void keepsSeparateBucketsPerIp() {
        for (int attempt = 0; attempt < 5; attempt++) {
            limiter.checkAndRecord("192.0.2.1");
        }

        limiter.checkAndRecord("198.51.100.1");
    }
}
