package dev.moon5.dumm2.cell;

import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

interface FormationMachineRepository extends JpaRepository<FormationMachine, String> {
    // 같은 화성기에 투입하는 요청끼리 줄을 세워 빈 칸 확인과 저장 사이에 다른 트레이가 끼어들지 못하게 한다.
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select m from FormationMachine m where m.code = :code")
    Optional<FormationMachine> lockByCode(String code);
}
