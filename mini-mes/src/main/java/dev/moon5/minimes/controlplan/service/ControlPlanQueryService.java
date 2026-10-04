package dev.moon5.minimes.controlplan.service;

import dev.moon5.minimes.controlplan.api.ControlPlanSummaryResponse;
import dev.moon5.minimes.controlplan.api.RunSheetResponse;
import dev.moon5.minimes.controlplan.repository.ControlPlanRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.NoSuchElementException;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ControlPlanQueryService {

    private final ControlPlanRepository controlPlanRepository;

    public List<ControlPlanSummaryResponse> findByItem(String itemCode) {
        return controlPlanRepository.findByItemCodeOrderByCodeAscRevisionDesc(itemCode).stream()
                .map(ControlPlanSummaryResponse::from)
                .toList();
    }

    public RunSheetResponse getRunSheet(Long controlPlanId) {
        return controlPlanRepository.findById(controlPlanId)
                .map(RunSheetResponse::from)
                .orElseThrow(() -> new NoSuchElementException("ControlPlan not found: " + controlPlanId));
    }

}
