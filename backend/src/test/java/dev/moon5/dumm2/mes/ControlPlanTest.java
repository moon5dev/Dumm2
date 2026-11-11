package dev.moon5.dumm2.mes;

import java.math.BigDecimal;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatIllegalStateException;

class ControlPlanTest {
    private static final BigDecimal MIN = new BigDecimal("0.300");
    private static final BigDecimal MAX = new BigDecimal("0.450");
    private final Routing routing = new Routing("RT-FAN", 1);
    private final RoutingStep assembly = routing.addStep(30, "PCB 체결", "WC-ASM");
    private final ControlPlan plan = new ControlPlan("DM-100", "표준형 팬 모터", 1, routing);

    @Test
    void requiresAtLeastOnePointForApproval() {
        assertThatIllegalStateException().isThrownBy(plan::approve);
        assertThat(plan.status).isEqualTo(ControlPlan.Status.DRAFT);
    }

    @Test
    void acceptsPointsOnlyFromItsOwnRouting() {
        var otherRouting = new Routing("RT-OTHER", 1);
        var sameNumber = otherRouting.addStep(30, "다른 공정", "WC-OTHER");

        assertThatIllegalArgumentException().isThrownBy(() -> addTorque(sameNumber, MIN, MAX));
        assertThat(plan.points).isEmpty();
    }

    @Test
    void rejectsAnInvertedRangeAndARepeatedPoint() {
        assertThatIllegalArgumentException().isThrownBy(() -> addTorque(assembly, MAX, MIN));
        assertThat(plan.points).isEmpty();

        addTorque(assembly, MIN, MAX);
        assertThatIllegalArgumentException().isThrownBy(() -> addTorque(assembly, MIN, MAX));
        assertThat(plan.points).hasSize(1);
    }

    @Test
    void identifiesPointsByCharacteristicNotDisplayName() {
        plan.addPoint(assembly, ControlPoint.Characteristic.TORQUE, "Tightening torque", MIN, MAX, "N·m", "토크 렌치");

        assertThatIllegalArgumentException().isThrownBy(() -> addTorque(assembly, MIN, MAX));
        assertThat(plan.pointsOf(ControlPoint.Characteristic.TORQUE)).hasSize(1);
        assertThat(plan.pointsOf(ControlPoint.Characteristic.SPEED)).isEmpty();
    }

    @Test
    void freezesControlPointsAfterApproval() {
        addTorque(assembly, MIN, MAX);
        var anotherStep = routing.addStep(40, "완성품 검사", "WC-EOL");
        plan.approve();

        assertThat(plan.status).isEqualTo(ControlPlan.Status.APPROVED);
        assertThatIllegalStateException().isThrownBy(() -> addTorque(anotherStep, MIN, MAX));
        assertThatIllegalStateException().isThrownBy(plan::approve);
        assertThat(plan.points).hasSize(1);
    }

    private void addTorque(RoutingStep step, BigDecimal min, BigDecimal max) {
        plan.addPoint(step, ControlPoint.Characteristic.TORQUE, "체결 토크", min, max, "N·m", "토크 렌치");
    }
}
