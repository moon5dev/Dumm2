package dev.moon5.dumm2.grading;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** 판정 규칙만 확인한다. DB와 스프링 없이 돈다. 기준은 공장 설정의 v1이다. */
class ThresholdsTest {
    static final Thresholds V1 = new Thresholds(
            new BigDecimal("60.00"),
            new BigDecimal("59.00"),
            new BigDecimal("0.800"),
            new BigDecimal("1.000"),
            new BigDecimal("0.100"),
            new BigDecimal("0.200"));

    static Measurement measured(String capacityAh, String acirMilliohm, String selfDischargeMvPerDay) {
        return new Measurement(
                new BigDecimal(capacityAh), new BigDecimal(acirMilliohm), new BigDecimal(selfDischargeMvPerDay));
    }

    @Test
    void cellOnEveryABoundaryIsA() {
        var judgement = V1.judge(measured("60.00", "0.800", "0.100"));

        assertThat(judgement.grade()).isEqualTo(Grade.A);
        assertThat(judgement.reasons()).isEmpty();
    }

    @ParameterizedTest(name = "용량 {0} Ah → {1}")
    @CsvSource({"60.01, A", "59.99, B", "59.00, B", "58.99, NG"})
    void higherCapacityIsBetter(String capacity, Grade expected) {
        assertThat(V1.judge(measured(capacity, "0.500", "0.050")).grade()).isEqualTo(expected);
    }

    @ParameterizedTest(name = "내부저항 {0} mΩ → {1}")
    @CsvSource({"0.799, A", "0.801, B", "1.000, B", "1.001, NG"})
    void lowerResistanceIsBetter(String acir, Grade expected) {
        assertThat(V1.judge(measured("61.00", acir, "0.050")).grade()).isEqualTo(expected);
    }

    @ParameterizedTest(name = "자가방전 {0} mV/일 → {1}")
    @CsvSource({"0.000, A", "0.101, B", "0.200, B", "0.201, NG"})
    void lowerSelfDischargeIsBetter(String selfDischarge, Grade expected) {
        assertThat(V1.judge(measured("61.00", "0.500", selfDischarge)).grade()).isEqualTo(expected);
    }

    @Test
    void worstItemDecidesTheGradeAndEveryMissedItemGivesAReason() {
        var judgement = V1.judge(measured("59.50", "0.700", "0.250"));

        assertThat(judgement.grade()).isEqualTo(Grade.NG);
        assertThat(judgement.reasons())
                .containsExactly("용량 59.50 Ah → B (A는 60.00 Ah 이상)", "자가방전 0.250 mV/일 → 불량 (B는 0.200 mV/일 이하)");
    }

    @Test
    void ruleWhoseAIsLooserThanBIsInvalid() {
        var looserA = new Thresholds(
                new BigDecimal("58.00"),
                new BigDecimal("59.00"),
                new BigDecimal("0.800"),
                new BigDecimal("1.000"),
                new BigDecimal("0.100"),
                new BigDecimal("0.200"));

        assertThat(V1.aIsStricterThanB()).isTrue();
        assertThat(looserA.aIsStricterThanB()).isFalse();
    }

    @Test
    void sameValueWithDifferentScaleIsTheSameMeasurement() {
        assertThat(measured("60.5", "0.8", "0.1").sameAs(measured("60.50", "0.800", "0.100")))
                .isTrue();
        assertThat(measured("60.5", "0.8", "0.1").sameAs(measured("60.51", "0.800", "0.100")))
                .isFalse();
    }
}
