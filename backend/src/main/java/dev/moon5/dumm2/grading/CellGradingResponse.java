package dev.moon5.dumm2.grading;

import dev.moon5.dumm2.cell.CellId;
import java.time.Instant;
import java.util.List;

/** 판정 이유는 저장하지 않고, 저장한 측정값과 그때 적용한 기준으로 다시 계산한다. */
record CellGradingResponse(
        String cellId, Grade grade, int ruleVersion, Measurement measurement, List<String> reasons, Instant gradedAt) {

    static CellGradingResponse from(CellGrading grading, GradingRule rule) {
        var judgement = rule.getThresholds().judge(grading.measurement());
        // 기준과 측정값은 바뀌지 않으므로 다시 계산한 등급은 저장한 등급과 같아야 한다.
        if (judgement.grade() != grading.getGrade()) {
            throw new IllegalStateException("저장한 등급과 다시 계산한 등급이 다릅니다: " + CellId.format(grading.getCellId()));
        }
        return new CellGradingResponse(
                CellId.format(grading.getCellId()),
                grading.getGrade(),
                rule.getVersion(),
                grading.measurement(),
                judgement.reasons(),
                grading.getGradedAt());
    }
}
