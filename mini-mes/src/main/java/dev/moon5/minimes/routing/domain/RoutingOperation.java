package dev.moon5.minimes.routing.domain;

import dev.moon5.minimes.common.BaseEntity;
import dev.moon5.minimes.masterdata.domain.WorkCenter;
import dev.moon5.minimes.operation.domain.Operation;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * 라우팅과 공정 마스터의 정션. "이 라우팅 안에서의 이 공정"에만 해당하는 값을 가진다.
 * seq는 관례대로 10, 20, 30... (사이에 끼워넣을 여유)
 */
@Entity
@Table(uniqueConstraints = @UniqueConstraint(columnNames = {"routing_id", "seq"}))
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class RoutingOperation extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "routing_id")
    private Routing routing;

    @Column(nullable = false)
    private int seq;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "operation_id")
    private Operation operation;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "work_center_id")
    private WorkCenter workCenter;

    /** 표준 작업시간(초/EA) */
    private Integer standardTimeSec;

    /** 이 흐름에서의 작업 지침 (런시트에 그대로 출력) */
    @Column(length = 2000)
    private String instruction;

    RoutingOperation(Routing routing, int seq, Operation operation, WorkCenter workCenter,
                     Integer standardTimeSec, String instruction) {
        this.routing = routing;
        this.seq = seq;
        this.operation = operation;
        this.workCenter = workCenter;
        this.standardTimeSec = standardTimeSec;
        this.instruction = instruction;
    }

}
