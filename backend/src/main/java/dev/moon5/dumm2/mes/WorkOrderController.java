package dev.moon5.dumm2.mes;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

import io.micrometer.observation.Observation;
import io.micrometer.observation.ObservationRegistry;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/mes")
class WorkOrderController {
    record Release(@Positive long controlPlanId, @Min(1) @Max(100000) int quantity) {}

    record Completion(@NotNull UUID requestId,
                      @NotNull @DecimalMin("0") @Digits(integer = 9, fraction = 3) BigDecimal torque) {}

    private final WorkOrders orders;
    private final ErpOutbox outbox;
    private final ObservationRegistry observations;

    WorkOrderController(WorkOrders orders, ErpOutbox outbox, ObservationRegistry observations) {
        this.orders = orders;
        this.outbox = outbox;
        this.observations = observations;
    }

    @GetMapping("/work-orders")
    List<WorkOrders.Summary> list() {
        return orders.list();
    }

    @GetMapping("/work-orders/page")
    MesPage<WorkOrders.GridRow> page(
            @RequestParam(defaultValue = "") @Size(max = 255) String itemCode,
            @RequestParam(defaultValue = "ALL") WorkOrders.ErpFilter erp,
            @RequestParam(defaultValue = "RELEASED_AT") WorkOrders.GridSort sort,
            @RequestParam(defaultValue = "DESC") SortDirection direction,
            @RequestParam(defaultValue = "0") @Min(0) @Max(MesPage.MAX_PAGE) int page) {
        return Observation.createNotStarted("mes.work-orders.page", observations)
                .observe(() -> orders.page(itemCode, erp, sort, direction, page));
    }

    @GetMapping("/work-orders/{id}")
    WorkOrders.Detail detail(@PathVariable UUID id) {
        return orders.detail(id);
    }

    @PostMapping("/work-orders")
    @ResponseStatus(HttpStatus.CREATED)
    WorkOrders.Order release(@Valid @RequestBody Release command) {
        return orders.release(command.controlPlanId(), command.quantity());
    }

    @PostMapping("/work-orders/{id}/completion")
    WorkOrders.Result complete(@PathVariable UUID id, @Valid @RequestBody Completion command) {
        return Observation.createNotStarted("mes.complete.transaction", observations)
                .observe(() -> orders.complete(id, command.requestId(), command.torque()));
    }

    @PostMapping("/work-orders/{id}/erp-retry")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void retry(@PathVariable UUID id) {
        outbox.retry(id);
    }

    @GetMapping("/production-results")
    List<WorkOrders.Result> history(
            @RequestParam @NotBlank @Size(max = 255) String itemCode,
            @RequestParam(defaultValue = "1970-01-01T00:00:00Z") OffsetDateTime since,
            @RequestParam(defaultValue = "50") @Min(1) @Max(200) int limit) {
        return Observation.createNotStarted("mes.production-history.query", observations)
                .observe(() -> orders.history(itemCode, since, limit));
    }
}
