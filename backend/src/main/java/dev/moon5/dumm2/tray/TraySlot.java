package dev.moon5.dumm2.tray;

import jakarta.persistence.*;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import lombok.Getter;

@Entity
@Getter
class TraySlot {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String trayCode;
    private int slotNo;
    private Long cellId;
    private Instant loadedAt;

    void load(long idOfCell) {
        cellId = idOfCell;
        loadedAt = Instant.now().truncatedTo(ChronoUnit.MICROS);
    }
}
