package dev.moon5.dumm2.cell;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

import dev.moon5.dumm2.TestcontainersConfiguration;
import dev.moon5.dumm2.order.ProductionOrderService;
import dev.moon5.dumm2.order.ReceiveOrderRequest;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

/** 서버 시계를 바꿔 가며 24시간 경계를 확인한다. 기본 시각은 {@link #START}다. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
@Sql(
        statements = {
            "DELETE FROM tray_pre_aging",
            "UPDATE tray_slot SET cell_id = NULL, loaded_at = NULL",
            "DELETE FROM cell",
            "UPDATE stacker SET revision = 0, cathode_lot = NULL, anode_lot = NULL, separator_lot = NULL"
        })
class TrayPreAgingApiTest {
    static final Instant START = Instant.parse("2027-01-01T01:00:00Z");
    static final Instant READY = START.plus(Duration.ofHours(24));
    static final String PATH = "/api/trays/TRAY-01/pre-aging";

    @Autowired
    MockMvcTester mvc;

    @Autowired
    ProductionOrderService orders;

    @Autowired
    StackerService stackers;

    @Autowired
    CellAssemblyService assembly;

    @Autowired
    CellProcessService processing;

    @Autowired
    JdbcTemplate jdbc;

    @MockitoBean
    Clock clock;

    @BeforeEach
    void prepareLine() {
        now(START);
        orders.receive(new ReceiveOrderRequest("PO-PRE", "D2-P60", 3, LocalDate.of(2027, 1, 31)));
        stackers.mount("STK-01", Stacker.Slot.CATHODE, "POS-A", 0);
        stackers.mount("STK-01", Stacker.Slot.ANODE, "NEG-A", 1);
        stackers.mount("STK-01", Stacker.Slot.SEPARATOR, "SEP-A", 2);
    }

    void now(Instant instant) {
        when(clock.instant()).thenReturn(instant);
    }

    String sealedCell() {
        var cellId = assembly.assemble(
                        new AssembleCellRequest("PO-PRE", "STK-01", UUID.randomUUID(), "POS-A", "NEG-A", "SEP-A"))
                .cell()
                .cellId();
        processing.recordPackaging(cellId, "FILM-A");
        processing.recordSealing(cellId, "EL-A");
        return cellId;
    }

    MvcTestResult load(String id, String tray, int slot) {
        return mvc.put()
                .uri("/api/trays/{tray}/slots/{slot}", tray, slot)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"cellId\":\"" + id + "\"}")
                .exchange();
    }

    MvcTestResult start() {
        return mvc.put().uri(PATH + "/start").exchange();
    }

    MvcTestResult complete() {
        return mvc.put().uri(PATH + "/complete").exchange();
    }

    MvcTestResult current() {
        return mvc.get().uri(PATH).exchange();
    }

    static String body(MvcTestResult result) throws Exception {
        return result.getResponse().getContentAsString();
    }

    // 시작

    @Test
    void startRecordsCellCountAndReadyTime() {
        // given
        load(sealedCell(), "TRAY-01", 7);

        // when
        var response = start();

        // then
        var json = assertThat(response).hasStatusOk().bodyJson();
        json.extractingPath("$.cellCountAtStart").isEqualTo(1);
        json.extractingPath("$.status").isEqualTo("IN_PROGRESS");
        json.extractingPath("$.startedAt").isEqualTo(START.toString());
        json.extractingPath("$.readyAt").isEqualTo(READY.toString());
    }

    @Test
    void startRetryKeepsTheOriginalStartTime() throws Exception {
        // given
        load(sealedCell(), "TRAY-01", 7);
        var first = start();
        now(READY.minusNanos(1000));

        // when
        var retry = start();

        // then
        assertThat(retry).hasStatusOk().bodyJson().isStrictlyEqualTo(body(first));
    }

    @Test
    void cannotStartEmptyTray() {
        // when
        var response = start();

        // then
        assertThat(response).hasStatus(HttpStatus.CONFLICT);
        assertThat(current()).bodyJson().extractingPath("$.status").isEqualTo("NOT_STARTED");
    }

    @Test
    void unknownTrayIsNotFound() {
        var missing = "/api/trays/MISSING/pre-aging";
        assertThat(mvc.get().uri(missing)).hasStatus(HttpStatus.NOT_FOUND);
        assertThat(mvc.put().uri(missing + "/start")).hasStatus(HttpStatus.NOT_FOUND);
        assertThat(mvc.put().uri(missing + "/complete")).hasStatus(HttpStatus.NOT_FOUND);
    }

    // 완료

    @Test
    void cannotCompleteBeforeStart() {
        // when
        var response = complete();

        // then
        assertThat(response).hasStatus(HttpStatus.CONFLICT);
        assertThat(current()).bodyJson().extractingPath("$.status").isEqualTo("NOT_STARTED");
    }

    @Test
    void cannotCompleteOneMicrosecondBefore24Hours() {
        // given: 24시간에서 1마이크로초가 모자란 시각
        load(sealedCell(), "TRAY-01", 7);
        start();
        now(READY.minusNanos(1000));

        // when
        var response = complete();

        // then
        assertThat(response).hasStatus(HttpStatus.CONFLICT);
        assertThat(current()).bodyJson().extractingPath("$.completedAt").isNull();
    }

    @Test
    void becomesReadyToCompleteExactlyAt24Hours() {
        // given
        load(sealedCell(), "TRAY-01", 7);
        start();

        // when
        now(READY);

        // then: 스케줄러 없이 조회할 때 현재 시각과 비교한다.
        assertThat(current()).bodyJson().extractingPath("$.status").isEqualTo("READY_TO_COMPLETE");
    }

    @Test
    void completesAt24HoursWithTheServerTime() {
        // given
        load(sealedCell(), "TRAY-01", 7);
        start();
        now(READY);

        // when
        var response = complete();

        // then
        var json = assertThat(response).hasStatusOk().bodyJson();
        json.extractingPath("$.status").isEqualTo("COMPLETED");
        json.extractingPath("$.completedAt").isEqualTo(READY.toString());
    }

    @Test
    void requestsAfterCompletionReturnTheCompletedRecord() throws Exception {
        // given
        load(sealedCell(), "TRAY-01", 7);
        start();
        now(READY);
        var done = complete();

        // when
        now(READY.plusSeconds(60));

        // then: 완료 시각이 재전송 시각으로 바뀌지 않는다.
        assertThat(complete()).hasStatusOk().bodyJson().isStrictlyEqualTo(body(done));
        assertThat(start()).hasStatusOk().bodyJson().isStrictlyEqualTo(body(done));
        assertThat(current()).hasStatusOk().bodyJson().isStrictlyEqualTo(body(done));
    }

    // 시작 후 적재

    @Test
    void rejectsNewCellsAfterStart() {
        // given
        load(sealedCell(), "TRAY-01", 7);
        start();

        // when
        var response = load(sealedCell(), "TRAY-01", 8);

        // then
        assertThat(response).hasStatus(HttpStatus.CONFLICT);
    }

    @Test
    void acceptsPlacementRetryAfterStart() throws Exception {
        // given
        var cell = sealedCell();
        var first = load(cell, "TRAY-01", 7);
        start();

        // when
        var retry = load(cell, "TRAY-01", 7);

        // then
        assertThat(retry).hasStatusOk().bodyJson().isStrictlyEqualTo(body(first));
    }

    @Test
    void trayStaysFrozenAfterCompletion() {
        // given
        load(sealedCell(), "TRAY-01", 7);
        start();
        now(READY.plusSeconds(1));
        assertThat(complete()).hasStatusOk();

        // when
        var response = load(sealedCell(), "TRAY-01", 8);

        // then
        assertThat(response).hasStatus(HttpStatus.CONFLICT);
    }

    @Test
    void otherTraysStillAcceptCells() {
        // given
        load(sealedCell(), "TRAY-01", 7);
        start();

        // when
        var response = load(sealedCell(), "TRAY-02", 8);

        // then
        assertThat(response).hasStatusOk();
    }

    @Test
    void concurrentLoadIsEitherCountedAtStartOrRejected() throws Exception {
        // given
        load(sealedCell(), "TRAY-01", 1);
        var other = sealedCell();
        var barrier = new CyclicBarrier(2);

        try (var executor = Executors.newFixedThreadPool(2)) {
            // when
            var loadRequest = executor.submit(() -> {
                barrier.await(5, TimeUnit.SECONDS);
                return load(other, "TRAY-01", 2);
            });
            var startRequest = executor.submit(() -> {
                barrier.await(5, TimeUnit.SECONDS);
                return start();
            });

            // then: 적재가 먼저 끝났으면 2개로 시작하고, 시작이 먼저면 적재가 거절된다.
            int loadStatus = loadRequest.get(10, TimeUnit.SECONDS).getResponse().getStatus();
            assertThat(loadStatus).isIn(200, 409);
            int expected = loadStatus == 200 ? 2 : 1;
            assertThat(startRequest.get(10, TimeUnit.SECONDS))
                    .hasStatusOk()
                    .bodyJson()
                    .extractingPath("$.cellCountAtStart")
                    .isEqualTo(expected);
            assertThat(jdbc.queryForObject(
                            "SELECT count(cell_id) FROM tray_slot WHERE tray_code = 'TRAY-01'", Integer.class))
                    .isEqualTo(expected);
        }
    }
}
