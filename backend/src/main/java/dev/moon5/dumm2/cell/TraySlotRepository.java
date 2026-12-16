package dev.moon5.dumm2.cell;

import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

interface TraySlotRepository extends JpaRepository<TraySlot, Long> {
    List<TraySlot> findByTrayCodeOrderBySlotNo(String trayCode);

    int countByTrayCodeAndCellIdIsNotNull(String trayCode);

    Optional<TraySlot> findByCellId(long cellId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from TraySlot s where s.trayCode = :trayCode and s.slotNo = :slotNo")
    Optional<TraySlot> lockSlot(String trayCode, int slotNo);
}
