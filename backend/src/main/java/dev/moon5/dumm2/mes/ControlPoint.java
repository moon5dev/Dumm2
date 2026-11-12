package dev.moon5.dumm2.mes;

import jakarta.persistence.*;
import java.math.BigDecimal;

@Entity
class ControlPoint {
    /** 측정 특성. 화면 이름과 달리 작업지시·설비 연동에서 기준을 찾는 키로 쓴다. */
    enum Characteristic {
        TORQUE,
        SPEED
    }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    ControlPlan plan;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    RoutingStep step;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 40)
    Characteristic characteristic;

    @Column(nullable = false)
    String name;

    @Column(name = "lower_limit", nullable = false, precision = 12, scale = 3)
    BigDecimal lowerLimit;

    @Column(name = "upper_limit", nullable = false, precision = 12, scale = 3)
    BigDecimal upperLimit;

    @Column(nullable = false)
    String unit;

    @Column(nullable = false)
    String method;

    protected ControlPoint() {}

    ControlPoint(
            ControlPlan plan,
            RoutingStep step,
            Characteristic characteristic,
            String name,
            BigDecimal lowerLimit,
            BigDecimal upperLimit,
            String unit,
            String method) {
        if (lowerLimit.compareTo(upperLimit) > 0) {
            throw new IllegalArgumentException("규격 하한은 상한 이하여야 합니다.");
        }
        this.plan = plan;
        this.step = step;
        this.characteristic = characteristic;
        this.name = name;
        this.lowerLimit = lowerLimit;
        this.upperLimit = upperLimit;
        this.unit = unit;
        this.method = method;
    }
}
