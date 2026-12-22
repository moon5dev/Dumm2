package dev.moon5.dumm2.tray;

import jakarta.persistence.*;
import java.time.Duration;
import java.time.Instant;
import lombok.*;

@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
class TrayPreAging {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String trayCode;
    private int cellCount;
    private Instant startedAt;
    private Instant readyAt;
    private Instant completedAt;

    TrayPreAging(String trayCode, int cellCount, Instant startedAt, Duration minimumWait) {
        this.trayCode = trayCode;
        this.cellCount = cellCount;
        this.startedAt = startedAt;
        // 시작 후 서버가 재기동되거나 설정이 바뀌어도 최초 대기 기한을 보존한다.
        readyAt = startedAt.plus(minimumWait);
    }

    boolean canCompleteAt(Instant now) {
        return !now.isBefore(readyAt);
    }

    boolean complete(Instant now) {
        if (completedAt != null) {
            return true;
        }
        if (!canCompleteAt(now)) {
            return false;
        }
        completedAt = now;
        return true;
    }
}
