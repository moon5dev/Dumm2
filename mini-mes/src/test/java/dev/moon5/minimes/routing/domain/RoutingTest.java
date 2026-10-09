package dev.moon5.minimes.routing.domain;

import dev.moon5.minimes.common.RevisionStatus;
import dev.moon5.minimes.masterdata.domain.WorkCenter;
import dev.moon5.minimes.operation.domain.Operation;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** 라우팅의 승인 규칙과 공정 추가 규칙. */
class RoutingTest {

    private final WorkCenter screwCell = new WorkCenter("WC-SCREW", "자동 체결기");
    private final Operation screw = new Operation("OP-SCREW", "나사 체결", screwCell, null);

    private Routing draftWithOneOperation() {
        Routing routing = new Routing("RT-FAN-ASSY", "쿨링팬 모터 조립", 1, "최초 제정");
        routing.addOperation(30, screw, null, 15, null);
        return routing;
    }

    @Test
    @DisplayName("같은 공정 순서는 두 번 추가할 수 없다")
    void cannotAddDuplicatedSeq() {
        Routing routing = draftWithOneOperation();   // 30공정이 이미 있다

        assertThatThrownBy(() -> routing.addOperation(30, screw, null, 20, null))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("승인자 없이 승인할 수 없다")
    void approverIsRequired() {
        Routing routing = draftWithOneOperation();

        assertThatThrownBy(() -> routing.approve(null))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> routing.approve(" "))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("DRAFT 라우팅을 승인하면 APPROVED가 되고 승인 정보가 기록된다")
    void approveDraft() {
        Routing routing = draftWithOneOperation();

        routing.approve("PE-PARK");

        assertThat(routing.getStatus()).isEqualTo(RevisionStatus.APPROVED);
        assertThat(routing.getApprovedBy()).isEqualTo("PE-PARK");
        assertThat(routing.getApprovedAt()).isNotNull();
    }

    @Test
    @DisplayName("이미 승인된 라우팅은 다시 승인할 수 없다")
    void cannotApproveTwice() {
        Routing routing = draftWithOneOperation();
        routing.approve("PE-PARK");

        assertThatThrownBy(() -> routing.approve("PE-LEE"))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    @DisplayName("공정이 없는 라우팅은 승인할 수 없다")
    void cannotApproveEmpty() {
        Routing routing = new Routing("RT-FAN-ASSY", "쿨링팬 모터 조립", 1, "최초 제정");

        assertThatThrownBy(() -> routing.approve("PE-PARK"))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    @DisplayName("승인된 라우팅에는 공정을 추가할 수 없다")
    void cannotModifyApproved() {
        Routing routing = draftWithOneOperation();
        routing.approve("PE-PARK");

        assertThatThrownBy(() -> routing.addOperation(40, screw, null, 15, null))
                .isInstanceOf(IllegalStateException.class);
    }

}
