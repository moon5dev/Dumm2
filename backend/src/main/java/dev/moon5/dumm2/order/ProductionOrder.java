package dev.moon5.dumm2.order;

import dev.moon5.dumm2.product.Product;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import java.time.Instant;
import java.time.LocalDate;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** ERP가 내려보낸 생산오더. "무엇을 언제까지 몇 개 만들라"는 지시다. */
@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ProductionOrder {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String orderNo;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "product_code")
    private Product product;

    private int quantity;
    private LocalDate dueDate;
    private Instant receivedAt;

    private ProductionOrder(String orderNo, Product product, int quantity, LocalDate dueDate, Instant receivedAt) {
        this.orderNo = orderNo;
        this.product = product;
        this.quantity = quantity;
        this.dueDate = dueDate;
        this.receivedAt = receivedAt;
    }

    static ProductionOrder receive(ReceiveOrderRequest request, Product product, Instant receivedAt) {
        return new ProductionOrder(request.orderNo(), product, request.quantity(), request.dueDate(), receivedAt);
    }

    /** ERP가 같은 오더번호로 다시 보낸 내용이 처음 받은 내용과 같은지 본다. 수신 시각은 비교하지 않는다. */
    boolean hasSameContentAs(ReceiveOrderRequest request) {
        return product.getCode().equals(request.productCode())
                && quantity == request.quantity()
                && dueDate.equals(request.dueDate());
    }
}
