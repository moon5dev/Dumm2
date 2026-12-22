package dev.moon5.dumm2.tray;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

@RestController
@RequiredArgsConstructor
class TrayController {
    private final TrayLoadingService service;

    @GetMapping("/api/trays/{trayCode}")
    List<TraySlotResponse> slots(@PathVariable String trayCode) {
        return service.traySlots(trayCode);
    }

    record LoadRequest(@NotBlank String cellId) {}

    @PutMapping("/api/trays/{trayCode}/slots/{slotNo}")
    TraySlotResponse load(
            @PathVariable String trayCode,
            @PathVariable @Min(1) @Max(24) int slotNo,
            @Valid @RequestBody LoadRequest request) {
        return service.loadIntoTray(request.cellId(), trayCode, slotNo);
    }

    /** 셀이 지금 담긴 칸. 셀 패키지는 트레이를 모르므로 셀 위치는 트레이 쪽에서 답한다. */
    @GetMapping("/api/cells/{cellId}/tray-slot")
    TraySlotResponse slotOf(@PathVariable String cellId) {
        return service.slotOf(cellId);
    }
}
