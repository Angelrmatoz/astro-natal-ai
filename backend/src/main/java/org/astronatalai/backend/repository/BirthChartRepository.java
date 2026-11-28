package org.astronatalai.backend.repository;

import java.util.Optional;
import java.util.UUID;
import org.astronatalai.backend.entity.BirthChart;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface BirthChartRepository extends JpaRepository<BirthChart, UUID> {

    @EntityGraph(attributePaths = "user")
    Optional<BirthChart> findByUserId(UUID userId);

    @EntityGraph(attributePaths = "user")
    Optional<BirthChart> findByIdAndUser_Id(UUID id, UUID userId);
}
