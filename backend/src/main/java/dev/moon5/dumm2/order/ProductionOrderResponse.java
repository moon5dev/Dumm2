package dev.moon5.dumm2.order;

import dev.moon5.dumm2.product.ProductType;
import java.time.Instant;
import java.time.LocalDate;

public record ProductionOrderResponse(
        String orderNo,
        String productCode,
        ProductType productType,
        int quantity,
        LocalDate dueDate,
        Instant receivedAt) {

    static ProductionOrderResponse from(ProductionOrder order) {
        return new ProductionOrderResponse(
                order.getOrderNo(),
                order.getProduct().getCode(),
                order.getProduct().getType(),
                order.getQuantity(),
                order.getDueDate(),
                order.getReceivedAt());
    }
}
