package org.astronatalai.backend.service;

import java.time.LocalDate;
import java.util.UUID;
import org.astronatalai.backend.entity.ReadingUsage;
import org.astronatalai.backend.repository.ReadingUsageRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Cuota diaria de generaciones de IA. La reserva es atomica por usuario y la
 * transaccion solo cubre la fila de uso, nunca la llamada al proveedor.
 */
@Service
public class ReadingQuotaService {

    private final ReadingUsageRepository readingUsageRepository;
    private final int dailyLimit;

    public ReadingQuotaService(ReadingUsageRepository readingUsageRepository,
                               @Value("${app.ai.daily-limit:10}") int dailyLimit) {
        this.readingUsageRepository = readingUsageRepository;
        this.dailyLimit = dailyLimit;
    }

    @Transactional
    public boolean tryConsume(UUID userId, LocalDate day) {
        readingUsageRepository.ensureRow(userId, day);
        ReadingUsage usage = readingUsageRepository.findForUpdate(userId).orElseThrow();
        boolean allowed = usage.tryConsume(day, dailyLimit);
        readingUsageRepository.saveAndFlush(usage);
        return allowed;
    }

    @Transactional
    public void refund(UUID userId, LocalDate day) {
        readingUsageRepository.findForUpdate(userId).ifPresent(usage -> {
            if (day.equals(usage.getUsageDate())) {
                usage.refund();
                readingUsageRepository.saveAndFlush(usage);
            }
        });
    }
}
