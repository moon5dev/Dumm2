package dev.moon5.dumm2.cell;

import jakarta.persistence.Entity;
import jakarta.persistence.PrimaryKeyJoinColumn;
import lombok.*;

@Entity
@PrimaryKeyJoinColumn(name = "history_id")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
class PackagingResult extends CellProcessHistory {
    private String pouchFilmLot;

    PackagingResult(Cell cell, String lot) {
        super(cell, ProcessCode.PACKAGING);
        pouchFilmLot = lot;
    }
}
