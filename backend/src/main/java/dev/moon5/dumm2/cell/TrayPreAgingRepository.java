package dev.moon5.dumm2.cell;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

interface TrayPreAgingRepository extends JpaRepository<TrayPreAging, Long> {
    Optional<TrayPreAging> findByTrayCode(String trayCode);

    boolean existsByTrayCode(String trayCode);
}
