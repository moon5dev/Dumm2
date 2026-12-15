package dev.moon5.dumm2.cell;

import java.util.*;
import org.springframework.data.jpa.repository.JpaRepository;

interface CellRepository extends JpaRepository<AssembledCell, Long> {
    Optional<AssembledCell> findByOrderNoAndRequestId(String orderNo, UUID requestId);

    long countByOrderNo(String orderNo);

    List<AssembledCell> findByOrderNoOrderByIdDesc(String orderNo);
}
