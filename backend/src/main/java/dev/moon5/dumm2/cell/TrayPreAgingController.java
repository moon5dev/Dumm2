package dev.moon5.dumm2.cell;

import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/trays/{trayCode}/pre-aging")
@RequiredArgsConstructor
class TrayPreAgingController {
    private final TrayPreAgingService service;

    @GetMapping
    TrayPreAgingService.Progress current(@PathVariable String trayCode) {
        return service.current(trayCode);
    }

    @PutMapping("/start")
    TrayPreAgingService.Progress start(@PathVariable String trayCode) {
        return service.start(trayCode);
    }

    @PutMapping("/complete")
    TrayPreAgingService.Progress complete(@PathVariable String trayCode) {
        return service.complete(trayCode);
    }
}
