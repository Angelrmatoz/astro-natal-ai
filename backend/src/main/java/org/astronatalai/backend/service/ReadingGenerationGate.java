package org.astronatalai.backend.service;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutionException;
import java.util.function.Supplier;
import org.astronatalai.backend.dto.ReadingResponse;
import org.springframework.stereotype.Component;

/**
 * Evita que dos peticiones identicas llamen a la IA a la vez dentro de esta JVM.
 * La primera calcula; las demas esperan el mismo resultado. La clave se libera
 * al terminar. Con varias instancias la restriccion unica de readings es la
 * garantia de no duplicar la fila, pero la llamada a la IA puede repetirse.
 */
@Component
public class ReadingGenerationGate {

    private final ConcurrentHashMap<String, CompletableFuture<ReadingResponse>> inFlight =
            new ConcurrentHashMap<>();

    public ReadingResponse run(String key, Supplier<ReadingResponse> action) {
        CompletableFuture<ReadingResponse> mine = new CompletableFuture<>();
        CompletableFuture<ReadingResponse> existing = inFlight.putIfAbsent(key, mine);
        if (existing != null) {
            return await(existing);
        }
        try {
            ReadingResponse result = action.get();
            mine.complete(result);
            return result;
        } catch (RuntimeException | Error exception) {
            mine.completeExceptionally(exception);
            throw exception;
        } finally {
            inFlight.remove(key, mine);
        }
    }

    private static ReadingResponse await(CompletableFuture<ReadingResponse> future) {
        try {
            return future.get();
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Generacion interrumpida", exception);
        } catch (ExecutionException exception) {
            if (exception.getCause() instanceof RuntimeException runtime) {
                throw runtime;
            }
            throw new IllegalStateException("Generacion fallida", exception.getCause());
        }
    }
}
