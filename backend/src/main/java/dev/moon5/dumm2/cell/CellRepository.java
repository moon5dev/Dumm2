package dev.moon5.dumm2.cell;

import jakarta.persistence.LockModeType;
import java.util.*;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

interface CellRepository extends JpaRepository<AssembledCell, Long> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from AssembledCell c where c.id = :id")
    Optional<AssembledCell> lockById(long id);

    Optional<AssembledCell> findByOrderNoAndRequestId(String orderNo, UUID requestId);

    long countByOrderNo(String orderNo);

    List<AssembledCell> findByOrderNoOrderByIdDesc(String orderNo);
}
