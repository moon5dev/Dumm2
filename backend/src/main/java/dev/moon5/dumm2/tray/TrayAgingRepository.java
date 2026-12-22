package dev.moon5.dumm2.tray;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

interface TrayAgingRepository extends JpaRepository<TrayAging, Long> {
    Optional<TrayAging> findByTrayCode(String trayCode);
}
