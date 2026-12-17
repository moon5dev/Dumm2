package dev.moon5.dumm2.cell;

import static org.assertj.core.api.Assertions.assertThat;

import dev.moon5.dumm2.TestcontainersConfiguration;
import dev.moon5.dumm2.order.ProductionOrderService;
import dev.moon5.dumm2.order.ReceiveOrderRequest;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
@Sql(statements = "UPDATE stacker SET revision = 0, cathode_lot = NULL, anode_lot = NULL, separator_lot = NULL")
class CellAssemblyApiTest {
    static final String ANODE = "NEG-B";
    static final String SEPARATOR = "SEP-C";

    @Autowired
    MockMvcTester mvc;

    @Autowired
    ProductionOrderService orders;

    @Autowired
    StackerService stackers;

    @Autowired
    CellRepository cells;

    @AfterEach
    void cleanCells() {
        cells.deleteAll();
    }

    String order(String product, int quantity) {
        var orderNo = "ASSEMBLY-" + UUID.randomUUID().toString().substring(0, 16);
        orders.receive(new ReceiveOrderRequest(orderNo, product, quantity, LocalDate.of(2027, 1, 1)));
        return orderNo;
    }

    String cellOrder(int quantity) {
        return order("D2-P60", quantity);
    }

    void mountAll(String stacker, String cathode) {
        stackers.mount(stacker, Stacker.Slot.CATHODE, cathode, 0);
        stackers.mount(stacker, Stacker.Slot.ANODE, ANODE, 1);
        stackers.mount(stacker, Stacker.Slot.SEPARATOR, SEPARATOR, 2);
    }

    /** STK-01에서 POS-A, NEG-B, SEP-C로 적층했다고 보고한다. */
    MvcTestResult assemble(String orderNo, UUID requestId) {
        return assemble("STK-01", orderNo, requestId, "POS-A", SEPARATOR);
    }

