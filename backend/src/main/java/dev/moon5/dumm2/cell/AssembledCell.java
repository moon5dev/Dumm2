package dev.moon5.dumm2.cell;

import jakarta.persistence.*;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;
import lombok.*;

@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
class AssembledCell {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String orderNo;
    private String stackerCode;
    private UUID requestId;
    private String cathodeLot;
    private String anodeLot;
    private String separatorLot;
    private Instant assembledAt;
    private String pouchFilmLot;
    private Instant packagedAt;
    private String electrolyteLot;
    private Instant sealedAt;

    void recordPackaging(String lot) {
        pouchFilmLot = lot;
        packagedAt = Instant.now().truncatedTo(ChronoUnit.MICROS);
    }

    void recordSealing(String lot) {
        electrolyteLot = lot;
        sealedAt = Instant.now().truncatedTo(ChronoUnit.MICROS);
    }

    AssembledCell(AssembleCellRequest request, Stacker stacker) {
        orderNo = request.orderNo();
        stackerCode = stacker.getCode();
        requestId = request.requestId();
        cathodeLot = stacker.getCathodeLot();
        anodeLot = stacker.getAnodeLot();
        separatorLot = stacker.getSeparatorLot();
        assembledAt = Instant.now();
    }
}
