package dev.moon5.dumm2.tray;

import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/trays/{trayCode}/aging")
@RequiredArgsConstructor
class TrayAgingController {
    private final TrayAgingService service;

    @GetMapping
    TrayAgingService.Progress current(@PathVariable String trayCode) {
        return service.current(trayCode);
    }

    @PutMapping("/start")
    TrayAgingService.Progress start(@PathVariable String trayCode) {
        return service.start(trayCode);
    }

    @PutMapping("/complete")
    TrayAgingService.Progress complete(@PathVariable String trayCode) {
        return service.complete(trayCode);
    }
}
