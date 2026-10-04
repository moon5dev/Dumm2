package dev.moon5.minimes.controlplan.domain;

import dev.moon5.minimes.common.BaseEntity;
import dev.moon5.minimes.common.RevisionStatus;
import dev.moon5.minimes.masterdata.domain.Item;
import dev.moon5.minimes.routing.domain.Routing;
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

    public ControlPlanItem addItem(ControlPlanItem item) {
        // TODO(학습): 이 관리계획서의 라우팅에 속하지 않는 공정의 항목이 들어오면? 같은 공정·측정 항목이 두 번 들어오면?
        item.assignTo(this);
        items.add(item);
        return item;
    }

    /**
     * TODO(학습): 승인 규칙. ControlPlanTest의 @Disabled 테스트가 기대 동작이다.
     * <ul>
     *   <li>DRAFT만 승인할 수 있다</li>
     *   <li>참조하는 라우팅이 APPROVED여야 한다</li>
     *   <li>라우팅의 모든 공정의 모든 측정 항목에 규격 행이 있어야 한다</li>
     *   <li>규격 행의 측정 항목은 그 공정(공정 마스터)에 정의된 것이어야 한다</li>
     *   <li>계량형(VARIABLE) 항목은 상한/하한 중 하나 이상이 있어야 한다</li>
     *   <li>같은 code의 기존 APPROVED 리비전, 품목당 기본 관리계획서 하나 → 엔티티 밖(서비스)에서 처리할 일인지도 고민거리</li>
     * </ul>
     */
    public void approve(String approver, LocalDate effectiveFrom) {
        throw new UnsupportedOperationException("TODO: 관리계획서 승인 규칙 구현");
    }

}
