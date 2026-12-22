package dev.moon5.dumm2.grading;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/cells/{cellId}/grading")
@RequiredArgsConstructor
class CellGradingController {
    private final CellGradingService service;

    /** 처음 판정이면 201, 같은 측정값을 다시 보낸 것이면 200으로 처음 판정을 돌려준다. */
    @PutMapping
    ResponseEntity<CellGradingResponse> grade(
            @PathVariable String cellId, @Valid @RequestBody Measurement measurement) {
        var result = service.grade(cellId, measurement);
        var status = result.created() ? HttpStatus.CREATED : HttpStatus.OK;
        return ResponseEntity.status(status).body(result.grading());
    }

    @GetMapping
    CellGradingResponse find(@PathVariable String cellId) {
        return service.find(cellId);
    }
}
