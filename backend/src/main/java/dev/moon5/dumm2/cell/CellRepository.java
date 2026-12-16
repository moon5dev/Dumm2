package dev.moon5.dumm2.cell;

import jakarta.persistence.LockModeType;
import java.util.*;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

interface CellRepository extends JpaRepository<Cell, Long> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from Cell c where c.id = :id")
    Optional<Cell> lockById(long id);

    Optional<Cell> findByOrderNoAndRequestId(String orderNo, UUID requestId);

    long countByOrderNo(String orderNo);

    @Query("select s from StackingResult s join fetch s.cell c where c.orderNo = :orderNo order by c.id desc")
    List<StackingResult> listStackingResults(String orderNo);
}
