package dev.moon5.minimes.controlplan.domain;

import dev.moon5.minimes.common.BaseEntity;
import dev.moon5.minimes.operation.domain.CharacteristicType;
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
     * 측정값을 이 품목의 규격과 비교해 판정한다.
     * <ul>
     *   <li>경계값(상·하한과 같은 값)은 OK</li>
     *   <li>편측 규격(예: 소음 45dB 이하)은 있는 쪽만 검사한다</li>
     *   <li>계수형(ATTRIBUTE) 항목은 숫자로 판정하지 않으므로 호출 자체가 잘못이다</li>
     * </ul>
     * 상·하한이 모두 없으면 벗어날 기준이 없어 OK가 된다.
     * 계량형에 규격이 없는 행은 {@link ControlPlan#approve} 에서 걸러진다.
     */
    public Judgment judge(BigDecimal measured) {
        if (characteristic.getType() == CharacteristicType.ATTRIBUTE) throw new IllegalStateException("계수형은 별도로 측정하지 않습니다.");
        if (measured == null) throw new IllegalArgumentException("측정값이 없습니다.");

        boolean belowLsl = lsl != null && measured.compareTo(lsl) < 0;
        boolean aboveUsl = usl != null && measured.compareTo(usl) > 0;

        return (belowLsl || aboveUsl) ? Judgment.NG : Judgment.OK;
    }

}
