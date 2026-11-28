package org.astronatalai.backend.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.astronatalai.backend.AbstractIntegrationTest;
import org.astronatalai.backend.entity.User;
import org.astronatalai.backend.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.TestPropertySource;

@TestPropertySource(properties = "app.ai.daily-limit=10")
class ReadingQuotaIntegrationTest extends AbstractIntegrationTest {

    @Autowired
    private ReadingQuotaService readingQuotaService;

    @Autowired
    private UserRepository userRepository;

    @Test
    void enforcesTheDailyLimitAndRefundsAFailedGeneration() {
        User user = userRepository.saveAndFlush(
                new User(UUID.randomUUID() + "@example.com", "hash", "Ana"));
        LocalDate day = LocalDate.of(2026, 11, 24);

        for (int attempt = 1; attempt <= 10; attempt++) {
            assertThat(readingQuotaService.tryConsume(user.getId(), day)).isTrue();
        }
        assertThat(readingQuotaService.tryConsume(user.getId(), day)).isFalse();

        readingQuotaService.refund(user.getId(), day);
        assertThat(readingQuotaService.tryConsume(user.getId(), day)).isTrue();
    }

    @Test
    void concurrentConsumptionIsAtomic() throws Exception {
        User user = userRepository.saveAndFlush(
                new User(UUID.randomUUID() + "@example.com", "hash", "Ana"));
        LocalDate day = LocalDate.of(2026, 11, 25);
        ExecutorService pool = Executors.newFixedThreadPool(10);
        try {
            List<Future<Boolean>> results = new ArrayList<>();
            for (int attempt = 0; attempt < 20; attempt++) {
                results.add(pool.submit(() -> readingQuotaService.tryConsume(user.getId(), day)));
            }
            int allowed = 0;
            for (Future<Boolean> result : results) {
                if (result.get(10, TimeUnit.SECONDS)) {
                    allowed++;
                }
            }
            assertThat(allowed).isEqualTo(10);
        } finally {
            pool.shutdownNow();
        }
    }
}
