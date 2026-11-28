package org.astronatalai.backend.repository;

import jakarta.persistence.LockModeType;
import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;
import org.astronatalai.backend.entity.ReadingUsage;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ReadingUsageRepository extends JpaRepository<ReadingUsage, UUID> {

    @Modifying
    @Query(value = """
            INSERT INTO reading_usage (user_id, usage_date, used_count)
            VALUES (:userId, :day, 0)
            ON CONFLICT (user_id) DO NOTHING
            """, nativeQuery = true)
    void ensureRow(@Param("userId") UUID userId, @Param("day") LocalDate day);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select usage from ReadingUsage usage where usage.userId = :userId")
    Optional<ReadingUsage> findForUpdate(@Param("userId") UUID userId);
}
