package dev.moon5.dumm2.cell;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/stackers")
@RequiredArgsConstructor
class StackerController {
    private final CellAssemblyService service;

    record MountRequest(
            @NotNull Stacker.Slot slot,
            @NotBlank @Size(max = 60) String lot,
            @NotNull @PositiveOrZero Long revision) {}

    record Materials(String code, long revision, String cathodeLot, String anodeLot, String separatorLot) {
        static Materials from(Stacker stacker) {
            return new Materials(
                    stacker.getCode(),
                    stacker.getRevision(),
                    stacker.getCathodeLot(),
                    stacker.getAnodeLot(),
                    stacker.getSeparatorLot());
        }
    }

    @GetMapping
    List<Materials> list() {
        return service.listStackers().stream().map(Materials::from).toList();
    }

    @GetMapping("/{code}")
    Materials current(@PathVariable String code) {
        return Materials.from(service.currentStacker(code));
    }

    @PutMapping("/{code}/materials")
    Materials mount(@PathVariable String code, @Valid @RequestBody MountRequest request) {
        return Materials.from(service.mount(code, request.slot(), request.lot().strip(), request.revision()));
    }
}
