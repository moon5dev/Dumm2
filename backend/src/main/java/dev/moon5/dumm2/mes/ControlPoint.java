package dev.moon5.dumm2.mes;

import java.math.BigDecimal;

import jakarta.persistence.*;

@Entity
class ControlPoint {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    ControlPlan plan;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    RoutingStep step;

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

    ControlPoint(ControlPlan plan, RoutingStep step, String name,
                 BigDecimal lowerLimit, BigDecimal upperLimit, String unit, String method) {
        if (lowerLimit.compareTo(upperLimit) > 0) {
            throw new IllegalArgumentException("규격 하한은 상한 이하여야 합니다.");
        }
        this.plan = plan;
        this.step = step;
        this.name = name;
        this.lowerLimit = lowerLimit;
        this.upperLimit = upperLimit;
        this.unit = unit;
        this.method = method;
    }
}
