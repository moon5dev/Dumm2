package dev.moon5.dumm2.grading;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/grading-rules")
@RequiredArgsConstructor
class GradingRuleController {
    private final GradingRuleService service;

    @GetMapping("/current")
    GradingRuleResponse current() {
        return GradingRuleResponse.from(service.current());
    }

    /** {@code basedOnVersion}은 등록하는 사람이 보고 고친 기준의 버전이다. */
    record RegisterRequest(
            @Positive int basedOnVersion, @NotNull @Valid Thresholds thresholds) {}

    /** 새 버전이면 201, 같은 내용을 다시 보낸 것이면 200으로 그 버전을 돌려준다. */
    @PostMapping
    ResponseEntity<GradingRuleResponse> register(@Valid @RequestBody RegisterRequest request) {
        var result = service.register(request.basedOnVersion(), request.thresholds());
        var status = result.created() ? HttpStatus.CREATED : HttpStatus.OK;
        return ResponseEntity.status(status).body(GradingRuleResponse.from(result.rule()));
    }
}
