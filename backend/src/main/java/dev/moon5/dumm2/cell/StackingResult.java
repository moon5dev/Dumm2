package dev.moon5.dumm2.cell;

import jakarta.persistence.Entity;
import jakarta.persistence.PrimaryKeyJoinColumn;
import lombok.*;

@Entity
@PrimaryKeyJoinColumn(name = "history_id")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
class StackingResult extends CellProcessHistory {
    private String stackerCode;
    private String cathodeLot;
    private String anodeLot;
    private String separatorLot;

    StackingResult(Cell cell, Stacker stacker) {
        super(cell, ProcessCode.STACKING);
        stackerCode = stacker.getCode();
        cathodeLot = stacker.getCathodeLot();
        anodeLot = stacker.getAnodeLot();
        separatorLot = stacker.getSeparatorLot();
    }
}
