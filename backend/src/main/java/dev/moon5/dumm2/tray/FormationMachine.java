package dev.moon5.dumm2.tray;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import lombok.Getter;

@Entity
@Getter
class FormationMachine {
    /** 화성기 한 대의 트레이 칸 수. DB의 CHECK와 요청 검증도 같은 값을 쓴다. */
    static final int POSITIONS = 8;

    @Id
    private String code;
}
