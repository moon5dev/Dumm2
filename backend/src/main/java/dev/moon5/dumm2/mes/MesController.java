package dev.moon5.dumm2.mes;

import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/mes/control-plans")
class MesController {
    private final MesService mes;

    MesController(MesService mes) {
        this.mes = mes;
    }

    @GetMapping
    List<MesService.Plan> plans() {
        return mes.plans();
    }

    @GetMapping("/{id}/run-sheet")
    MesService.RunSheet runSheet(@PathVariable long id) {
        return mes.runSheet(id);
    }
}
