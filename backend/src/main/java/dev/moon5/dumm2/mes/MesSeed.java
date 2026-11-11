package dev.moon5.dumm2.mes;

import java.math.BigDecimal;
import java.util.List;

import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import static dev.moon5.dumm2.mes.ControlPoint.Characteristic.SPEED;
import static dev.moon5.dumm2.mes.ControlPoint.Characteristic.TORQUE;

@Component
class MesSeed implements CommandLineRunner {
    private final RoutingRepository routings;
    private final ControlPlanRepository plans;

    MesSeed(RoutingRepository routings, ControlPlanRepository plans) {
        this.routings = routings;
        this.plans = plans;
    }

    @Override
    @Transactional
    public void run(String... args) {
        if (plans.count() != 0) {
            return;
        }
        var routing = new Routing("RT-FAN", 1);
        routing.addStep(10, "코일 권선", "WC-WIND");
        routing.addStep(20, "샤프트 압입", "WC-PRESS");
        var assembly = routing.addStep(30, "PCB 체결", "WC-ASM");
        var inspection = routing.addStep(40, "완성품 검사", "WC-EOL");
        routing.addStep(50, "라벨 부착 및 포장", "WC-PACK");
        routings.save(routing);

        var standard = new ControlPlan("DM-100", "표준형 팬 모터", 1, routing);
        standard.addPoint(assembly, TORQUE, "체결 토크", new BigDecimal("0.30"), new BigDecimal("0.45"), "N·m", "토크 렌치");
        standard.addPoint(inspection, SPEED, "회전수", new BigDecimal("2600"), new BigDecimal("3000"), "rpm", "EOL 검사기");
        standard.approve();

        var highFlow = new ControlPlan("DM-200", "고풍량 팬 모터", 1, routing);
        highFlow.addPoint(assembly, TORQUE, "체결 토크", new BigDecimal("0.40"), new BigDecimal("0.55"), "N·m", "토크 렌치");
        highFlow.addPoint(inspection, SPEED, "회전수", new BigDecimal("3200"), new BigDecimal("3600"), "rpm", "EOL 검사기");
        highFlow.approve();

        var draft = new ControlPlan("DM-100", "표준형 팬 모터", 2, routing);
        draft.addPoint(assembly, TORQUE, "체결 토크", new BigDecimal("0.35"), new BigDecimal("0.45"), "N·m", "토크 렌치");
        plans.saveAll(List.of(standard, highFlow, draft));
    }
}
