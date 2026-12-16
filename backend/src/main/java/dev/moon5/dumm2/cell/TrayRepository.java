package dev.moon5.dumm2.cell;

import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

interface TrayRepository extends JpaRepository<Tray, String> {
    @Lock(LockModeType.PESSIMISTIC_READ)
    @Query("select t from Tray t where t.code = :code")
    Optional<Tray> lockForLoading(String code);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select t from Tray t where t.code = :code")
    Optional<Tray> lockForProcessing(String code);
}
