package org.astronatalai.backend.service;

import java.time.Clock;
import java.time.Duration;
import org.springframework.stereotype.Component;

/**
 * Limita los intentos de login por correo e IP. Cada intento se reserva
 * atomicamente antes de verificar la contrasena; un login correcto limpia la clave.
 */
@Component
public class LoginRateLimiter {

    static final int MAX_ATTEMPTS = 5;
    static final Duration WINDOW = Duration.ofMinutes(15);

    private final SlidingWindowLimiter delegate;

    public LoginRateLimiter(Clock clock) {
        this.delegate = new SlidingWindowLimiter(MAX_ATTEMPTS, WINDOW, clock);
    }

    public void checkAndRecord(String key) {
        delegate.checkAndRecord(key);
    }

    public void reset(String key) {
        delegate.reset(key);
    }

    int size() {
        return delegate.size();
    }
}
