package dev.moon5.dumm2.order;

import jakarta.validation.Valid;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/production-orders")
@RequiredArgsConstructor
class ProductionOrderController {

    private final ProductionOrderService service;

    /** 새 오더면 201, 이미 받은 같은 오더면 200으로 기존 오더를 돌려준다. */
    @PostMapping
    ResponseEntity<ProductionOrderResponse> receive(@Valid @RequestBody ReceiveOrderRequest request) {
        var result = service.receive(request);
        var status = result.created() ? HttpStatus.CREATED : HttpStatus.OK;
        return ResponseEntity.status(status).body(ProductionOrderResponse.from(result.order()));
    }

    @GetMapping
    List<ProductionOrderResponse> list() {
        return service.list().stream().map(ProductionOrderResponse::from).toList();
    }
}
