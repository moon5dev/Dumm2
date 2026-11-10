package dev.moon5.dumm2.mes;

import java.util.ArrayList;
import java.util.List;

import jakarta.persistence.*;

@Entity
@Table(uniqueConstraints = @UniqueConstraint(columnNames = {"code", "revision"}))
class Routing {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    Long id;

    @Column(nullable = false)
    String code;

    int revision;

    @OneToMany(mappedBy = "routing", cascade = CascadeType.ALL)
    @OrderBy("number")
    List<RoutingStep> steps = new ArrayList<>();

    protected Routing() {}

    Routing(String code, int revision) {
        this.code = code;
        this.revision = revision;
    }

    RoutingStep addStep(int number, String name, String workCenter) {
        var step = new RoutingStep(this, number, name, workCenter);
        steps.add(step);
        return step;
    }

    public String getCode() {
        return code;
    }

    public int getRevision() {
        return revision;
    }

    public List<RoutingStep> getSteps() {
        return steps;
    }
}
