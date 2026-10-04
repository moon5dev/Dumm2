package dev.moon5.minimes.controlplan.domain;

import dev.moon5.minimes.operation.domain.CharacteristicType;
import dev.moon5.minimes.operation.domain.Operation;
import dev.moon5.minimes.operation.domain.OperationCharacteristic;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 학습 과제: ControlPlanItem.judge() 구현 후 @Disabled를 지우고 통과시킬 것.
 * 규칙이 애매하다고 느껴지면 테스트를 먼저 고치고, 이유를 docs/adr에 남긴다.
 */
@Disabled("TODO(학습): ControlPlanItem.judge() 구현 후 활성화")
class ControlPlanItemTest {

    private final Operation eol = new Operation("OP-EOL", "EOL 성능 검사", null, null);
    private final OperationCharacteristic torque =
            eol.addCharacteristic(1, "체결 토크", CharacteristicType.VARIABLE, "N·m", null);
    private final OperationCharacteristic noise =
            eol.addCharacteristic(2, "소음", CharacteristicType.VARIABLE, "dB(A)", null);
    private final OperationCharacteristic appearance =
            eol.addCharacteristic(3, "외관", CharacteristicType.ATTRIBUTE, null, null);

    private ControlPlanItem torqueItem() {
        return ControlPlanItem.builder()
                .characteristic(torque)
                .nominal(new BigDecimal("0.45")).lsl(new BigDecimal("0.40")).usl(new BigDecimal("0.50"))
                .frequency(SamplingFrequency.EVERY_UNIT).sampleSize(3)
                .build();
    }

    @Test
    @DisplayName("규격 안의 값은 OK")
    void withinSpec() {
        assertThat(torqueItem().judge(new BigDecimal("0.47"))).isEqualTo(Judgment.OK);
    }

    @Test
    @DisplayName("상한/하한과 같은 값은 OK (경계 포함)")
    void boundaryIsOk() {
        assertThat(torqueItem().judge(new BigDecimal("0.40"))).isEqualTo(Judgment.OK);
        assertThat(torqueItem().judge(new BigDecimal("0.50"))).isEqualTo(Judgment.OK);
    }

    @Test
    @DisplayName("규격을 벗어나면 NG")
    void outOfSpec() {
        assertThat(torqueItem().judge(new BigDecimal("0.39"))).isEqualTo(Judgment.NG);
        assertThat(torqueItem().judge(new BigDecimal("0.501"))).isEqualTo(Judgment.NG);
    }

    @Test
    @DisplayName("상한만 있는 편측 규격 (소음 ≤ 45dB)")
    void upperOnly() {
        ControlPlanItem item = ControlPlanItem.builder()
                .characteristic(noise)
                .usl(new BigDecimal("45"))
                .frequency(SamplingFrequency.EVERY_UNIT).sampleSize(1)
                .build();

        assertThat(item.judge(new BigDecimal("10"))).isEqualTo(Judgment.OK);
        assertThat(item.judge(new BigDecimal("45.1"))).isEqualTo(Judgment.NG);
    }

    @Test
    @DisplayName("계수형 항목에 측정값 판정을 요청하면 예외")
    void attributeCannotBeJudgedByValue() {
        ControlPlanItem item = ControlPlanItem.builder()
                .characteristic(appearance)
                .frequency(SamplingFrequency.EVERY_UNIT).sampleSize(1)
                .build();

        assertThatThrownBy(() -> item.judge(BigDecimal.ONE))
                .isInstanceOf(IllegalStateException.class);
    }

}
