package dev.moon5.dumm2.order;

import java.time.Instant;
import java.time.LocalDate;

public record ProductionOrderResponse(
        String orderNo, String productCode, int quantity, LocalDate dueDate, Instant receivedAt) {

    static ProductionOrderResponse from(ProductionOrder order) {
        return new ProductionOrderResponse(
                order.getOrderNo(),
                order.getProductCode(),
                order.getQuantity(),
                order.getDueDate(),
                order.getReceivedAt());
    }
}
