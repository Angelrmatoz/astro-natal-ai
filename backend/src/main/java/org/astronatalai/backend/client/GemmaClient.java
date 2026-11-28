package org.astronatalai.backend.client;

import com.google.genai.Client;
import com.google.genai.types.GenerateContentConfig;
import com.google.genai.types.HttpOptions;
import com.google.genai.types.HttpRetryOptions;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.function.LongSupplier;
import org.astronatalai.backend.exception.AiUnavailableException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class GemmaClient {

    private static final Logger log = LoggerFactory.getLogger(GemmaClient.class);

    private final ModelInvoker invoker;
    private final List<String> models;
    private final int timeoutSeconds;
    private final int totalTimeoutSeconds;
    private final LongSupplier nanoTime;

    @Autowired
    public GemmaClient(@Value("${app.ai.api-key}") String apiKey,
                       @Value("${app.ai.model}") String primaryModel,
                       @Value("${app.ai.fallback-model}") String fallbackModel,
                       @Value("${app.ai.fallback-model-2}") String fallbackModel2,
                       @Value("${app.ai.fallback-model-3}") String fallbackModel3,
                       @Value("${app.ai.timeout-seconds}") int timeoutSeconds,
                       @Value("${app.ai.total-timeout-seconds}") int totalTimeoutSeconds) {
        this(invokerFor(requireConfigured(apiKey, "GOOGLE_AI_API_KEY"), timeoutSeconds),
                List.of(
                        requireConfigured(primaryModel, "app.ai.model"),
                        requireConfigured(fallbackModel, "app.ai.fallback-model"),
                        requireConfigured(fallbackModel2, "app.ai.fallback-model-2"),
                        requireConfigured(fallbackModel3, "app.ai.fallback-model-3")),
                timeoutSeconds, totalTimeoutSeconds, System::nanoTime);
    }

    GemmaClient(ModelInvoker invoker,
                List<String> models,
                int timeoutSeconds,
                int totalTimeoutSeconds,
                LongSupplier nanoTime) {
        if (invoker == null) {
            throw new IllegalStateException("El invocador de IA es obligatorio");
        }
        if (models == null || models.isEmpty()) {
            throw new IllegalStateException("Debe configurarse al menos un modelo de IA");
        }
        if (timeoutSeconds < 1) {
            throw new IllegalStateException("app.ai.timeout-seconds debe ser mayor que 0");
        }
        if (totalTimeoutSeconds < 1) {
            throw new IllegalStateException("app.ai.total-timeout-seconds debe ser mayor que 0");
        }
        this.invoker = invoker;
        this.models = List.copyOf(models);
        this.timeoutSeconds = timeoutSeconds;
        this.totalTimeoutSeconds = totalTimeoutSeconds;
        this.nanoTime = nanoTime;
    }

    GemmaClient(ModelInvoker invoker, List<String> models) {
        this(invoker, models, 100, 240, System::nanoTime);
    }

    public GeneratedText generate(String prompt) {
        long deadline = nanoTime.getAsLong() + Duration.ofSeconds(totalTimeoutSeconds).toNanos();
        RuntimeException lastFailure = null;

        for (String model : models) {
            long remainingNanos = deadline - nanoTime.getAsLong();
            if (remainingNanos <= 0) {
                log.warn("Presupuesto de IA agotado antes de probar {}", model);
                break;
            }
            int attemptMillis = (int) Math.min(
                    Duration.ofSeconds(timeoutSeconds).toMillis(),
                    Math.max(1, TimeUnit.NANOSECONDS.toMillis(remainingNanos)));
            try {
                String text = requireText(invoker.invoke(model, prompt, attemptMillis));
                return new GeneratedText(text, model);
            } catch (RuntimeException failure) {
                log.warn("Fallo del modelo {}: {}", model, failure.toString());
                if (lastFailure != null) {
                    failure.addSuppressed(lastFailure);
                }
                lastFailure = failure;
            }
        }

        throw new AiUnavailableException("El servicio de IA no está disponible", lastFailure);
    }

    private static ModelInvoker invokerFor(String apiKey, int timeoutSeconds) {
        // v1beta: gemma-4 y el alias gemini-flash-lite-latest no existen en v1.
        HttpOptions httpOptions = HttpOptions.builder()
                .apiVersion("v1beta")
                .timeout(timeoutMillis(timeoutSeconds))
                .retryOptions(noRetry())
                .build();
        Client client = Client.builder()
                .apiKey(apiKey)
                .httpOptions(httpOptions)
                .build();
        return (model, prompt, attemptMillis) -> client.models
                .generateContent(model, prompt, GenerateContentConfig.builder()
                        .httpOptions(HttpOptions.builder()
                                .apiVersion("v1beta")
                                .timeout(attemptMillis)
                                .retryOptions(noRetry())
                                .build())
                        .build())
                .text();
    }

    private static HttpRetryOptions noRetry() {
        return HttpRetryOptions.builder().attempts(1).build();
    }

    private static String requireConfigured(String value, String name) {
        if (value == null || value.isBlank()) {
            throw new IllegalStateException(name + " es obligatorio");
        }
        return value.trim();
    }

    private static String requireText(String text) {
        if (text == null || text.isBlank()) {
            throw new AiUnavailableException("El modelo de IA devolvió una respuesta vacía");
        }
        return text.trim();
    }

    /** El SDK de Google interpreta el timeout en milisegundos; la configuración viene en segundos. */
    static int timeoutMillis(int seconds) {
        return Math.multiplyExact(seconds, 1000);
    }

    public record GeneratedText(String text, String model) {
    }

    @FunctionalInterface
    interface ModelInvoker {
        String invoke(String model, String prompt, int timeoutMillis);
    }
}
