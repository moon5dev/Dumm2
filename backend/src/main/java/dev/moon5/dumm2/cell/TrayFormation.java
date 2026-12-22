package dev.moon5.dumm2.cell;

import jakarta.persistence.*;
import java.time.Instant;
import lombok.*;

@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
class TrayFormation {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String trayCode;
    private String machineCode;
    private int positionNo;
    private Instant trackedInAt;
    private Instant trackedOutAt;

    TrayFormation(String trayCode, String machineCode, int positionNo, Instant trackedInAt) {
        this.trayCode = trayCode;
        this.machineCode = machineCode;
        this.positionNo = positionNo;
        this.trackedInAt = trackedInAt;
    }

    boolean isAt(String machineCode, int positionNo) {
        return this.machineCode.equals(machineCode) && this.positionNo == positionNo;
    }

    boolean isTrackedOut() {
        return trackedOutAt != null;
    }

    void trackOut(Instant now) {
        // 재전송된 반출 요청이 최초 반출 시각을 덮어쓰지 않는다.
        if (trackedOutAt == null) {
            trackedOutAt = now;
        }
    }
}
