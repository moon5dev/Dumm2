package dev.moon5.dumm2.cell;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/cells/{cellId}")
@RequiredArgsConstructor
class CellProcessController {
    private final CellProcessService service;

    @GetMapping
    CellProcessService.Detail detail(@PathVariable String cellId) {
        return service.detail(cellId);
    }

    @GetMapping("/history")
    List<CellProcessService.Completion> history(@PathVariable String cellId) {
        return service.history(cellId);
    }

    record PackagingRequest(@NotBlank @Size(max = 60) String pouchFilmLot) {}

    @PutMapping("/packaging")
    CellProcessService.Detail recordPackaging(
            @PathVariable String cellId, @Valid @RequestBody PackagingRequest request) {
        return service.recordPackaging(cellId, request.pouchFilmLot().strip());
    }

    record SealingRequest(@NotBlank @Size(max = 60) String electrolyteLot) {}

    @PutMapping("/sealing")
    CellProcessService.Detail recordSealing(@PathVariable String cellId, @Valid @RequestBody SealingRequest request) {
        return service.recordSealing(cellId, request.electrolyteLot().strip());
    }
}
