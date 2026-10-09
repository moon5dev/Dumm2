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

    /**
     * 공정을 추가한다. DRAFT 상태에서만 가능하다.
     * 승인된 리비전을 고치면 그 라우팅으로 이미 생산한 기록의 근거가 흔들리므로, 변경은 새 리비전으로만 한다.
     * seq는 사용자가 10, 20, 30처럼 간격을 두고 직접 부여하며, 라우팅 안에서 중복될 수 없다.
     * workCenter가 null이면 공정 마스터의 기본 작업장을 쓴다.
     */
    public RoutingOperation addOperation(int seq, Operation operation, WorkCenter workCenter,
                                         Integer standardTimeSec, String instruction) {
        if (status != RevisionStatus.DRAFT) {
            throw new IllegalStateException("DRAFT 상태의 라우팅만 변경 가능합니다.");
        }
        boolean duplicatedSeq = operations.stream().anyMatch(op -> op.getSeq() == seq);
        if (duplicatedSeq) {
            throw new IllegalArgumentException("공정 순서가 중복됩니다: " + seq);
        }

        WorkCenter resolved = workCenter != null ? workCenter : operation.getDefaultWorkCenter();
        RoutingOperation routingOperation =
                new RoutingOperation(this, seq, operation, resolved, standardTimeSec, instruction);
        operations.add(routingOperation);
        return routingOperation;
    }

    /**
     * 라우팅 리비전을 승인한다.
     * <ul>
     *   <li>DRAFT만 승인할 수 있다</li>
     *   <li>공정이 하나 이상 있어야 한다</li>
     * </ul>
     * 같은 code의 기존 APPROVED 리비전을 OBSOLETE로 바꾸는 일은 다른 행을 조회해야 하므로 서비스가 맡는다.
     */
    public void approve(String approver) {
        if (approver == null || approver.isBlank()) {
            throw new IllegalArgumentException("승인자 정보가 없습니다.");
        }
        if (status != RevisionStatus.DRAFT) {
            throw new IllegalStateException("DRAFT만 승인 가능합니다.");
        }
        if (operations.isEmpty()) {
            throw new IllegalStateException("공정은 1개 이상이어야 합니다.");
        }

        status = RevisionStatus.APPROVED;
        approvedBy = approver;
        approvedAt = LocalDateTime.now();
    }

}
