package dev.moon5.dumm2.order;

import dev.moon5.dumm2.product.ProductRepository;
import java.time.Instant;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class ProductionOrderService {

    private final ProductionOrderRepository orders;
    private final ProductRepository products;

    /** 저장된 오더와, 이번 요청으로 새로 만들어졌는지(true) 이미 있던 것인지(false). */
    public record ReceiveResult(ProductionOrder order, boolean created) {}

    // 중복 저장 실패 시 저장 트랜잭션의 롤백이 끝난 뒤 기존 오더를 재조회한다.
    // 전체를 @Transactional로 묶으면 실패한 트랜잭션에서 재조회하게 된다. 상위 트랜잭션에서도 호출하지 않는다.
    public ReceiveResult receive(ReceiveOrderRequest request) {
        var product = products.findById(request.productCode())
                .orElseThrow(() -> new UnknownProductException(request.productCode()));

        var existing = orders.findByOrderNo(request.orderNo());
        if (existing.isPresent()) {
            return resent(existing.get(), request);
        }

        try {
            var saved = orders.saveAndFlush(ProductionOrder.receive(request, product, Instant.now()));
            return new ReceiveResult(saved, true);
        } catch (DataIntegrityViolationException e) {
            // 동시 수신으로 먼저 저장된 오더가 있으면 재전송으로 판단하고, 없으면 원래 예외를 전달한다.
            var winner = orders.findByOrderNo(request.orderNo()).orElseThrow(() -> e);
            return resent(winner, request);
        }
    }

    public List<ProductionOrder> list() {
        return orders.findAllByOrderByReceivedAtDescIdDesc();
    }

    private static ReceiveResult resent(ProductionOrder existing, ReceiveOrderRequest request) {
        if (!existing.hasSameContentAs(request)) {
            throw new OrderConflictException(request.orderNo());
        }
        return new ReceiveResult(existing, false);
    }
}
