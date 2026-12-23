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
    private final StackerService service;

    record MountRequest(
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

    // 자원은 적층기의 자재 칸 하나다. 그 칸의 LOT를 통째로 바꾸므로 PUT이고, 같은 요청을 다시 보내도 결과가 같다.
    // 칸 이름이 틀리면 enum 변환이 실패해 400이 된다.
    @PutMapping("/{code}/materials/{slot}")
    Materials mount(
            @PathVariable String code, @PathVariable Stacker.Slot slot, @Valid @RequestBody MountRequest request) {
        return Materials.from(service.mount(code, slot, request.lot().strip(), request.revision()));
    }
}