    /** {@code stacker}가 null이면 요청 본문에서 필드를 뺀다. */
    MvcTestResult assemble(String stacker, String orderNo, UUID requestId, String cathode, String separator) {
        var stackerField = stacker == null ? "" : "\"stackerCode\":\"%s\",".formatted(stacker);
        return mvc.post()
                .uri("/api/cells")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {%s"orderNo":"%s","requestId":"%s","cathodeLot":"%s","anodeLot":"%s","separatorLot":"%s"}
                        """.formatted(stackerField, orderNo, requestId, cathode, ANODE, separator))
                .exchange();
    }

    MvcTestResult listCells(String orderNo) {
        return mvc.get().uri("/api/cells").param("orderNo", orderNo).exchange();
    }

    String storedCellId(String orderNo, UUID requestId) {
        return "CELL-"
                + cells.findByOrderNoAndRequestId(orderNo, requestId)
                        .orElseThrow()
                        .getId();
    }

    // 등록과 재전송

    @Test
    void issuesCellIdAndRecordsMountedMaterials() {
        // given
        mountAll("STK-01", "POS-A");
        var orderNo = cellOrder(1);
        var requestId = UUID.randomUUID();

        // when
        var response = assemble(orderNo, requestId);

        // then
        var cellId = storedCellId(orderNo, requestId);
        assertThat(response).hasStatus(HttpStatus.CREATED);
        assertThat(response).bodyJson().extractingPath("$.cellId").isEqualTo(cellId);
        var list = assertThat(listCells(orderNo)).hasStatusOk().bodyJson();
        list.extractingPath("$[0].cellId").isEqualTo(cellId);
        list.extractingPath("$[0].orderNo").isEqualTo(orderNo);
        list.extractingPath("$[0].cathodeLot").isEqualTo("POS-A");
        list.extractingPath("$[0].anodeLot").isEqualTo(ANODE);
        list.extractingPath("$[0].separatorLot").isEqualTo(SEPARATOR);
    }

    @Test
    void retryWithSameRequestIdReturnsTheSameCell() {
        // given
        mountAll("STK-01", "POS-A");
        var orderNo = cellOrder(1);
        var requestId = UUID.randomUUID();
        assemble(orderNo, requestId);

        // when
        var retry = assemble(orderNo, requestId);

        // then
        assertThat(retry).hasStatusOk();
        assertThat(retry).bodyJson().extractingPath("$.cellId").isEqualTo(storedCellId(orderNo, requestId));
        assertThat(cells.countByOrderNo(orderNo)).isOne();
    }

    @Test
    void sameRequestIdWithDifferentLotIsRejected() {
        // given
        mountAll("STK-01", "POS-A");
        var orderNo = cellOrder(1);
        var requestId = UUID.randomUUID();
        assemble(orderNo, requestId);

        // when
        var response = assemble("STK-01", orderNo, requestId, "POS-A", "SEP-D");

        // then
        assertThat(response).hasStatus(HttpStatus.CONFLICT);
        assertThat(cells.countByOrderNo(orderNo)).isOne();
    }

    @Test
    void sameRequestIdOnAnotherStackerIsRejected() {
        // given
        mountAll("STK-01", "POS-A");
        mountAll("STK-02", "POS-B");
        var orderNo = cellOrder(2);
        var requestId = UUID.randomUUID();
        assemble(orderNo, requestId);

        // when
        var response = assemble("STK-02", orderNo, requestId, "POS-A", SEPARATOR);

        // then
        assertThat(response).hasStatus(HttpStatus.CONFLICT);
        assertThat(cells.countByOrderNo(orderNo)).isOne();
    }

    @Test
    void retryAfterRollChangeReturnsTheOriginalMaterials() {
        // given
        mountAll("STK-01", "POS-A");
        var orderNo = cellOrder(2);
        var requestId = UUID.randomUUID();
        assemble(orderNo, requestId);
        stackers.mount("STK-01", Stacker.Slot.CATHODE, "POS-B", 3);

        // when
        var retry = assemble(orderNo, requestId);

        // then
        assertThat(retry).hasStatusOk();
        var json = assertThat(retry).bodyJson();
        json.extractingPath("$.cellId").isEqualTo(storedCellId(orderNo, requestId));
        json.extractingPath("$.cathodeLot").isEqualTo("POS-A");
    }

    // 적층기와 자재

    @Test
    void newCellWithAReplacedLotIsRejected() {
        // given
        mountAll("STK-01", "POS-A");
        var orderNo = cellOrder(2);
        assemble(orderNo, UUID.randomUUID());
        stackers.mount("STK-01", Stacker.Slot.CATHODE, "POS-B", 3);

        // when: 작업자 화면에는 교체 전 LOT가 남아 있었다.
        var response = assemble(orderNo, UUID.randomUUID());

        // then
        assertThat(response).hasStatus(HttpStatus.CONFLICT);
        assertThat(cells.countByOrderNo(orderNo)).isOne();
    }

    @Test
    void changingOneRollKeepsEarlierCellsMaterials() {
        // given
        mountAll("STK-01", "POS-A");
        var orderNo = cellOrder(2);
        assemble(orderNo, UUID.randomUUID());
        stackers.mount("STK-01", Stacker.Slot.CATHODE, "POS-B", 3);

        // when
        var response = assemble("STK-01", orderNo, UUID.randomUUID(), "POS-B", SEPARATOR);

        // then
        assertThat(response).hasStatus(HttpStatus.CREATED);
        var history = cells.listStackingResults(orderNo);
        assertThat(history).extracting(StackingResult::getCathodeLot).containsExactly("POS-B", "POS-A");
        assertThat(history).extracting(StackingResult::getAnodeLot).containsOnly(ANODE);
        assertThat(history).extracting(StackingResult::getSeparatorLot).containsOnly(SEPARATOR);
    }

    @Test
    void registeringCellsDoesNotChangeStackerRevision() {
        // given: 세 번 장착해 리비전이 3이다.
        mountAll("STK-01", "POS-A");
        var orderNo = cellOrder(2);

        // when
        assemble(orderNo, UUID.randomUUID());
        assemble(orderNo, UUID.randomUUID());

        // then
        var stacker = mvc.get().uri("/api/stackers/STK-01").exchange();
        assertThat(stacker).bodyJson().extractingPath("$.revision").isEqualTo(3);
        assertThat(cells.countByOrderNo(orderNo)).isEqualTo(2);
    }

    @Test
    void cannotRegisterBeforeAllThreeMaterialsAreMounted() {
        // given
        var orderNo = cellOrder(1);
        stackers.mount("STK-01", Stacker.Slot.CATHODE, "POS-A", 0);
        stackers.mount("STK-01", Stacker.Slot.ANODE, ANODE, 1);

        // when
        var response = assemble(orderNo, UUID.randomUUID());

        // then
        assertThat(response).hasStatus(HttpStatus.CONFLICT);
        assertThat(cells.countByOrderNo(orderNo)).isZero();
    }

    @Test
    void emptyStackerIsRejectedEvenIfAnotherIsReady() {
        // given: STK-01만 준비됐다.
        mountAll("STK-01", "POS-A");
        var orderNo = cellOrder(1);

        // when
        var response = assemble("STK-02", orderNo, UUID.randomUUID(), "POS-A", SEPARATOR);

        // then
        assertThat(response).hasStatus(HttpStatus.CONFLICT);
        assertThat(cells.countByOrderNo(orderNo)).isZero();
    }

    @Test
    void recordsEachStackerWithItsOwnMaterials() {
        // given
        mountAll("STK-01", "POS-A");
        mountAll("STK-02", "POS-B");
        var orderNo = cellOrder(2);

        // when
        assemble(orderNo, UUID.randomUUID());
        assemble("STK-02", orderNo, UUID.randomUUID(), "POS-B", SEPARATOR);

        // then: 최근에 등록한 셀이 먼저 나온다.
        var list = assertThat(listCells(orderNo)).bodyJson();
        list.extractingPath("$[0].stackerCode").isEqualTo("STK-02");
        list.extractingPath("$[0].cathodeLot").isEqualTo("POS-B");
        list.extractingPath("$[1].stackerCode").isEqualTo("STK-01");
        list.extractingPath("$[1].cathodeLot").isEqualTo("POS-A");
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = " ")
    void requiresStackerCode(String stacker) {
        // given: 준비된 적층기가 있어도 서버가 대신 고르지 않는다.
        mountAll("STK-01", "POS-A");
        var orderNo = cellOrder(1);

        // when
        var response = assemble(stacker, orderNo, UUID.randomUUID(), "POS-A", SEPARATOR);

        // then
        assertThat(response).hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(cells.countByOrderNo(orderNo)).isZero();
    }

    @Test
    void rejectsUnknownStacker() {
        // given
        mountAll("STK-01", "POS-A");
        var orderNo = cellOrder(1);

        // when
        var response = assemble("UNKNOWN", orderNo, UUID.randomUUID(), "POS-A", SEPARATOR);

        // then
        assertThat(response).hasStatus(HttpStatus.NOT_FOUND);
        assertThat(cells.countByOrderNo(orderNo)).isZero();
    }

    // 오더

    @Test
    void rejectsCellsBeyondOrderQuantity() {
        // given
        mountAll("STK-01", "POS-A");
        var orderNo = cellOrder(1);
        assemble(orderNo, UUID.randomUUID());

        // when
        var response = assemble(orderNo, UUID.randomUUID());

        // then
        assertThat(response).hasStatus(HttpStatus.CONFLICT);
        assertThat(cells.countByOrderNo(orderNo)).isOne();
    }

    @Test
    void rejectsUnknownOrder() {
        // when
        var response = assemble("missing-order", UUID.randomUUID());

        // then
        assertThat(response).hasStatus(HttpStatus.NOT_FOUND);
        assertThat(cells.count()).isZero();
    }

    @Test
    void rejectsOrdersForOtherProducts() {
        // given: D2-M12는 모듈 제품이다.
        mountAll("STK-01", "POS-A");
        var moduleOrder = order("D2-M12", 1);

        // when
        var response = assemble(moduleOrder, UUID.randomUUID());

        // then
        assertThat(response).hasStatus(HttpStatus.CONFLICT);
        assertThat(cells.count()).isZero();
    }

    @Test
    void rejectsBlankLot() {
        // given
        var orderNo = cellOrder(1);

        // when
        var response = assemble("STK-01", orderNo, UUID.randomUUID(), "POS-A", " ");

        // then
        assertThat(response).hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(cells.count()).isZero();
    }

    // 동시 요청

    @Test
    void twoStackersCompetingForTheLastCellCreateOnlyOne() throws Exception {
        // given
        mountAll("STK-01", "POS-A");
        mountAll("STK-02", "POS-B");
        var orderNo = cellOrder(1);
        var start = new CountDownLatch(1);

        try (var executor = Executors.newFixedThreadPool(2)) {
            // when
            var a = executor.submit(() -> {
                start.await();
                return assemble(orderNo, UUID.randomUUID()).getResponse().getStatus();
            });
            var b = executor.submit(() -> {
                start.await();
                return assemble("STK-02", orderNo, UUID.randomUUID(), "POS-B", SEPARATOR)
                        .getResponse()
                        .getStatus();
            });
            start.countDown();

            // then: 어느 적층기가 먼저 오더 잠금을 얻을지는 정하지 않는다.
            assertThat(List.of(a.get(10, TimeUnit.SECONDS), b.get(10, TimeUnit.SECONDS)))
                    .containsExactlyInAnyOrder(201, 409);
        }
        assertThat(cells.countByOrderNo(orderNo)).isOne();
    }
}
