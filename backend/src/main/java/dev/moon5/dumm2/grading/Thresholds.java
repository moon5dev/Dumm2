package dev.moon5.dumm2.grading;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;

/**
 * 판정 기준 한 벌. 용량은 높을수록, 내부저항과 자가방전은 낮을수록 좋다. 경계값은 좋은 쪽 등급에 포함한다(60.00 Ah는 A).
 *
 * <p>이름이 대문자 한 글자로 끝나면 기본 이름 규칙이 밑줄을 넣지 않으므로(capacity_mina) 컬럼 이름을 적는다.
 *
 * <p>DB와 스프링 없이 판정 규칙만 단위 테스트할 수 있도록 계산을 여기에 둔다.
 */
@Embeddable
record Thresholds(
        @NotNull
        @DecimalMin(value = "0", inclusive = false)
        @Digits(integer = 3, fraction = 2)
        @Column(name = "capacity_min_a")
        BigDecimal capacityMinA,

        @NotNull
        @DecimalMin(value = "0", inclusive = false)
        @Digits(integer = 3, fraction = 2)
        @Column(name = "capacity_min_b")
        BigDecimal capacityMinB,

        @NotNull
        @DecimalMin(value = "0", inclusive = false)
        @Digits(integer = 2, fraction = 3)
        @Column(name = "acir_max_a")
        BigDecimal acirMaxA,

        @NotNull
        @DecimalMin(value = "0", inclusive = false)
        @Digits(integer = 2, fraction = 3)
        @Column(name = "acir_max_b")
        BigDecimal acirMaxB,

        @NotNull @DecimalMin("0") @Digits(integer = 2, fraction = 3) @Column(name = "self_discharge_max_a")
        BigDecimal selfDischargeMaxA,

        @NotNull @DecimalMin("0") @Digits(integer = 2, fraction = 3) @Column(name = "self_discharge_max_b")
        BigDecimal selfDischargeMaxB) {

    /** A 기준이 B 기준보다 느슨하면 B 등급이 생길 수 없다. */
    boolean aIsStricterThanB() {
        return capacityMinA.compareTo(capacityMinB) >= 0
                && acirMaxA.compareTo(acirMaxB) <= 0
                && selfDischargeMaxA.compareTo(selfDischargeMaxB) <= 0;
    }

    boolean sameAs(Thresholds other) {
        return capacityMinA.compareTo(other.capacityMinA) == 0
                && capacityMinB.compareTo(other.capacityMinB) == 0
                && acirMaxA.compareTo(other.acirMaxA) == 0
                && acirMaxB.compareTo(other.acirMaxB) == 0
                && selfDischargeMaxA.compareTo(other.selfDischargeMaxA) == 0
                && selfDischargeMaxB.compareTo(other.selfDischargeMaxB) == 0;
    }

    Thresholds scaled() {
        return new Thresholds(
                capacityMinA.setScale(2, RoundingMode.UNNECESSARY),
                capacityMinB.setScale(2, RoundingMode.UNNECESSARY),
                acirMaxA.setScale(3, RoundingMode.UNNECESSARY),
                acirMaxB.setScale(3, RoundingMode.UNNECESSARY),
                selfDischargeMaxA.setScale(3, RoundingMode.UNNECESSARY),
                selfDischargeMaxB.setScale(3, RoundingMode.UNNECESSARY));
    }

    /** 항목마다 등급을 매기고 가장 나쁜 등급을 고른다. A가 아닌 항목은 이유를 남긴다. */
    Judgement judge(Measurement measurement) {
        var reasons = new ArrayList<String>();
        var grade = atLeast("용량", measurement.capacityAh(), capacityMinA, capacityMinB, "Ah", reasons)
                .worse(atMost("내부저항", measurement.acirMilliohm(), acirMaxA, acirMaxB, "mΩ", reasons))
                .worse(atMost(
                        "자가방전",
                        measurement.selfDischargeMvPerDay(),
                        selfDischargeMaxA,
                        selfDischargeMaxB,
                        "mV/일",
                        reasons));
        return new Judgement(grade, List.copyOf(reasons));
    }

    record Judgement(Grade grade, List<String> reasons) {}

    private static Grade atLeast(
            String item, BigDecimal value, BigDecimal minA, BigDecimal minB, String unit, List<String> reasons) {
        if (value.compareTo(minA) >= 0) {
            return Grade.A;
        }
        var grade = value.compareTo(minB) >= 0 ? Grade.B : Grade.NG;
        var limit = grade == Grade.B ? "A는 " + text(minA, unit) : "B는 " + text(minB, unit);
        reasons.add(reason(item, value, unit, grade, limit + " 이상"));
        return grade;
    }

    private static Grade atMost(
            String item, BigDecimal value, BigDecimal maxA, BigDecimal maxB, String unit, List<String> reasons) {
        if (value.compareTo(maxA) <= 0) {
            return Grade.A;
        }
        var grade = value.compareTo(maxB) <= 0 ? Grade.B : Grade.NG;
        var limit = grade == Grade.B ? "A는 " + text(maxA, unit) : "B는 " + text(maxB, unit);
        reasons.add(reason(item, value, unit, grade, limit + " 이하"));
        return grade;
    }

    /** 예: 용량 59.50 Ah → B (A는 60.00 Ah 이상) */
    private static String reason(String item, BigDecimal value, String unit, Grade grade, String limit) {
        return item + " " + text(value, unit) + " → " + grade.label() + " (" + limit + ")";
    }

    private static String text(BigDecimal value, String unit) {
        return value.toPlainString() + " " + unit;
    }
}
