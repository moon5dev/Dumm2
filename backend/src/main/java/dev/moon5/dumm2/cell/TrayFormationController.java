package dev.moon5.dumm2.cell;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

@RestController
@RequiredArgsConstructor
class TrayFormationController {
    private final TrayFormationService service;

    record TrackInRequest(
            @NotBlank @Size(max = 20) String machineCode,

            @NotNull @Min(1) @Max(FormationMachine.POSITIONS)
            Integer positionNo) {}

    @GetMapping("/api/trays/{trayCode}/formation")
    TrayFormationService.Progress current(@PathVariable String trayCode) {
        return service.current(trayCode);
    }

    @PutMapping("/api/trays/{trayCode}/formation/track-in")
    TrayFormationService.Progress trackIn(@PathVariable String trayCode, @Valid @RequestBody TrackInRequest request) {
        return service.trackIn(trayCode, request.machineCode(), request.positionNo());
    }

    @PutMapping("/api/trays/{trayCode}/formation/track-out")
    TrayFormationService.Progress trackOut(@PathVariable String trayCode) {
        return service.trackOut(trayCode);
    }

    @GetMapping("/api/formation-machines")
    List<TrayFormationService.Machine> machines() {
        return service.machines();
    }
}
