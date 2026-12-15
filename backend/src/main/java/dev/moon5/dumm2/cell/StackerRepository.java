package dev.moon5.dumm2.cell;

import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

interface StackerRepository extends JpaRepository<Stacker, String> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from Stacker s where s.code = :code")
    Optional<Stacker> lockByCode(String code);
}
