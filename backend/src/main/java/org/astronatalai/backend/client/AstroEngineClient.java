package org.astronatalai.backend.client;

import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.Map;
import org.astronatalai.backend.dto.NatalChartCommand;
import org.astronatalai.backend.exception.EngineUnavailableException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import tools.jackson.databind.JsonNode;

@Component
public class AstroEngineClient {

    private final RestClient restClient;
    private final String token;

    public AstroEngineClient(RestClient.Builder builder,
                             @Value("${app.astro-engine.url:http://localhost:3001}") String baseUrl,
                             @Value("${app.astro-engine.token:}") String token) {
        this.restClient = builder.baseUrl(baseUrl).build();
        this.token = token;
    }

    public JsonNode natalChart(NatalChartCommand command) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("fecha", command.fecha().toString());
        payload.put("hora", command.hora() == null ? null : command.hora().toString());
        payload.put("time_known", command.timeKnown());
        payload.put("lat", command.lat());
        payload.put("lng", command.lng());
        payload.put("timezone", command.timezone());
        payload.put("houseSystem", "whole-sign");
        return postForObject("/natal-chart", payload);
    }

    public JsonNode transits(JsonNode chart, LocalDate fecha) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("carta", chart);
        payload.put("fecha", fecha.toString());
        return postForObject("/transits", payload);
    }

    public boolean health() {
        try {
            var request = restClient.get().uri("/health");
            if (!token.isBlank()) {
                request.header("Authorization", "Bearer " + token);
            }
            request.retrieve().toBodilessEntity();
            return true;
        } catch (RestClientException exception) {
            return false;
        }
    }

    private JsonNode postForObject(String path, Map<String, Object> payload) {
        try {
            var request = restClient.post()
                    .uri(path)
                    .contentType(MediaType.APPLICATION_JSON);
            if (!token.isBlank()) {
                request.header("Authorization", "Bearer " + token);
            }
            JsonNode response = request
                    .body(payload)
                    .retrieve()
                    .body(JsonNode.class);

            if (response == null || !response.isObject()) {
                throw new EngineUnavailableException("El motor astrológico devolvió una respuesta inválida");
            }
            return response;
        } catch (EngineUnavailableException exception) {
            throw exception;
        } catch (RestClientException exception) {
            throw new EngineUnavailableException("El motor astrológico no está disponible", exception);
        }
    }
}
