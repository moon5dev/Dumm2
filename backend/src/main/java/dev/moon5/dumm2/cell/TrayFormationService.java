package dev.moon5.dumm2.cell;

import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
@RequiredArgsConstructor
class TrayFormationService {
    private final TrayRepository trays;
    private final TrayPreAgingRepository preAgings;
    private final TrayFormationRepository formations;
    private final FormationMachineRepository machines;
    private final Clock clock;

    enum Status {
        NOT_STARTED,
        IN_FORMATION,
        TRACKED_OUT
    }

    record Progress(
            String trayCode,
            Status status,
            String machineCode,
            Integer positionNo,
            Instant trackedInAt,
            Instant trackedOutAt) {
        static Progress notStarted(String trayCode) {
            return new Progress(trayCode, Status.NOT_STARTED, null, null, null, null);
        }

        static Progress from(TrayFormation formation) {
            return new Progress(
                    formation.getTrayCode(),
                    formation.isTrackedOut() ? Status.TRACKED_OUT : Status.IN_FORMATION,
                    formation.getMachineCode(),
                    formation.getPositionNo(),
                    formation.getTrackedInAt(),
                    formation.getTrackedOutAt());
        }
    }

    record Position(int positionNo, String trayCode, Instant trackedInAt) {}

    record Machine(String code, List<Position> positions) {}

    @Transactional(readOnly = true)
    public Progress current(String trayCode) {
        if (!trays.existsById(trayCode)) {
            throw unknownTray();
        }
        return formations.findByTrayCode(trayCode).map(Progress::from).orElseGet(() -> Progress.notStarted(trayCode));
    }

    /** 화성기마다 1~8번 칸과 지금 들어 있는 트레이. 반출한 트레이는 빈 칸으로 보인다. */
    @Transactional(readOnly = true)
    public List<Machine> machines() {
        var occupied = formations.findByTrackedOutAtIsNull().stream()
                .collect(Collectors.groupingBy(
                        TrayFormation::getMachineCode,
                        Collectors.toMap(TrayFormation::getPositionNo, Function.identity())));
        return machines.findAll(Sort.by("code")).stream()
                .map(machine ->
                        new Machine(machine.getCode(), positions(occupied.getOrDefault(machine.getCode(), Map.of()))))
                .toList();
    }

    private static List<Position> positions(Map<Integer, TrayFormation> occupied) {
        return IntStream.rangeClosed(1, FormationMachine.POSITIONS)
                .mapToObj(no -> {
                    var formation = occupied.get(no);
                    return formation == null
                            ? new Position(no, null, null)
                            : new Position(no, formation.getTrayCode(), formation.getTrackedInAt());
                })
                .toList();
    }

    @Transactional
    public Progress trackIn(String trayCode, String machineCode, int positionNo) {
        // 트레이 → 화성기 순서로 잠근다. 반대 순서로 잠그는 코드가 없어야 교착이 생기지 않는다.
        var tray = trays.lockForProcessing(trayCode).orElseThrow(this::unknownTray);
        var machine = machines.lockByCode(machineCode).orElseThrow(this::unknownMachine);
        var existing = formations.findByTrayCode(tray.getCode());
        if (existing.isPresent()) {
            var formation = existing.get();
            if (formation.isAt(machine.getCode(), positionNo)) {
                return Progress.from(formation);
            }
            throw conflict("이미 " + formation.getMachineCode() + " " + formation.getPositionNo() + "번 칸에 투입한 트레이입니다.");
        }
        boolean preAged = preAgings
                .findByTrayCode(tray.getCode())
                .map(run -> run.getCompletedAt() != null)
                .orElse(false);
        if (!preAged) {
            throw conflict("프리에이징을 완료한 트레이만 화성기에 투입할 수 있습니다.");
        }
        if (formations.existsByMachineCodeAndPositionNoAndTrackedOutAtIsNull(machine.getCode(), positionNo)) {
            throw conflict(machine.getCode() + " " + positionNo + "번 칸에 다른 트레이가 있습니다.");
        }
        var formation = formations.save(new TrayFormation(tray.getCode(), machine.getCode(), positionNo, now()));
        return Progress.from(formation);
    }

    @Transactional
    public Progress trackOut(String trayCode) {
        var tray = trays.lockForProcessing(trayCode).orElseThrow(this::unknownTray);
        var formation = formations.findByTrayCode(tray.getCode()).orElseThrow(() -> conflict("화성기에 투입하지 않은 트레이입니다."));
        formation.trackOut(now());
        return Progress.from(formation);
    }

    private Instant now() {
        return clock.instant().truncatedTo(ChronoUnit.MICROS);
    }

    private static ResponseStatusException conflict(String message) {
        return new ResponseStatusException(HttpStatus.CONFLICT, message);
    }

    private ResponseStatusException unknownTray() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "트레이를 찾을 수 없습니다.");
    }

    private ResponseStatusException unknownMachine() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "화성기를 찾을 수 없습니다.");
    }
}
