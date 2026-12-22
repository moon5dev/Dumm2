package dev.moon5.dumm2.grading;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * 셀 한 개의 판정용 측정값. 자릿수는 DB 컬럼과 같고, 넘으면 반올림하지 않고 거절한다.
 *
 * <p>K값은 측정 시스템이 에이징 시작·끝 OCV로 계산해 보낸다고 본다.
 */
record Measurement(
        @NotNull @DecimalMin(value = "0", inclusive = false) @Digits(integer = 3, fraction = 2)
        BigDecimal capacityAh,

        @NotNull @DecimalMin(value = "0", inclusive = false) @Digits(integer = 2, fraction = 3)
        BigDecimal acirMilliohm,

        @NotNull @DecimalMin("0") @Digits(integer = 2, fraction = 3)
        BigDecimal selfDischargeMvPerDay) {

    /** 60.5와 60.50처럼 표기만 다른 값을 같은 값으로 본다. {@code equals}는 자릿수까지 비교한다. */
    boolean sameAs(Measurement other) {
        return capacityAh.compareTo(other.capacityAh) == 0
                && acirMilliohm.compareTo(other.acirMilliohm) == 0
                && selfDischargeMvPerDay.compareTo(other.selfDischargeMvPerDay) == 0;
    }

    /** DB 컬럼과 같은 자릿수로 맞춘다. 검증을 통과한 값이라 버리는 자리가 없다. */
    Measurement scaled() {
        return new Measurement(
                capacityAh.setScale(2, RoundingMode.UNNECESSARY),
                acirMilliohm.setScale(3, RoundingMode.UNNECESSARY),
                selfDischargeMvPerDay.setScale(3, RoundingMode.UNNECESSARY));
    }
}
