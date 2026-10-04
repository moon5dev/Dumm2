package dev.moon5.minimes.controlplan.api;

import dev.moon5.minimes.controlplan.domain.ControlPlan;

import java.time.LocalDate;

public record ControlPlanSummaryResponse(
        Long controlPlanId,
        String code,
        int revision,
        String status,
        boolean isDefault,
        String routingCode,
        int routingRevision,
        String changeReason,
        LocalDate effectiveFrom
) {

    public static ControlPlanSummaryResponse from(ControlPlan plan) {
        return new ControlPlanSummaryResponse(
                plan.getId(),
                plan.getCode(),
                plan.getRevision(),
                plan.getStatus().name(),
                plan.isDefaultPlan(),
                plan.getRouting().getCode(),
                plan.getRouting().getRevision(),
                plan.getChangeReason(),
                plan.getEffectiveFrom()
        );
    }

}
