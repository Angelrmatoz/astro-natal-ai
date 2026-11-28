package org.astronatalai.backend.service;

import java.time.Clock;
import java.time.DateTimeException;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.astronatalai.backend.client.AstroEngineClient;
import org.astronatalai.backend.entity.BirthChart;
import org.springframework.stereotype.Service;
import tools.jackson.databind.JsonNode;

@Service
@RequiredArgsConstructor
public class TransitService {

    private final ChartService chartService;
    private final AstroEngineClient astroEngineClient;
    private final Clock clock;

    public JsonNode current(UUID userId) {
        BirthChart chart = chartService.getByUserId(userId);
        return astroEngineClient.transits(chart.getDatosCarta(), localToday(chart));
    }

    /**
     * El motor calcula los tránsitos al mediodía de la fecha recibida. Se usa
     * la zona del perfil y, si no existe, la de la carta. Así un usuario en
     * UTC-4 no ve el día siguiente después de las 20:00 locales.
     */
    private LocalDate localToday(BirthChart chart) {
        String timezone = chart.getUser() != null ? chart.getUser().getTimezone() : null;
        if (timezone == null || timezone.isBlank()) {
            timezone = chart.getTimezone();
        }
        if (timezone == null || timezone.isBlank()) {
            return LocalDate.now(clock);
        }
        try {
            return LocalDate.now(clock.withZone(ZoneId.of(timezone)));
        } catch (DateTimeException exception) {
            return LocalDate.now(clock);
        }
    }
}
