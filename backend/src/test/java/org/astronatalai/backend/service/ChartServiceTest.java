package org.astronatalai.backend.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Optional;
import java.util.UUID;
import org.astronatalai.backend.client.AstroEngineClient;
import org.astronatalai.backend.client.GeocodingClient;
import org.astronatalai.backend.dto.CreateChartRequest;
import org.astronatalai.backend.dto.GeocodingResult;
import org.astronatalai.backend.entity.BirthChart;
import org.astronatalai.backend.entity.User;
import org.astronatalai.backend.exception.InvalidChartRequestException;
import org.astronatalai.backend.repository.BirthChartRepository;
import org.astronatalai.backend.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class ChartServiceTest {

    @Mock
    private BirthChartRepository birthChartRepository;

    @Mock
    private UserRepository userRepository;

    @Mock
    private GeocodingClient geocodingClient;

    @Mock
    private AstroEngineClient astroEngineClient;

    @InjectMocks
    private ChartService chartService;

    @Test
    void rejectsKnownTimeWithoutHour() {
        CreateChartRequest request = new CreateChartRequest(
                "Carta", LocalDate.of(1990, 5, 1), null, true,
                "Santo Domingo", null, null, null);

        assertThatThrownBy(() -> chartService.save(UUID.randomUUID(), request))
                .isInstanceOf(InvalidChartRequestException.class)
                .hasMessageContaining("horaNac");

        verifyNoInteractions(geocodingClient, astroEngineClient, birthChartRepository, userRepository);
    }

    @Test
    void rejectsHourWhenTimeIsUnknown() {
        CreateChartRequest request = new CreateChartRequest(
                "Carta", LocalDate.of(1990, 5, 1), LocalTime.of(14, 30), false,
                "Santo Domingo", null, null, null);

        assertThatThrownBy(() -> chartService.save(UUID.randomUUID(), request))
                .isInstanceOf(InvalidChartRequestException.class)
                .hasMessageContaining("horaNac");
    }

    @Test
    void rejectsManualCoordinatesWithoutTimezone() {
        stubUser();
        CreateChartRequest request = new CreateChartRequest(
                "Carta", LocalDate.of(1990, 5, 1), LocalTime.of(14, 30), true,
                null, 18.4861, -69.9312, null);

        assertThatThrownBy(() -> chartService.save(UUID.randomUUID(), request))
                .isInstanceOf(InvalidChartRequestException.class)
                .hasMessageContaining("timezone");

        verifyNoInteractions(geocodingClient, astroEngineClient);
    }

    @Test
    void saveDraftGeocodesFreeTextCityWithoutCallingTheEngine() {
        stubUser();
        when(geocodingClient.geocode("Santo Domingo"))
                .thenReturn(new GeocodingResult(
                        "Santo Domingo, República Dominicana", 18.4861, -69.9312,
                        "America/Santo_Domingo"));
        when(birthChartRepository.findByUserId(any())).thenReturn(Optional.empty());
        when(birthChartRepository.saveAndFlush(any(BirthChart.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        CreateChartRequest request = new CreateChartRequest(
                "Carta", LocalDate.of(1990, 5, 1), LocalTime.of(14, 30), true,
                "Santo Domingo", null, null, null);

        chartService.saveDraft(UUID.randomUUID(), request);

        verify(geocodingClient).geocode("Santo Domingo");
        verifyNoInteractions(astroEngineClient);
        ArgumentCaptor<BirthChart> saved = ArgumentCaptor.forClass(BirthChart.class);
        verify(birthChartRepository).saveAndFlush(saved.capture());
        assertThat(saved.getValue().getLatitud()).isEqualTo(18.4861);
        assertThat(saved.getValue().getLongitud()).isEqualTo(-69.9312);
        assertThat(saved.getValue().getTimezone()).isEqualTo("America/Santo_Domingo");
        assertThat(saved.getValue().isCalculated()).isFalse();
    }

    @Test
    void sanitizesManualCityBeforeSavingTheDraft() {
        stubUser();
        when(birthChartRepository.findByUserId(any())).thenReturn(Optional.empty());
        when(birthChartRepository.saveAndFlush(any(BirthChart.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        CreateChartRequest request = new CreateChartRequest(
                "Carta", LocalDate.of(1990, 5, 1), LocalTime.of(14, 30), true,
                "Santo Domingo\n<script>alert(1)</script>",
                18.4861, -69.9312, "America/Santo_Domingo");

        chartService.saveDraft(UUID.randomUUID(), request);

        ArgumentCaptor<BirthChart> saved = ArgumentCaptor.forClass(BirthChart.class);
        verify(birthChartRepository).saveAndFlush(saved.capture());
        assertThat(saved.getValue().getCiudad()).isEqualTo("Coordenadas");
    }

    @Test
    void rejectsMissingCityAndCoordinates() {
        stubUser();
        CreateChartRequest request = new CreateChartRequest(
                "Carta", LocalDate.of(1990, 5, 1), LocalTime.of(14, 30), true,
                null, null, null, null);

        assertThatThrownBy(() -> chartService.save(UUID.randomUUID(), request))
                .isInstanceOf(InvalidChartRequestException.class)
                .hasMessageContaining("ciudad");

        verifyNoInteractions(geocodingClient, astroEngineClient);
    }

    private void stubUser() {
        when(userRepository.findById(any())).thenReturn(
                Optional.of(new User("ana@example.com", "hash", "Ana")));
    }
}
