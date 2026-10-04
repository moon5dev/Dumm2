package dev.moon5.minimes.controlplan.api;

import dev.moon5.minimes.controlplan.domain.ControlPlan;
import dev.moon5.minimes.controlplan.domain.ControlPlanItem;
import dev.moon5.minimes.routing.domain.RoutingOperation;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * 런시트 = 현장 출력용 뷰. 관리계획서를 라우팅 공정 순서대로 펼쳐,
 * 공정마다 작업장·표준시간·지침과 관리포인트를 함께 보여준다.
 */
public record RunSheetResponse(
        Long controlPlanId,
        String controlPlanCode,
        int revision,
        String status,
        String itemCode,
        String itemName,
        String routingCode,
        String routingName,
        int routingRevision,
        String changeReason,
        LocalDate effectiveFrom,
        List<OperationLine> operations
) {

    public static RunSheetResponse from(ControlPlan plan) {
        Map<Long, List<ControlPlanItem>> itemsByOperation = plan.getItems().stream()
                .collect(Collectors.groupingBy(item -> item.getRoutingOperation().getId()));

        return new RunSheetResponse(
                plan.getId(),
                plan.getCode(),
                plan.getRevision(),
                plan.getStatus().name(),
                plan.getItem().getCode(),
                plan.getItem().getName(),
                plan.getRouting().getCode(),
                plan.getRouting().getName(),
                plan.getRouting().getRevision(),
                plan.getChangeReason(),
                plan.getEffectiveFrom(),
                plan.getRouting().getOperations().stream()
                        .map(op -> OperationLine.from(op, itemsByOperation.getOrDefault(op.getId(), List.of())))
                        .toList()
        );
    }

    public record OperationLine(
            int seq,
            String operationCode,
            String name,
            String workCenterCode,
            Integer standardTimeSec,
            String instruction,
            List<ControlPointLine> controlPoints
    ) {
        static OperationLine from(RoutingOperation op, List<ControlPlanItem> items) {
            return new OperationLine(
                    op.getSeq(),
                    op.getOperation().getCode(),
                    op.getOperation().getName(),
                    op.getWorkCenter().getCode(),
                    op.getStandardTimeSec(),
                    op.getInstruction(),
                    items.stream()
                            .sorted(Comparator.comparingInt(item -> item.getCharacteristic().getSeq()))
                            .map(ControlPointLine::from)
                            .toList()
            );
        }
    }

    public record ControlPointLine(
            String characteristic,
            String type,
            String unit,
            String method,
            BigDecimal nominal,
            BigDecimal lsl,
            BigDecimal usl,
            String frequency,
            int sampleSize,
            String reactionPlan
    ) {
        static ControlPointLine from(ControlPlanItem item) {
            return new ControlPointLine(
                    item.getCharacteristic().getName(),
                    item.getCharacteristic().getType().name(),
                    item.getCharacteristic().getUnit(),
                    item.getCharacteristic().getMethod(),
                    item.getNominal(),
                    item.getLsl(),
                    item.getUsl(),
                    item.getFrequency().name(),
                    item.getSampleSize(),
                    item.getReactionPlan()
            );
        }
    }

}
