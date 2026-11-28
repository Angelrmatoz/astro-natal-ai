package org.astronatalai.backend.client;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;
import org.astronatalai.backend.exception.AiUnavailableException;
import org.junit.jupiter.api.Test;

class GemmaClientTest {

    private static final String PRIMARY = "gemma-4-31b-it";
    private static final String FALLBACK = "gemma-4-26b-a4b-it";
    private static final String FALLBACK_2 = "gemini-flash-lite-latest";
    private static final String FALLBACK_3 = "gemini-3.1-flash-lite";
    private static final List<String> MODELS =
            List.of(PRIMARY, FALLBACK, FALLBACK_2, FALLBACK_3);

    @Test
    void convertsTimeoutSecondsToMilliseconds() {
        assertThat(GemmaClient.timeoutMillis(60)).isEqualTo(60_000);
    }

    @Test
    void usesPrimaryModelWhenItWorks() {
        List<String> calls = new ArrayList<>();
        GemmaClient client = new GemmaClient((model, prompt, timeoutMillis) -> {
            calls.add(model);
            return "lectura";
        }, MODELS);

        GemmaClient.GeneratedText result = client.generate("prompt");

        assertThat(result.text()).isEqualTo("lectura");
        assertThat(result.model()).isEqualTo(PRIMARY);
        assertThat(calls).containsExactly(PRIMARY);
    }

    @Test
    void fallsBackToSecondaryModelWhenPrimaryFails() {
        List<String> calls = new ArrayList<>();
        GemmaClient client = new GemmaClient((model, prompt, timeoutMillis) -> {
            calls.add(model);
            if (PRIMARY.equals(model)) {
                throw new RuntimeException("primary unavailable");
            }
            return "lectura fallback";
        }, MODELS);

        GemmaClient.GeneratedText result = client.generate("prompt");

        assertThat(result.text()).isEqualTo("lectura fallback");
        assertThat(result.model()).isEqualTo(FALLBACK);
        assertThat(calls).containsExactly(PRIMARY, FALLBACK);
    }

    @Test
    void fallsBackWhenPrimaryReturnsEmptyText() {
        GemmaClient client = new GemmaClient((model, prompt, timeoutMillis) ->
                PRIMARY.equals(model) ? " " : "lectura fallback", MODELS);

        GemmaClient.GeneratedText result = client.generate("prompt");

        assertThat(result.text()).isEqualTo("lectura fallback");
        assertThat(result.model()).isEqualTo(FALLBACK);
    }

    @Test
    void reachesGeminiFallbacksWhenBothGemmaModelsFail() {
        List<String> calls = new ArrayList<>();
        GemmaClient client = new GemmaClient((model, prompt, timeoutMillis) -> {
            calls.add(model);
            if (PRIMARY.equals(model) || FALLBACK.equals(model) || FALLBACK_2.equals(model)) {
                throw new RuntimeException("503 high demand");
            }
            return "lectura gemini";
        }, MODELS);

        GemmaClient.GeneratedText result = client.generate("prompt");

        assertThat(result.text()).isEqualTo("lectura gemini");
        assertThat(result.model()).isEqualTo(FALLBACK_3);
        assertThat(calls).containsExactly(PRIMARY, FALLBACK, FALLBACK_2, FALLBACK_3);
    }

    @Test
    void failsWhenAllModelsFail() {
        GemmaClient client = new GemmaClient((model, prompt, timeoutMillis) -> {
            throw new RuntimeException("down");
        }, MODELS);

        assertThatThrownBy(() -> client.generate("prompt"))
                .isInstanceOf(AiUnavailableException.class);
    }

    @Test
    void usesTheConfiguredTimeoutForEachAttempt() {
        List<Integer> timeouts = new ArrayList<>();
        GemmaClient client = new GemmaClient((model, prompt, timeoutMillis) -> {
            timeouts.add(timeoutMillis);
            return "lectura";
        }, MODELS);

        client.generate("prompt");

        assertThat(timeouts).containsExactly(100_000);
    }

    @Test
    void stopsWhenTheTotalBudgetIsExhausted() {
        AtomicLong now = new AtomicLong();
        List<String> calls = new ArrayList<>();
        GemmaClient client = new GemmaClient((model, prompt, timeoutMillis) -> {
            calls.add(model);
            now.addAndGet(Duration.ofSeconds(241).toNanos());
            throw new RuntimeException("timeout");
        }, MODELS, 100, 240, now::get);

        assertThatThrownBy(() -> client.generate("prompt"))
                .isInstanceOf(AiUnavailableException.class);
        assertThat(calls).containsExactly(PRIMARY);
    }
}
