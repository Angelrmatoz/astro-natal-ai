package org.astronatalai.backend.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.UUID;
import org.astronatalai.backend.client.AstroEngineClient;
import org.astronatalai.backend.entity.BirthChart;
import org.astronatalai.backend.entity.User;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@ExtendWith(MockitoExtension.class)
class TransitServiceTest {

    @Mock
    private ChartService chartService;

    @Mock
    private AstroEngineClient astroEngineClient;

    private TransitService transitService;

    @BeforeEach
    void setUp() {
        Clock clock = Clock.fixed(Instant.parse("2026-11-06T12:00:00Z"), ZoneOffset.UTC);
        transitService = new TransitService(chartService, astroEngineClient, clock);
    }

    @Test
    void requestsTransitsForTodayUsingTheStoredChart() {
        UUID userId = UUID.randomUUID();
        BirthChart chart = mock(BirthChart.class);
        JsonNode chartData = JsonMapper.builder().build().readTree("""
                {"planets": [{"name": "Sun", "sign": "Taurus"}]}
                """);
        JsonNode transits = JsonMapper.builder().build().readTree("""
                {"aspects": [{"type": "square"}]}
                """);

        when(chartService.getByUserId(userId)).thenReturn(chart);
        when(chart.getDatosCarta()).thenReturn(chartData);
        when(astroEngineClient.transits(chartData, LocalDate.of(2026, 11, 6))).thenReturn(transits);

        assertThat(transitService.current(userId)).isEqualTo(transits);
    }

    @Test
    void usesTheChartTimezoneToChooseToday() {
        Clock localClock = Clock.fixed(
                Instant.parse("2026-11-07T01:00:00Z"), ZoneOffset.UTC);
        TransitService service = new TransitService(chartService, astroEngineClient, localClock);
        UUID userId = UUID.randomUUID();
        BirthChart chart = mock(BirthChart.class);
        JsonNode chartData = JsonMapper.builder().build().readTree("""
                {"planets": [{"name": "Sun", "sign": "Taurus"}]}
                """);
        JsonNode transits = JsonMapper.builder().build().readTree("""
                {"fecha": "2026-11-06", "planets": []}
                """);

        when(chartService.getByUserId(userId)).thenReturn(chart);
        when(chart.getTimezone()).thenReturn("America/Santo_Domingo");
        when(chart.getDatosCarta()).thenReturn(chartData);
        when(astroEngineClient.transits(chartData, LocalDate.of(2026, 11, 6)))
                .thenReturn(transits);

        assertThat(service.current(userId)).isEqualTo(transits);
    }

    @Test
    void usesTheUserTimezoneBeforeTheChartTimezone() {
        Clock localClock = Clock.fixed(
                Instant.parse("2026-11-07T01:00:00Z"), ZoneOffset.UTC);
        TransitService service = new TransitService(chartService, astroEngineClient, localClock);
        UUID userId = UUID.randomUUID();
        BirthChart chart = mock(BirthChart.class);
        User user = new User("ana@example.com", "hash", "Ana");
        user.updateTimezone("Europe/Madrid");
        JsonNode chartData = JsonMapper.builder().build().readTree("""
                {"planets": [{"name": "Sun", "sign": "Taurus"}]}
                """);
        JsonNode transits = JsonMapper.builder().build().readTree("""
                {"fecha": "2026-11-07", "planets": []}
                """);

        when(chartService.getByUserId(userId)).thenReturn(chart);
        when(chart.getUser()).thenReturn(user);
        when(chart.getDatosCarta()).thenReturn(chartData);
        when(astroEngineClient.transits(chartData, LocalDate.of(2026, 11, 7)))
                .thenReturn(transits);

        assertThat(service.current(userId)).isEqualTo(transits);
    }
}
