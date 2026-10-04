package dev.moon5.minimes.operation.domain;

import dev.moon5.minimes.common.BaseEntity;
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
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * 공정의 측정 항목 정의. "무엇을, 어떤 단위로, 어떻게 재나"까지만 담고 규격값은 없다.
 * 규격값(LSL/USL)은 품목마다 다르므로 관리계획서 행(ControlPlanItem)이 가진다.
 */
@Entity
@Table(uniqueConstraints = @UniqueConstraint(columnNames = {"operation_id", "seq"}))
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class OperationCharacteristic extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "operation_id")
    private Operation operation;

    @Column(nullable = false)
    private int seq;

    @Column(nullable = false, length = 100)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private CharacteristicType type;

    @Column(length = 20)
    private String unit;

    /** 측정 방법/측정기 (예: "체결기 토크 센서") */
    @Column(length = 200)
    private String method;

    OperationCharacteristic(Operation operation, int seq, String name, CharacteristicType type,
                            String unit, String method) {
        this.operation = operation;
        this.seq = seq;
        this.name = name;
        this.type = type;
        this.unit = unit;
        this.method = method;
    }

}
