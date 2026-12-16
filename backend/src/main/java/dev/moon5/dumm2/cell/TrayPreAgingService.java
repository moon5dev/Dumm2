package dev.moon5.dumm2.cell;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import lombok.RequiredArgsConstructor;
import org.springframework.core.env.Environment;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
@RequiredArgsConstructor
class TrayPreAgingService {
    private final TrayRepository trays;
    private final TraySlotRepository slots;
    private final TrayPreAgingRepository runs;
    private final Clock clock;
    private final Environment environment;

    enum Status {
        NOT_STARTED,
        IN_PROGRESS,
        READY_TO_COMPLETE,
        COMPLETED
    }

    record Progress(
            String trayCode,
            Status status,
            int cellCountAtStart,
            Instant startedAt,
            Instant readyAt,
            Instant completedAt) {
        static Progress from(TrayPreAging run, Instant now) {
            Status status;
            if (run.getCompletedAt() != null) {
                status = Status.COMPLETED;
            } else if (run.canCompleteAt(now)) {
                status = Status.READY_TO_COMPLETE;
            } else {
                status = Status.IN_PROGRESS;
            }
            return new Progress(
                    run.getTrayCode(),
                    status,
                    run.getCellCount(),
                    run.getStartedAt(),
                    run.getReadyAt(),
                    run.getCompletedAt());
        }
    }

    @Transactional(readOnly = true)
    public Progress current(String code) {
        if (!trays.existsById(code)) {
            throw unknownTray();
        }
        return runs.findByTrayCode(code)
                .map(run -> Progress.from(run, now()))
                .orElseGet(() -> new Progress(code, Status.NOT_STARTED, 0, null, null, null));
    }

    @Transactional
    public Progress start(String code) {
        var tray = trays.lockForProcessing(code).orElseThrow(this::unknownTray);
        var existing = runs.findByTrayCode(tray.getCode());
        if (existing.isPresent()) {
            return Progress.from(existing.get(), now());
        }
        int count = slots.countByTrayCodeAndCellIdIsNotNull(code);
        if (count == 0) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "빈 트레이는 프리에이징을 시작할 수 없습니다.");
        }
        var startedAt = now();
        var minimumWait = environment.matchesProfiles("demo") ? Duration.ofMinutes(1) : Duration.ofHours(24);
        var run = runs.save(new TrayPreAging(code, count, startedAt, minimumWait));
        return Progress.from(run, startedAt);
    }

    @Transactional
    public Progress complete(String code) {
        var tray = trays.lockForProcessing(code).orElseThrow(this::unknownTray);
        var run = runs.findByTrayCode(tray.getCode())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.CONFLICT, "프리에이징을 먼저 시작하세요."));
        var now = now();
        if (!run.complete(now)) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT, "최소 대기 시간을 채우지 못했습니다. 완료 가능 시각은 " + run.getReadyAt() + "입니다.");
        }
        return Progress.from(run, now);
    }

    private Instant now() {
        return clock.instant().truncatedTo(ChronoUnit.MICROS);
    }

    private ResponseStatusException unknownTray() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "트레이를 찾을 수 없습니다.");
    }
}
