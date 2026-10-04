package dev.moon5.minimes.masterdata.repository;

import dev.moon5.minimes.masterdata.domain.WorkCenter;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface WorkCenterRepository extends JpaRepository<WorkCenter, Long> {

    Optional<WorkCenter> findByCode(String code);

}
