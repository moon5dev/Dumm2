package dev.moon5.dumm2.mes;

import io.micrometer.observation.Observation;
import io.micrometer.observation.ObservationRegistry;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.net.URI;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
class ErpOrderController {
    record ProductionOrder(
            @NotBlank @Size(max = 80) String orderNumber,
            @NotBlank @Size(max = 255) String itemCode,

            @NotNull @Digits(integer = 6, fraction = 0) @Min(1) @Max(100000) BigDecimal quantity) {}

    private final WorkOrders orders;
    private final ObservationRegistry observations;

    ErpOrderController(WorkOrders orders, ObservationRegistry observations) {
        this.orders = orders;
        this.observations = observations;
    }

    @PostMapping("/api/erp/production-orders")
    ResponseEntity<WorkOrders.Order> receive(@Valid @RequestBody ProductionOrder command) {
        var receipt = Observation.createNotStarted("mes.erp.order.receive", observations)
                .observe(() -> orders.receive(
                        command.orderNumber(),
                        command.itemCode(),
                        command.quantity().intValueExact()));
        if (receipt.created()) {
            return ResponseEntity.created(
                            URI.create("/api/mes/work-orders/" + receipt.order().id()))
                    .body(receipt.order());
        }
        return ResponseEntity.ok(receipt.order());
    }
}
