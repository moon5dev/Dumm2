package dev.moon5.dumm2.grading;

import dev.moon5.dumm2.cell.CellId;
import dev.moon5.dumm2.tray.AgedCells;
import java.time.Clock;
import java.time.temporal.ChronoUnit;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
@RequiredArgsConstructor
class CellGradingService {
    private final AgedCells agedCells;
    private final CellGradingRepository gradings;
    private final GradingRuleRepository rules;
    private final Clock clock;

    record Result(CellGradingResponse grading, boolean created) {}

    @Transactional
    public Result grade(String cellId, Measurement measurement) {
        long cell = agedCells.lock(cellId);
        var existing = gradings.findById(cell);
        if (existing.isPresent()) {
            // 그사이 기준이 바뀌었어도 처음 판정을 그대로 돌려준다.
            if (!existing.get().measurement().sameAs(measurement)) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "이미 판정한 셀입니다. 측정값이 처음 판정과 다릅니다.");
            }
            return new Result(response(existing.get()), false);
        }
        var rule = rules.findFirstByOrderByVersionDesc().orElseThrow(() -> new IllegalStateException("판정 기준이 없습니다."));
        var grading = gradings.save(
                new CellGrading(cell, rule, measurement, clock.instant().truncatedTo(ChronoUnit.MICROS)));
        return new Result(CellGradingResponse.from(grading, rule), true);
    }

    @Transactional(readOnly = true)
    public CellGradingResponse find(String cellId) {
        return gradings.findById(CellId.parse(cellId))
                .map(this::response)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "판정하지 않은 셀입니다."));
    }

    private CellGradingResponse response(CellGrading grading) {
        var rule = rules.findById(grading.getRuleVersion()).orElseThrow();
        return CellGradingResponse.from(grading, rule);
    }
}
