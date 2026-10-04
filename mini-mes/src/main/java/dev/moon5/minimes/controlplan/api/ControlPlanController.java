package dev.moon5.minimes.controlplan.api;

import dev.moon5.minimes.controlplan.service.ControlPlanQueryService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class ControlPlanController {

    private final ControlPlanQueryService controlPlanQueryService;

    @GetMapping("/items/{itemCode}/control-plans")
    public List<ControlPlanSummaryResponse> controlPlansOfItem(@PathVariable String itemCode) {
        return controlPlanQueryService.findByItem(itemCode);
    }

    @GetMapping("/control-plans/{controlPlanId}/run-sheet")
    public RunSheetResponse runSheet(@PathVariable Long controlPlanId) {
        return controlPlanQueryService.getRunSheet(controlPlanId);
    }

}
