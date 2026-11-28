package org.astronatalai.backend.service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.Map;
import org.astronatalai.backend.exception.TooManyRequestsException;

/**
 * Ventana deslizante en memoria con un limite duro de claves.
 * ponytail: una instancia; si se escala, mover a Redis.
 */
final class SlidingWindowLimiter {

    static final int MAX_KEYS = 10_000;

    private final int maxAttempts;
    private final Duration window;
    private final Clock clock;
    private final Map<String, Deque<Instant>> attempts =
            new LinkedHashMap<>(16, 0.75f, false) {
                @Override
                protected boolean removeEldestEntry(Map.Entry<String, Deque<Instant>> eldest) {
                    return size() > MAX_KEYS;
                }
            };

    SlidingWindowLimiter(int maxAttempts, Duration window, Clock clock) {
        this.maxAttempts = maxAttempts;
        this.window = window;
        this.clock = clock;
    }

    synchronized void checkAndRecord(String key) {
        Instant now = clock.instant();
        Deque<Instant> windowAttempts = attempts.computeIfAbsent(key, ignored -> new ArrayDeque<>());
        prune(windowAttempts, now);
        if (windowAttempts.size() >= maxAttempts) {
            throw new TooManyRequestsException(
                    "Demasiados intentos. Espera unos minutos e inténtalo de nuevo.");
        }
        windowAttempts.addLast(now);
    }

    synchronized void reset(String key) {
        attempts.remove(key);
    }

    synchronized int size() {
        return attempts.size();
    }

    private void prune(Deque<Instant> windowAttempts, Instant now) {
        Instant cutoff = now.minus(window);
        while (!windowAttempts.isEmpty() && windowAttempts.peekFirst().isBefore(cutoff)) {
            windowAttempts.removeFirst();
        }
    }
}
