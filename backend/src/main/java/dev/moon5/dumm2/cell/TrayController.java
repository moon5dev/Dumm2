package dev.moon5.dumm2.cell;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/trays/{trayCode}")
@RequiredArgsConstructor
class TrayController {
    private final CellProcessService service;

    @GetMapping
    List<TraySlotResponse> slots(@PathVariable String trayCode) {
        return service.traySlots(trayCode);
    }

    record LoadRequest(@NotBlank String cellId) {}

    @PutMapping("/slots/{slotNo}")
    TraySlotResponse load(
            @PathVariable String trayCode,
            @PathVariable @Min(1) @Max(24) int slotNo,
            @Valid @RequestBody LoadRequest request) {
        return service.loadIntoTray(request.cellId(), trayCode, slotNo);
    }
}
