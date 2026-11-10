package dev.moon5.dumm2.mes;

import jakarta.persistence.*;

@Entity
@Table(uniqueConstraints = @UniqueConstraint(columnNames = {"routing_id", "step_no"}))
class RoutingStep {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "routing_id", nullable = false)
    Routing routing;

    @Column(name = "step_no", nullable = false)
    int number;

    @Column(nullable = false)
    String name;

    @Column(nullable = false)
    String workCenter;

    protected RoutingStep() {}

    RoutingStep(Routing routing, int number, String name, String workCenter) {
        this.routing = routing;
        this.number = number;
        this.name = name;
        this.workCenter = workCenter;
    }

    public Long getId() {
        return id;
    }

    public int getNumber() {
        return number;
    }

    public String getName() {
        return name;
    }

    public String getWorkCenter() {
        return workCenter;
    }
}
