package dev.moon5.dumm2.mes;

import java.math.BigDecimal;
import java.util.List;
import java.util.stream.Collectors;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
@Transactional(readOnly = true)
class MesService {
    record Plan(
            long id,
            String itemCode,
            String itemName,
            int revision,
            ControlPlan.Status status,
            String routingCode,
            int routingRevision) {}

    record Point(
            ControlPoint.Characteristic characteristic,
            String name,
            BigDecimal lower,
            BigDecimal upper,
            String unit,
            String method) {}

    record Step(int number, String name, String workCenter, List<Point> points) {}

    record RunSheet(Plan plan, List<Step> steps) {}

    private final ControlPlanRepository plans;

    MesService(ControlPlanRepository plans) {
        this.plans = plans;
    }

    List<Plan> plans() {
        return plans.findPlans().stream().map(this::summary).toList();
    }

    RunSheet runSheet(long id) {
        ControlPlan plan =
                plans.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "관리계획서가 없습니다."));
        if (plan.status != ControlPlan.Status.APPROVED) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "승인된 계획에서만 런시트를 만들 수 있습니다.");
        }
        // Routing supplies the step order. The plan supplies the item-specific limits.
        var byStep = plan.points.stream().collect(Collectors.groupingBy(point -> point.step.getId()));
        var steps = plan.routing.getSteps().stream()
                .map(step -> new Step(
                        step.getNumber(),
                        step.getName(),
                        step.getWorkCenter(),
                        byStep.getOrDefault(step.getId(), List.of()).stream()
                                .map(this::point)
                                .toList()))
                .toList();
        return new RunSheet(summary(plan), steps);
    }

    private Plan summary(ControlPlan plan) {
        return new Plan(
                plan.id,
                plan.itemCode,
                plan.itemName,
                plan.revision,
                plan.status,
                plan.routing.getCode(),
                plan.routing.getRevision());
    }

    private Point point(ControlPoint point) {
        return new Point(
                point.characteristic, point.name, point.lowerLimit, point.upperLimit, point.unit, point.method);
    }
}
