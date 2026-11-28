package org.astronatalai.backend.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.astronatalai.backend.dto.ReadingResponse;
import org.junit.jupiter.api.Test;

class ReadingGenerationGateTest {

    @Test
    void concurrentRequestsShareOneGeneration() throws Exception {
        ReadingGenerationGate gate = new ReadingGenerationGate();
        ReadingResponse response = new ReadingResponse(
                UUID.randomUUID(), UUID.randomUUID(), "day",
                LocalDate.of(2026, 11, 24), LocalDate.of(2026, 11, 24),
                "lectura", "gemma-4-31b-it", Instant.now());
        AtomicInteger calls = new AtomicInteger();
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch started = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);

        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            List<Future<ReadingResponse>> results = List.of(
                    pool.submit(() -> run(gate, response, calls, ready, started, release)),
                    pool.submit(() -> run(gate, response, calls, ready, started, release)));

            assertThat(ready.await(2, TimeUnit.SECONDS)).isTrue();
            started.await(2, TimeUnit.SECONDS);
            Thread.sleep(300);
            release.countDown();

            assertThat(results.get(0).get(2, TimeUnit.SECONDS).id()).isEqualTo(response.id());
            assertThat(results.get(1).get(2, TimeUnit.SECONDS).id()).isEqualTo(response.id());
            assertThat(calls).hasValue(1);
        } finally {
            pool.shutdownNow();
        }
    }

    private static ReadingResponse run(ReadingGenerationGate gate,
                                       ReadingResponse response,
                                       AtomicInteger calls,
                                       CountDownLatch ready,
                                       CountDownLatch started,
                                       CountDownLatch release) throws InterruptedException {
        ready.countDown();
        ready.await(2, TimeUnit.SECONDS);
        return gate.run("chart|day|2026-11-24", () -> {
            calls.incrementAndGet();
            started.countDown();
            try {
                release.await(2, TimeUnit.SECONDS);
            } catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
            }
            return response;
        });
    }
}
