package dev.moon5.dumm2.mes;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(uniqueConstraints = @UniqueConstraint(columnNames = {"item_code", "revision"}))
class ControlPlan {
    enum Status {
        DRAFT,
        APPROVED
    }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    Long id;

    @Column(name = "item_code", nullable = false)
    String itemCode;

    @Column(nullable = false)
    String itemName;

    int revision;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    Routing routing;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    Status status = Status.DRAFT;

    @OneToMany(mappedBy = "plan", cascade = CascadeType.ALL)
    @OrderBy("id")
    List<ControlPoint> points = new ArrayList<>();

    protected ControlPlan() {}

    ControlPlan(String itemCode, String itemName, int revision, Routing routing) {
        this.itemCode = itemCode;
        this.itemName = itemName;
        this.revision = revision;
        this.routing = routing;
    }

    void addPoint(
            RoutingStep step,
            ControlPoint.Characteristic characteristic,
            String name,
            BigDecimal lower,
            BigDecimal upper,
            String unit,
            String method) {
        if (status != Status.DRAFT) {
            throw new IllegalStateException("초안에만 관리 항목을 추가할 수 있습니다.");
        }
        if (!routing.getSteps().contains(step)) {
            throw new IllegalArgumentException("관리 항목의 공정은 계획의 라우팅에 속해야 합니다.");
        }
        if (points.stream().anyMatch(point -> point.step == step && point.characteristic == characteristic)) {
            throw new IllegalArgumentException("같은 공정에 같은 특성의 관리 항목이 이미 있습니다.");
        }
        points.add(new ControlPoint(this, step, characteristic, name, lower, upper, unit, method));
    }

    List<ControlPoint> pointsOf(ControlPoint.Characteristic characteristic) {
        return points.stream()
                .filter(point -> point.characteristic == characteristic)
                .toList();
    }

    void approve() {
        if (status != Status.DRAFT || points.isEmpty()) {
            throw new IllegalStateException("관리 항목을 등록한 초안만 승인할 수 있습니다.");
        }
        status = Status.APPROVED;
    }
}
