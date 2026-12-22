package dev.moon5.dumm2.cell;

import jakarta.persistence.*;
import java.time.Duration;
import java.time.Instant;
import lombok.*;

@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
class TrayAging {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String trayCode;
    private Instant startedAt;
    private Instant readyAt;
    private Instant completedAt;

    TrayAging(String trayCode, Instant startedAt, Duration minimumWait) {
        this.trayCode = trayCode;
        this.startedAt = startedAt;
        // 설정이 바뀌어도 시작할 때 정한 기한을 보존한다.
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
