package dev.moon5.dumm2.tray;

import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

// 프리에이징과 구조가 같다. 같은 구조가 세 번째로 생기면 공통 코드로 묶는다.
@Service
@RequiredArgsConstructor
class TrayAgingService {
    private final TrayRepository trays;
    private final TrayFormationRepository formations;
    private final TrayAgingRepository runs;
    private final MinimumWaits minimumWaits;
    private final Clock clock;

    enum Status {
        NOT_STARTED,
        IN_PROGRESS,
        READY_TO_COMPLETE,
        COMPLETED
    }

    record Progress(String trayCode, Status status, Instant startedAt, Instant readyAt, Instant completedAt) {
        static Progress notStarted(String trayCode) {
            return new Progress(trayCode, Status.NOT_STARTED, null, null, null);
        }

        static Progress from(TrayAging run, Instant now) {
            Status status;
            if (run.getCompletedAt() != null) {
                status = Status.COMPLETED;
            } else if (run.canCompleteAt(now)) {
                status = Status.READY_TO_COMPLETE;
            } else {
                status = Status.IN_PROGRESS;
            }
            return new Progress(run.getTrayCode(), status, run.getStartedAt(), run.getReadyAt(), run.getCompletedAt());
        }
    }

    @Transactional(readOnly = true)
    public Progress current(String code) {
        if (!trays.existsById(code)) {
            throw unknownTray();
        }
        return runs.findByTrayCode(code)
                .map(run -> Progress.from(run, now()))
                .orElseGet(() -> Progress.notStarted(code));
    }

    @Transactional
    public Progress start(String code) {
        var tray = trays.lockForProcessing(code).orElseThrow(this::unknownTray);
        var existing = runs.findByTrayCode(tray.getCode());
        if (existing.isPresent()) {
            return Progress.from(existing.get(), now());
        }
        boolean trackedOut = formations
                .findByTrayCode(tray.getCode())
                .map(TrayFormation::isTrackedOut)
                .orElse(false);
        if (!trackedOut) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "화성기에서 반출한 트레이만 에이징을 시작할 수 있습니다.");
        }
        var startedAt = now();
        var run = runs.save(new TrayAging(tray.getCode(), startedAt, minimumWaits.aging()));
        return Progress.from(run, startedAt);
    }

    @Transactional
    public Progress complete(String code) {
        var tray = trays.lockForProcessing(code).orElseThrow(this::unknownTray);
        var run = runs.findByTrayCode(tray.getCode())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.CONFLICT, "에이징을 먼저 시작하세요."));
        var now = now();
        if (!run.complete(now)) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT, "최소 에이징 시간을 채우지 못했습니다. 완료 가능 시각은 " + run.getReadyAt() + "입니다.");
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
