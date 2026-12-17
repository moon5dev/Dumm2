package dev.moon5.dumm2.order;

import static org.assertj.core.api.Assertions.assertThat;

import dev.moon5.dumm2.TestcontainersConfiguration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class ProductionOrderApiTest {

    @Autowired
    MockMvcTester mvc;

    @Autowired
    ProductionOrderRepository orders;

    @Autowired
    ProductionOrderService service;

    @BeforeEach
    void deleteOrders() {
        orders.deleteAll();
    }

    @Test
    void receivesNewOrderWith201AndShowsItInTheList() {
        var response = post(order("PO-1001", "D2-P60", 480, "2027-01-15"));

        assertThat(response).hasStatus(HttpStatus.CREATED);
        assertThat(response).bodyJson().extractingPath("$.orderNo").isEqualTo("PO-1001");
        assertThat(response).bodyJson().extractingPath("$.receivedAt").isNotNull();

        var list = mvc.get().uri("/api/production-orders").exchange();
        assertThat(list).hasStatusOk();
        assertThat(list).bodyJson().extractingPath("$[0].orderNo").isEqualTo("PO-1001");
        assertThat(list).bodyJson().extractingPath("$[0].productCode").isEqualTo("D2-P60");
        assertThat(list).bodyJson().extractingPath("$[0].productType").isEqualTo("CELL");
        assertThat(list).bodyJson().extractingPath("$[0].quantity").isEqualTo(480);
        assertThat(list).bodyJson().extractingPath("$[0].dueDate").isEqualTo("2027-01-15");
    }

    @Test
    void returnsTheExistingOrderWith200WhenTheSameOrderIsResent() {
        post(order("PO-1002", "D2-P60", 480, "2027-01-15"));

        var resent = post(order("PO-1002", "D2-P60", 480, "2027-01-15"));

        assertThat(resent).hasStatusOk();
        assertThat(resent).bodyJson().extractingPath("$.orderNo").isEqualTo("PO-1002");
        assertThat(orders.count()).isEqualTo(1);
    }

    @Test
    void rejectsWith409AndKeepsTheFirstOrderWhenTheSameOrderNumberComesWithDifferentContent() {
        post(order("PO-1003", "D2-P60", 480, "2027-01-15"));

        var changed = post(order("PO-1003", "D2-P60", 500, "2027-01-15"));

        assertThat(changed).hasStatus(HttpStatus.CONFLICT);
        assertThat(changed).bodyJson().extractingPath("$.detail").asString().contains("PO-1003");
        assertThat(orders.findByOrderNo("PO-1003").orElseThrow().getQuantity()).isEqualTo(480);
    }

    @Test
    void rejectsWith400WhenQuantityIsNotPositive() {
        var response = post(order("PO-1004", "D2-P60", 0, "2027-01-15"));

        assertThat(response).hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(orders.count()).isZero();
    }

    @Test
    void rejectsWith400WhenTheProductCodeIsNotRegistered() {
        var response = post(order("PO-1005", "D2-X99", 480, "2027-01-15"));

        assertThat(response).hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(response).bodyJson().extractingPath("$.detail").asString().contains("D2-X99");
        assertThat(orders.count()).isZero();
    }

    /**
     * 같은 오더가 동시에 여러 번 들어와도 한 건만 남고, 정확히 한 요청만 "새로 만듦"이 된다.
     *
     * <p>스레드들이 동시에 출발하게 맞추지만, 실제로 "조회는 둘 다 통과하고 저장에서 고유 제약에 걸리는" 순서가 생기는지는 실행마다 다르다.
     * 이 테스트는 어느 순서로 끝나든 결과가 같아야 한다는 것을 확인한다.
     */
    @Test
    void keepsOneOrderWhenTheSameOrderArrivesConcurrently() throws Exception {
        int threads = 8;
        var request = new ReceiveOrderRequest("PO-1006", "D2-P60", 480, java.time.LocalDate.parse("2027-01-15"));
        var start = new CountDownLatch(1);

        try (var executor = Executors.newFixedThreadPool(threads)) {
            List<Future<Boolean>> results = new ArrayList<>();
            for (int i = 0; i < threads; i++) {
                Callable<Boolean> receive = () -> {
                    start.await();
                    return service.receive(request).created();
                };
                results.add(executor.submit(receive));
            }
            start.countDown();

            int created = 0;
            for (var result : results) {
                if (result.get()) {
                    created++;
                }
            }
            assertThat(created).isEqualTo(1);
        }
        assertThat(orders.count()).isEqualTo(1);
    }

    private MvcTestResult post(String json) {
        return mvc.post()
                .uri("/api/production-orders")
                .contentType(MediaType.APPLICATION_JSON)
                .content(json)
                .exchange();
    }

    private static String order(String orderNo, String productCode, int quantity, String dueDate) {
        return """
                {"orderNo": "%s", "productCode": "%s", "quantity": %d, "dueDate": "%s"}
                """.formatted(orderNo, productCode, quantity, dueDate);
    }
}
