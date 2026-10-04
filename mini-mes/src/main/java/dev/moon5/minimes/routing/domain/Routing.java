package dev.moon5.minimes.routing.domain;

import dev.moon5.minimes.common.BaseEntity;
import dev.moon5.minimes.common.RevisionStatus;
import dev.moon5.minimes.masterdata.domain.WorkCenter;
import dev.moon5.minimes.operation.domain.Operation;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * 라우팅 = 여러 품목이 공유하는 공정 흐름 템플릿. 품목과 직접 연결되지 않는다.
 * 품목은 관리계획서(ControlPlan)를 통해 라우팅을 사용한다.
 * 한 행이 한 리비전이고, (code, revision)으로 식별한다.
 */
@Entity
@Table(uniqueConstraints = @UniqueConstraint(columnNames = {"code", "revision"}))
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Routing extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 20)
    private String code;

    @Column(nullable = false, length = 100)
    private String name;

    @Column(nullable = false)
    private int revision;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private RevisionStatus status = RevisionStatus.DRAFT;

    /** 개정 사유 */
    @Column(length = 500)
    private String changeReason;

    @Column(length = 50)
    private String approvedBy;

    private LocalDateTime approvedAt;

    @OneToMany(mappedBy = "routing", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("seq")
    private List<RoutingOperation> operations = new ArrayList<>();

    public Routing(String code, String name, int revision, String changeReason) {
        this.code = code;
        this.name = name;
        this.revision = revision;
        this.changeReason = changeReason;
    }

    /** workCenter가 null이면 공정 마스터의 기본 작업장을 쓴다. */
    public RoutingOperation addOperation(int seq, Operation operation, WorkCenter workCenter,
                                         Integer standardTimeSec, String instruction) {
        // TODO(학습): APPROVED/OBSOLETE 상태에서 공정을 추가하면 어떻게 돼야 할까? 같은 seq가 이미 있으면?
        WorkCenter resolved = workCenter != null ? workCenter : operation.getDefaultWorkCenter();
        RoutingOperation routingOperation =
                new RoutingOperation(this, seq, operation, resolved, standardTimeSec, instruction);
        operations.add(routingOperation);
        return routingOperation;
    }

    /**
     * TODO(학습): 승인 규칙. RoutingTest의 @Disabled 테스트가 기대 동작이다.
     * <ul>
     *   <li>DRAFT만 승인할 수 있다</li>
     *   <li>공정이 하나 이상 있어야 한다</li>
     * </ul>
     */
    public void approve(String approver) {
        throw new UnsupportedOperationException("TODO: 라우팅 승인 규칙 구현");
    }

}
