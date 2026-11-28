package org.astronatalai.backend.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.astronatalai.backend.exception.TooManyRequestsException;
import org.junit.jupiter.api.Test;

class LoginRateLimiterTest {

    private static final String KEY = "ana@example.com|127.0.0.1";

    private final LoginRateLimiter limiter = new LoginRateLimiter(
            Clock.fixed(Instant.parse("2026-11-19T12:00:00Z"), ZoneOffset.UTC));

    @Test
    void blocksAfterFiveAttempts() {
        for (int attempt = 0; attempt < 5; attempt++) {
            limiter.checkAndRecord(KEY);
        }

        assertThatThrownBy(() -> limiter.checkAndRecord(KEY))
                .isInstanceOf(TooManyRequestsException.class);
    }

    @Test
    void resetClearsTheCounter() {
        for (int attempt = 0; attempt < 5; attempt++) {
            limiter.checkAndRecord(KEY);
        }

        limiter.reset(KEY);

        assertThatCode(() -> limiter.checkAndRecord(KEY)).doesNotThrowAnyException();
    }

    @Test
    void concurrentAttemptsCannotExceedTheLimit() throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(20);
        try {
            List<Callable<Boolean>> tasks = new ArrayList<>();
            for (int attempt = 0; attempt < 20; attempt++) {
                tasks.add(() -> {
                    try {
                        limiter.checkAndRecord(KEY);
                        return true;
                    } catch (TooManyRequestsException exception) {
                        return false;
                    }
                });
            }
            List<Future<Boolean>> results = pool.invokeAll(tasks);
            long allowed = 0;
            for (Future<Boolean> result : results) {
                if (result.get()) {
                    allowed++;
                }
            }
            assertThat(allowed).isEqualTo(LoginRateLimiter.MAX_ATTEMPTS);
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void mapIsBounded() {
        for (int index = 0; index < SlidingWindowLimiter.MAX_KEYS + 5_000; index++) {
            limiter.checkAndRecord("user" + index + "|192.0.2.1");
        }

        assertThat(limiter.size()).isLessThanOrEqualTo(SlidingWindowLimiter.MAX_KEYS);
    }
}
