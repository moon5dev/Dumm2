package dev.moon5.dumm2.order;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;

/** ERP가 보내는 생산오더 본문. 형식이 틀리면 서비스까지 오지 않고 400으로 끝난다. */
public record ReceiveOrderRequest(
        @NotBlank @Size(max = 30) String orderNo,
        @NotBlank @Size(max = 20) String productCode,
        @NotNull @Positive Integer quantity,
        @NotNull LocalDate dueDate) {}
