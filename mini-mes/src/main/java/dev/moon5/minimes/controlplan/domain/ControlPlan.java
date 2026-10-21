package dev.moon5.minimes.controlplan.domain;

import dev.moon5.minimes.common.BaseEntity;
import dev.moon5.minimes.common.RevisionStatus;
import dev.moon5.minimes.masterdata.domain.Item;
import dev.moon5.minimes.operation.domain.CharacteristicType;
import dev.moon5.minimes.operation.domain.OperationCharacteristic;
import dev.moon5.minimes.routing.domain.Routing;
import dev.moon5.minimes.routing.domain.RoutingOperation;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 관리계획서(Control Plan) = 품목 × 라우팅(특정 리비전). "이 품목을 이 공정 흐름으로, 이 규격으로 만든다"는 승인 문서.
 * <ul>
 *   <li>품목이 어떤 라우팅으로 만들어질 수 있는지는 승인된 관리계획서가 있는지로 결정된다.</li>
 *   <li>작업지시는 품목의 승인된 관리계획서 중에서 고른다 (기본값: defaultPlan).</li>
 *   <li>품목별로 다른 규격값은 ControlPlanItem에 있다.</li>
 *   <li>현장 출력물인 런시트는 이 문서를 공정 순서대로 펼친 뷰다 (RunSheetResponse).</li>
 * </ul>
 * 한 행이 한 리비전이고, 문서번호(code) + revision으로 식별한다.
 * 규격만 바뀌어도, 참조하는 라우팅 리비전이 바뀌어도 리비전이 올라간다.
 */
