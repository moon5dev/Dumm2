package dev.moon5.minimes.controlplan.domain;

import dev.moon5.minimes.common.RevisionStatus;
import dev.moon5.minimes.masterdata.domain.Item;
import dev.moon5.minimes.masterdata.domain.ItemType;
import dev.moon5.minimes.masterdata.domain.WorkCenter;
import dev.moon5.minimes.operation.domain.CharacteristicType;
import dev.moon5.minimes.operation.domain.Operation;
import dev.moon5.minimes.operation.domain.OperationCharacteristic;
import dev.moon5.minimes.routing.domain.Routing;
import dev.moon5.minimes.routing.domain.RoutingOperation;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 학습 과제: ControlPlan.approve() 구현 후 @Disabled를 지우고 통과시킬 것.
 * 라우팅을 승인 상태로 만들어야 하므로 RoutingTest(Routing.approve())를 먼저 끝낼 것.
 */
@Disabled("TODO(학습): Routing.approve(), ControlPlan.approve() 구현 후 활성화")
class ControlPlanTest {

    private final Item motor = new Item("FG-DM100", "DM-100 BLDC 쿨링팬 모터", ItemType.FINISHED, "EA");
    private final WorkCenter screwCell = new WorkCenter("WC-SCREW", "자동 체결기");
    private final LocalDate today = LocalDate.of(2026, 9, 16);

    private final Operation screw = new Operation("OP-SCREW", "나사 체결", screwCell, null);
    private final OperationCharacteristic torque =
            screw.addCharacteristic(1, "체결 토크", CharacteristicType.VARIABLE, "N·m", null);

    private final Operation eol = new Operation("OP-EOL", "EOL 성능 검사", null, null);
    private final OperationCharacteristic noise =
            eol.addCharacteristic(1, "소음", CharacteristicType.VARIABLE, "dB(A)", null);

    private Routing routing;
    private RoutingOperation screwStep;

    private Routing approvedRouting() {
        routing = new Routing("RT-FAN-ASSY", "쿨링팬 모터 조립", 1, "최초 제정");
        screwStep = routing.addOperation(30, screw, null, 15, null);
        routing.approve("PE-PARK");
        return routing;
    }

    private ControlPlanItem.ControlPlanItemBuilder torqueItem() {
        return ControlPlanItem.builder()
                .routingOperation(screwStep).characteristic(torque)
                .nominal(new BigDecimal("0.45")).lsl(new BigDecimal("0.40")).usl(new BigDecimal("0.50"))
                .frequency(SamplingFrequency.EVERY_UNIT).sampleSize(3);
    }

    private ControlPlan completeDraft() {
        ControlPlan plan = new ControlPlan("CP-FG-DM100", 1, motor, approvedRouting(), true, "최초 제정");
        plan.addItem(torqueItem().build());
        return plan;
    }

    @Test
    @DisplayName("규격이 모두 채워진 DRAFT 관리계획서를 승인하면 APPROVED가 되고 승인 정보가 기록된다")
    void approveDraft() {
        ControlPlan plan = completeDraft();

        plan.approve("QA-KIM", today);

        assertThat(plan.getStatus()).isEqualTo(RevisionStatus.APPROVED);
        assertThat(plan.getApprovedBy()).isEqualTo("QA-KIM");
        assertThat(plan.getApprovedAt()).isNotNull();
        assertThat(plan.getEffectiveFrom()).isEqualTo(today);
    }

    @Test
    @DisplayName("이미 승인된 관리계획서는 다시 승인할 수 없다")
    void cannotApproveTwice() {
        ControlPlan plan = completeDraft();
        plan.approve("QA-KIM", today);

        assertThatThrownBy(() -> plan.approve("QA-LEE", today))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    @DisplayName("승인되지 않은 라우팅을 참조하는 관리계획서는 승인할 수 없다")
    void routingMustBeApproved() {
        Routing draftRouting = new Routing("RT-FAN-ASSY", "쿨링팬 모터 조립", 2, "공정 추가");
        RoutingOperation step = draftRouting.addOperation(30, screw, null, 15, null);
        ControlPlan plan = new ControlPlan("CP-FG-DM100", 2, motor, draftRouting, true, "라우팅 개정 반영");
        plan.addItem(torqueItem().routingOperation(step).build());

        assertThatThrownBy(() -> plan.approve("QA-KIM", today))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    @DisplayName("라우팅 공정의 측정 항목 중 규격 행이 빠진 것이 있으면 승인할 수 없다")
    void allCharacteristicsNeedItem() {
        ControlPlan plan = new ControlPlan("CP-FG-DM100", 1, motor, approvedRouting(), true, "최초 제정");
        // 체결 토크 행을 넣지 않음

        assertThatThrownBy(() -> plan.approve("QA-KIM", today))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    @DisplayName("공정에 정의되지 않은 측정 항목의 규격 행이 있으면 승인할 수 없다")
    void characteristicMustBelongToOperation() {
        ControlPlan plan = completeDraft();
        plan.addItem(ControlPlanItem.builder()
                .routingOperation(screwStep).characteristic(noise)   // 소음은 EOL 공정의 항목
                .usl(new BigDecimal("45"))
                .frequency(SamplingFrequency.EVERY_UNIT).sampleSize(1)
                .build());

        assertThatThrownBy(() -> plan.approve("QA-KIM", today))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    @DisplayName("상/하한이 모두 없는 계량형 항목이 있으면 승인할 수 없다")
    void variableItemNeedsLimit() {
        ControlPlan plan = new ControlPlan("CP-FG-DM100", 1, motor, approvedRouting(), true, "최초 제정");
        plan.addItem(torqueItem().lsl(null).usl(null).build());

        assertThatThrownBy(() -> plan.approve("QA-KIM", today))
                .isInstanceOf(IllegalStateException.class);
    }

}
