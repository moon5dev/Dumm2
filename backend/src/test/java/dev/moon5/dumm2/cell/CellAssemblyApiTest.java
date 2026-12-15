package dev.moon5.dumm2.cell;

import static org.assertj.core.api.Assertions.assertThat;

import dev.moon5.dumm2.TestcontainersConfiguration;
import dev.moon5.dumm2.order.ProductionOrderService;
import dev.moon5.dumm2.order.ReceiveOrderRequest;
import java.time.LocalDate;
import java.util.UUID;
import java.util.concurrent.*;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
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
    @Autowired
    MockMvcTester mvc;

    @Autowired
    ProductionOrderService orders;

    @Autowired
    CellRepository cells;

    @AfterEach
    void cleanCells() {
        cells.deleteAll();
    }

    String order(String product, int qty) {
        var no = "ASSEMBLY-" + UUID.randomUUID().toString().substring(0, 16);
        orders.receive(new ReceiveOrderRequest(no, product, qty, LocalDate.of(2027, 1, 1)));
        return no;
    }

    MvcTestResult submit(String no, UUID id, String separator) {
        return submit(no, id, "POS-A", separator);
    }

    MvcTestResult submit(String no, UUID id, String cathode, String separator) {
        return submitOn("STK-01", no, id, cathode, separator);
    }

    MvcTestResult submitOn(String code, String no, UUID id, String cathode, String separator) {
        return mvc.post()
                .uri("/api/cells")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"stackerCode":"%s","orderNo":"%s","requestId":"%s","cathodeLot":"%s","anodeLot":"NEG-B","separatorLot":"%s"}
                    """.formatted(code, no, id, cathode, separator))
                .exchange();
    }

    MvcTestResult mount(String slot, String lot, int revision) {
        return mountOn("STK-01", slot, lot, revision);
    }

    MvcTestResult mountOn(String code, String slot, String lot, int revision) {
        return mvc.put()
                .uri("/api/stackers/{code}/materials", code)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"slot":"%s","lot":"%s","revision":%d}
                        """.formatted(slot, lot, revision))
                .exchange();
    }

    void loadStacker() {
        loadStacker("STK-01", "POS-A");
    }

    void loadStacker(String code, String cathode) {
        assertThat(mountOn(code, "CATHODE", cathode, 0)).hasStatusOk();
        assertThat(mountOn(code, "ANODE", "NEG-B", 1)).hasStatusOk();
        assertThat(mountOn(code, "SEPARATOR", "SEP-C", 2)).hasStatusOk();
    }

    @Test
    void recordsEachStackerAndItsOwnMaterialsForOneOrder() {
        var no = order("D2-P60", 2);
        loadStacker();
        var id = UUID.randomUUID();
        assertThat(submit(no, id, "SEP-C")).hasStatus(HttpStatus.CREATED);
        assertThat(submitOn("STK-02", no, UUID.randomUUID(), "POS-A", "SEP-C")).hasStatus(HttpStatus.CONFLICT);
        loadStacker("STK-02", "POS-B");
        assertThat(mount("CATHODE", "POS-C", 3)).hasStatusOk();
        var machines = mvc.get().uri("/api/stackers").exchange();
        var states = assertThat(machines).bodyJson();
        states.extractingPath("$[0].cathodeLot").isEqualTo("POS-C");
        states.extractingPath("$[1].cathodeLot").isEqualTo("POS-B");
        states.extractingPath("$[1].revision").isEqualTo(3);
        assertThat(submitOn("STK-02", no, id, "POS-A", "SEP-C")).hasStatus(HttpStatus.CONFLICT);
        assertThat(submitOn("STK-02", no, UUID.randomUUID(), "POS-B", "SEP-C")).hasStatus(HttpStatus.CREATED);
        var result = mvc.get().uri("/api/cells").param("orderNo", no).exchange();
        var history = assertThat(result).bodyJson();
        history.extractingPath("$[0].stackerCode").isEqualTo("STK-02");
        history.extractingPath("$[0].cathodeLot").isEqualTo("POS-B");
        history.extractingPath("$[1].stackerCode").isEqualTo("STK-01");
        history.extractingPath("$[1].cathodeLot").isEqualTo("POS-A");
    }

    @Test
    void requiresAStackerCodeEvenWhenTheFirstStackerIsReady() {
        loadStacker();
        var no = order("D2-P60", 1);
        var missingCode = mvc.post()
                .uri("/api/cells")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"orderNo":"%s","requestId":"%s","cathodeLot":"POS-A","anodeLot":"NEG-B","separatorLot":"SEP-C"}
                        """.formatted(no, UUID.randomUUID()))
                .exchange();
        assertThat(missingCode).hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(submitOn(" ", no, UUID.randomUUID(), "POS-A", "SEP-C")).hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(cells.countByOrderNo(no)).isZero();
    }

    @Test
    void rejectsUnknownStackerInsteadOfUsingTheFirst() {
        loadStacker();
        var no = order("D2-P60", 1);
        assertThat(mountOn("UNKNOWN", "CATHODE", "POS-X", 3)).hasStatus(HttpStatus.NOT_FOUND);
        assertThat(submitOn("UNKNOWN", no, UUID.randomUUID(), "POS-A", "SEP-C")).hasStatus(HttpStatus.NOT_FOUND);
        assertThat(cells.countByOrderNo(no)).isZero();
    }

    @Test
    void changingOneRollPreservesPreviousCellsAndReplaysTheOriginalRequest() {
        loadStacker();
        var no = order("D2-P60", 2);
        var id = UUID.randomUUID();
        assertThat(submit(no, id, "SEP-C")).hasStatus(HttpStatus.CREATED);
        assertThat(mount("CATHODE", " POS-B ", 3)).hasStatusOk();
        assertThat(mount("CATHODE", "POS-B", 3)).hasStatusOk();
        assertThat(mount("CATHODE", "POS-X", 3)).hasStatus(HttpStatus.CONFLICT);
        var current = mvc.get().uri("/api/stackers/STK-01").exchange();
        assertThat(current).bodyJson().extractingPath("$.revision").isEqualTo(4);
        assertThat(current).bodyJson().extractingPath("$.cathodeLot").isEqualTo("POS-B");
        assertThat(submit(no, id, "SEP-C")).hasStatusOk();
        assertThat(submit(no, UUID.randomUUID(), "SEP-C")).hasStatus(HttpStatus.CONFLICT);
        assertThat(submit(no, UUID.randomUUID(), "POS-B", "SEP-C")).hasStatus(HttpStatus.CREATED);

        var history = cells.findByOrderNoOrderByIdDesc(no);
        assertThat(history).extracting(AssembledCell::getCathodeLot).containsExactly("POS-B", "POS-A");
        assertThat(history).extracting(AssembledCell::getAnodeLot).containsOnly("NEG-B");
        assertThat(history).extracting(AssembledCell::getSeparatorLot).containsOnly("SEP-C");
    }

    @Test
    void registeringTwoCellsWithTheSameMaterialsKeepsTheStackerRevision() {
        loadStacker();
        var no = order("D2-P60", 2);
        assertThat(submit(no, UUID.randomUUID(), "SEP-C")).hasStatus(HttpStatus.CREATED);
        assertThat(submit(no, UUID.randomUUID(), "SEP-C")).hasStatus(HttpStatus.CREATED);

        var current = mvc.get().uri("/api/stackers/STK-01").exchange();
        assertThat(current).bodyJson().extractingPath("$.revision").isEqualTo(3);
        assertThat(cells.countByOrderNo(no)).isEqualTo(2);
    }

    @Test
    void cannotRegisterBeforeAllThreeMaterialsAreMounted() {
        var no = order("D2-P60", 1);
        assertThat(mount("CATHODE", "POS-A", 0)).hasStatusOk();
        assertThat(mount("ANODE", "NEG-B", 1)).hasStatusOk();
        assertThat(mount("SEPARATOR", " ", 2)).hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(submit(no, UUID.randomUUID(), "SEP-C")).hasStatus(HttpStatus.CONFLICT);
        assertThat(cells.countByOrderNo(no)).isZero();
    }

    @Test
    void storesGenealogyAndReturnsSameCellOnRetry() {
        loadStacker();
        var no = order("D2-P60", 1);
        var id = UUID.randomUUID();
        var result = submit(no, id, "SEP-C");
        assertThat(result).hasStatus(HttpStatus.CREATED);
        var stored = cells.findByOrderNoAndRequestId(no, id).orElseThrow();
        var serial = "CELL-" + stored.getId();
        assertThat(result).bodyJson().extractingPath("$.cellId").isEqualTo(serial);
        var retry = submit(no, id, "SEP-C");
        assertThat(retry).hasStatusOk();
        assertThat(retry).bodyJson().extractingPath("$.cellId").isEqualTo(serial);
        assertThat(submit(no, id, "SEP-D")).hasStatus(HttpStatus.CONFLICT);
        var list = mvc.get().uri("/api/cells").param("orderNo", no).exchange();
        assertThat(list).hasStatusOk();
        var json = assertThat(list).bodyJson();
        json.extractingPath("$[0].cellId").isEqualTo(serial);
        json.extractingPath("$[0].orderNo").isEqualTo(no);
        json.extractingPath("$[0].cathodeLot").isEqualTo("POS-A");
        json.extractingPath("$[0].anodeLot").isEqualTo("NEG-B");
        json.extractingPath("$[0].separatorLot").isEqualTo("SEP-C");
        assertThat(cells.countByOrderNo(no)).isOne();
    }

    @Test
    void invalidAssembliesLeaveNoCells() {
        var no = order("D2-P60", 5);
        assertThat(submit(no, UUID.randomUUID(), " ")).hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(submit("missing-order", UUID.randomUUID(), "S")).hasStatus(HttpStatus.NOT_FOUND);
        var module = order("D2-M12", 1);
        assertThat(submit(module, UUID.randomUUID(), "S")).hasStatus(HttpStatus.CONFLICT);
        assertThat(cells.count()).isZero();
    }

    @Test
    void twoStackersShareTheLastCellOfAnOrder() throws Exception {
        loadStacker();
        loadStacker("STK-02", "POS-B");
        var no = order("D2-P60", 1);
        var start = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var a = executor.submit(() -> {
                start.await();
                return submit(no, UUID.randomUUID(), "SEP-C").getResponse().getStatus();
            });
            var b = executor.submit(() -> {
                start.await();
                return submitOn("STK-02", no, UUID.randomUUID(), "POS-B", "SEP-C")
                        .getResponse()
                        .getStatus();
            });
            start.countDown();
            assertThat(java.util.List.of(a.get(10, TimeUnit.SECONDS), b.get(10, TimeUnit.SECONDS)))
                    .containsExactlyInAnyOrder(201, 409);
        }
        assertThat(cells.countByOrderNo(no)).isOne();
    }
}