@Entity
@Table(uniqueConstraints = @UniqueConstraint(columnNames = {"code", "revision"}))
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ControlPlan extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** 문서번호 (예: CP-FG-DM100) */
    @Column(nullable = false, length = 40)
    private String code;

    @Column(nullable = false)
    private int revision;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "item_id")
    private Item item;

    /** 특정 라우팅 리비전을 가리킨다 */
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "routing_id")
    private Routing routing;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private RevisionStatus status = RevisionStatus.DRAFT;

    /** 작업지시에서 따로 고르지 않으면 쓰는 관리계획서. 품목당 하나 */
    @Column(name = "is_default", nullable = false)
    private boolean defaultPlan;

    /** 개정 사유 (예: "체결 토크 규격 상향 - 고객 요청") */
    @Column(length = 500)
    private String changeReason;

    private LocalDate effectiveFrom;

    @Column(length = 50)
    private String approvedBy;

    private LocalDateTime approvedAt;

    @OneToMany(mappedBy = "controlPlan", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<ControlPlanItem> items = new ArrayList<>();

    public ControlPlan(String code, int revision, Item item, Routing routing, boolean defaultPlan, String changeReason) {
        this.code = code;
        this.revision = revision;
        this.item = item;
        this.routing = routing;
        this.defaultPlan = defaultPlan;
        this.changeReason = changeReason;
    }

    /**
     * 규격 행을 추가한다. DRAFT 상태에서만 가능하다.
     * 행이 가리키는 공정은 이 관리계획서가 참조하는 라우팅의 공정이어야 하고, 같은 공정·측정 항목은 한 번만 담을 수 있다.
     * 측정 항목이 그 공정의 것인지, 규격이 빠진 항목이 없는지는 작성 중에는 느슨하게 두고 {@link #approve}에서 한 번에 검증한다.
     */
    public ControlPlanItem addItem(ControlPlanItem item) {
        if (status != RevisionStatus.DRAFT) {
            throw new IllegalStateException("DRAFT 상태의 관리계획서만 변경 가능합니다.");
        }
        RoutingOperation step = item.getRoutingOperation();
        if (step == null) {
            throw new IllegalArgumentException("공정이 지정되지 않은 규격 행입니다.");
        }
        if (!isStepOfOurRouting(step)) {
            throw new IllegalArgumentException("이 관리계획서의 라우팅에 속하지 않는 공정입니다: " + step.getSeq());
        }
        String key = itemKey(item);
        if (items.stream().anyMatch(existing -> itemKey(existing).equals(key))) {
            throw new IllegalArgumentException("같은 공정·측정 항목의 규격 행이 이미 있습니다: " + key);
        }

        item.assignTo(this);
        items.add(item);
        return item;
    }

    /**
     * 관리계획서 리비전을 승인한다.
     * <ul>
     *   <li>DRAFT만 승인할 수 있다</li>
     *   <li>참조하는 라우팅이 APPROVED여야 한다 — 확정되지 않은 공정 흐름에 규격을 붙여 효력을 줄 수는 없다</li>
     *   <li>규격 행의 측정 항목은 그 공정(공정 마스터)에 정의된 것이어야 한다</li>
     *   <li>라우팅의 모든 공정의 모든 측정 항목에 규격 행이 있어야 한다 — 빠지면 현장에서 판정할 수 없다</li>
     *   <li>계량형(VARIABLE) 항목은 상한/하한 중 하나 이상이 있어야 한다 — 없으면 {@link ControlPlanItem#judge} 가 무조건 OK가 된다</li>
     * </ul>
     * 같은 code의 기존 APPROVED 리비전을 OBSOLETE로 바꾸는 일과 품목당 기본 관리계획서가 하나인지 확인하는 일은
     * 다른 행을 조회해야 하므로 서비스가 맡는다.
     */
    public void approve(String approver, LocalDate effectiveFrom) {
        if (approver == null || approver.isBlank()) {
            throw new IllegalArgumentException("승인자 정보가 없습니다.");
        }
        if (effectiveFrom == null) {
            throw new IllegalArgumentException("유효 시작일이 없습니다.");
        }
        if (status != RevisionStatus.DRAFT) {
            throw new IllegalStateException("DRAFT만 승인 가능합니다.");
        }
        if (routing.getStatus() != RevisionStatus.APPROVED) {
            throw new IllegalStateException(
                    "승인된 라우팅을 참조해야 합니다: " + routing.getCode() + " rev." + routing.getRevision());
        }

        verifyItemsBelongToTheirOperation();
        verifyEveryCharacteristicHasItem();
        verifyVariableItemsHaveLimit();

        status = RevisionStatus.APPROVED;
        approvedBy = approver;
        approvedAt = LocalDateTime.now();
        this.effectiveFrom = effectiveFrom;
    }

    /** 규격 행이 가리키는 측정 항목이 그 공정의 항목인지 확인한다. (예: 나사 체결 공정에 EOL의 소음 항목) */
    private void verifyItemsBelongToTheirOperation() {
        for (ControlPlanItem item : items) {
            String operationOfStep = item.getRoutingOperation().getOperation().getCode();
            String operationOfCharacteristic = item.getCharacteristic().getOperation().getCode();
            if (!operationOfStep.equals(operationOfCharacteristic)) {
                throw new IllegalStateException("이 공정의 측정 항목이 아닙니다: "
                        + item.getRoutingOperation().getSeq() + "공정(" + operationOfStep + ") - "
                        + item.getCharacteristic().getName() + "(" + operationOfCharacteristic + ")");
            }
        }
    }

    /** 라우팅의 공정을 돌면서, 각 공정의 측정 항목마다 규격 행이 있는지 확인한다. */
    private void verifyEveryCharacteristicHasItem() {
        Set<String> covered = items.stream().map(ControlPlan::itemKey).collect(Collectors.toSet());

        for (RoutingOperation step : routing.getOperations()) {
            for (OperationCharacteristic characteristic : step.getOperation().getCharacteristics()) {
                if (!covered.contains(key(step, characteristic))) {
                    throw new IllegalStateException("규격이 정해지지 않은 측정 항목이 있습니다: "
                            + step.getSeq() + "공정 - " + characteristic.getName());
                }
            }
        }
    }

    private void verifyVariableItemsHaveLimit() {
        for (ControlPlanItem item : items) {
            boolean variable = item.getCharacteristic().getType() == CharacteristicType.VARIABLE;
            if (variable && item.getLsl() == null && item.getUsl() == null) {
                throw new IllegalStateException(
                        "계량형 항목은 상한과 하한 중 하나는 있어야 합니다: " + item.getCharacteristic().getName());
            }
        }
    }

    private boolean isStepOfOurRouting(RoutingOperation step) {
        Routing stepRouting = step.getRouting();
        return stepRouting != null
                && stepRouting.getCode().equals(routing.getCode())
                && stepRouting.getRevision() == routing.getRevision();
    }

    /**
     * 규격 행을 "어느 공정의 어느 측정 항목인지"로 식별하는 키.
     * id는 저장 전에 null이고 엔티티에 equals가 없으므로, 업무 키(공정 순서 + 공정 코드 + 항목 순서)로 비교한다.
     */
    private static String itemKey(ControlPlanItem item) {
        return key(item.getRoutingOperation(), item.getCharacteristic());
    }

    private static String key(RoutingOperation step, OperationCharacteristic characteristic) {
        return step.getSeq() + "@" + characteristic.getOperation().getCode() + "#" + characteristic.getSeq();
    }

}
