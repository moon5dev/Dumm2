package dev.moon5.dumm2.cell;

import jakarta.persistence.Entity;
import jakarta.persistence.PrimaryKeyJoinColumn;
import lombok.*;

@Entity
@PrimaryKeyJoinColumn(name = "history_id")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
class SealingResult extends CellProcessHistory {
    private String electrolyteLot;

    SealingResult(Cell cell, String lot) {
        super(cell, ProcessCode.SEALING);
        electrolyteLot = lot;
    }
}
