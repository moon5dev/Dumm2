package dev.moon5.dumm2.cell;

import jakarta.validation.Valid;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/cells")
@RequiredArgsConstructor
class CellController {
    private final CellAssemblyService service;

    @PostMapping
    ResponseEntity<CellResponse> assemble(@Valid @RequestBody AssembleCellRequest request) {
        var result = service.assemble(request);
        return ResponseEntity.status(result.created() ? HttpStatus.CREATED : HttpStatus.OK)
                .body(result.cell());
    }

    @GetMapping
    List<CellResponse> list(@RequestParam String orderNo) {
        return service.list(orderNo);
    }
}
