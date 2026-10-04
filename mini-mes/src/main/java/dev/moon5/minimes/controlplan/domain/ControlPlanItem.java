package dev.moon5.minimes.controlplan.domain;

import dev.moon5.minimes.common.BaseEntity;
import dev.moon5.minimes.operation.domain.OperationCharacteristic;
import dev.moon5.minimes.routing.domain.RoutingOperation;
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
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

/**
 * 관리계획서의 한 행 = 관리포인트.
 * "어느 공정에서(routingOperation) / 무엇을(characteristic) / 어떤 규격으로 / 얼마나 자주 / 이탈하면 어떻게"
 */
@Entity
@Table(uniqueConstraints = @UniqueConstraint(
        columnNames = {"control_plan_id", "routing_operation_id", "characteristic_id"}))
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ControlPlanItem extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "control_plan_id")
    private ControlPlan controlPlan;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "routing_operation_id")
    private RoutingOperation routingOperation;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "characteristic_id")
    private OperationCharacteristic characteristic;

    /** 기준값 */
    @Column(precision = 18, scale = 6)
    private BigDecimal nominal;

    /** 하한 (Lower Spec Limit). 없으면 null */
    @Column(precision = 18, scale = 6)
    private BigDecimal lsl;

    /** 상한 (Upper Spec Limit). 없으면 null */
    @Column(precision = 18, scale = 6)
    private BigDecimal usl;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private SamplingFrequency frequency;

    /** 1회 샘플 수 */
    @Column(nullable = false)
    private int sampleSize;

    /** 이탈 시 조치 (예: "라인 정지 후 품질 담당 호출") */
    @Column(length = 500)
    private String reactionPlan;

    @Builder
    private ControlPlanItem(RoutingOperation routingOperation, OperationCharacteristic characteristic,
                            BigDecimal nominal, BigDecimal lsl, BigDecimal usl,
                            SamplingFrequency frequency, int sampleSize, String reactionPlan) {
        this.routingOperation = routingOperation;
        this.characteristic = characteristic;
        this.nominal = nominal;
        this.lsl = lsl;
        this.usl = usl;
        this.frequency = frequency;
        this.sampleSize = sampleSize;
        this.reactionPlan = reactionPlan;
    }

    void assignTo(ControlPlan controlPlan) {
        this.controlPlan = controlPlan;
    }

    /**
     * TODO(학습): 측정값 판정. ControlPlanItemTest의 @Disabled 테스트가 기대 동작이다.
     * 경계값(= 상한과 같은 값)은 OK인가? 한쪽 규격만 있는 경우는? 계수형 항목에 이 메서드를 부르면?
     * 측정 항목의 유형은 characteristic.getType()에 있다.
     */
    public Judgment judge(BigDecimal measured) {
        throw new UnsupportedOperationException("TODO: 규격 판정 구현");
    }

}
