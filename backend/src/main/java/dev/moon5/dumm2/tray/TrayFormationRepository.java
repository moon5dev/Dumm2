package dev.moon5.dumm2.tray;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

interface TrayFormationRepository extends JpaRepository<TrayFormation, Long> {
    Optional<TrayFormation> findByTrayCode(String trayCode);

    boolean existsByMachineCodeAndPositionNoAndTrackedOutAtIsNull(String machineCode, int positionNo);

    List<TrayFormation> findByTrackedOutAtIsNull();
}
