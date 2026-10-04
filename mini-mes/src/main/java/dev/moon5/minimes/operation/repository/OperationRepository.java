package dev.moon5.minimes.operation.repository;

import dev.moon5.minimes.operation.domain.Operation;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface OperationRepository extends JpaRepository<Operation, Long> {

    Optional<Operation> findByCode(String code);

}
