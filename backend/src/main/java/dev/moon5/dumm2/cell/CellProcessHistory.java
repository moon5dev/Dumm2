package dev.moon5.dumm2.cell;

import jakarta.persistence.*;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import lombok.*;

@Entity
@Inheritance(strategy = InheritanceType.JOINED)
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
abstract class CellProcessHistory {
    enum ProcessCode {
        STACKING,
        PACKAGING,
        SEALING
    }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private Cell cell;

    @Enumerated(EnumType.STRING)
    private ProcessCode processCode;

    private Instant completedAt;

    CellProcessHistory(Cell cell, ProcessCode processCode) {
        this.cell = cell;
        this.processCode = processCode;
        // PostgreSQL 재조회와 최초 응답의 정밀도를 맞춘다.
        completedAt = Instant.now().truncatedTo(ChronoUnit.MICROS);
    }
}
