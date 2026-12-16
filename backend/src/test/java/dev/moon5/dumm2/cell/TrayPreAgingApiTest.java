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
import java.util.concurrent.*;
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
    private static final Instant START = Instant.parse("2027-01-01T01:00:00Z");
    private static final Instant READY = START.plus(Duration.ofHours(24));
    private static final String PATH = "/api/trays/TRAY-01/pre-aging";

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
        when(clock.instant()).thenReturn(START);
        orders.receive(new ReceiveOrderRequest("PO-PRE", "D2-P60", 3, LocalDate.of(2027, 1, 31)));
        stackers.mount("STK-01", Stacker.Slot.CATHODE, "POS-A", 0);
        stackers.mount("STK-01", Stacker.Slot.ANODE, "NEG-A", 1);
        stackers.mount("STK-01", Stacker.Slot.SEPARATOR, "SEP-A", 2);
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

    @Test
    void rejectsUnknownOrEmptyTraysAndCompletionBeforeStart() {
        var missing = "/api/trays/MISSING/pre-aging";
        assertThat(mvc.get().uri(missing)).hasStatus(HttpStatus.NOT_FOUND);
        assertThat(mvc.put().uri(missing + "/start")).hasStatus(HttpStatus.NOT_FOUND);
        assertThat(mvc.put().uri(missing + "/complete")).hasStatus(HttpStatus.NOT_FOUND);
        assertThat(start()).hasStatus(HttpStatus.CONFLICT);
        assertThat(complete()).hasStatus(HttpStatus.CONFLICT);
        assertThat(current()).bodyJson().extractingPath("$.status").isEqualTo("NOT_STARTED");
    }

    @Test
    void completesExactlyAt24HoursAndKeepsOriginalTimesOnRetry() throws Exception {
        assertThat(load(sealedCell(), "TRAY-01", 7)).hasStatusOk();
        var first = start();
        var json = assertThat(first).hasStatusOk().bodyJson();
        json.extractingPath("$.cellCountAtStart").isEqualTo(1);
        json.extractingPath("$.status").isEqualTo("IN_PROGRESS");
        json.extractingPath("$.startedAt").isEqualTo(START.toString());
        json.extractingPath("$.readyAt").isEqualTo(READY.toString());

        when(clock.instant()).thenReturn(READY.minusNanos(1000));
        assertThat(start())
                .hasStatusOk()
                .bodyJson()
                .isStrictlyEqualTo(first.getResponse().getContentAsString());
        assertThat(complete()).hasStatus(HttpStatus.CONFLICT);
        assertThat(current()).bodyJson().extractingPath("$.completedAt").isNull();

        when(clock.instant()).thenReturn(READY);
        assertThat(current()).bodyJson().extractingPath("$.status").isEqualTo("READY_TO_COMPLETE");
        var done = complete();
        assertThat(done).hasStatusOk().bodyJson().extractingPath("$.status").isEqualTo("COMPLETED");
        assertThat(done).bodyJson().extractingPath("$.completedAt").isEqualTo(READY.toString());

        when(clock.instant()).thenReturn(READY.plusSeconds(60));
        var expected = done.getResponse().getContentAsString();
        assertThat(complete()).hasStatusOk().bodyJson().isStrictlyEqualTo(expected);
        assertThat(start()).hasStatusOk().bodyJson().isStrictlyEqualTo(expected);
        assertThat(current()).hasStatusOk().bodyJson().isStrictlyEqualTo(expected);
    }

    @Test
    void freezesOnlyStartedTrayAndStillAcceptsPlacementRetries() throws Exception {
        var original = sealedCell();
        var other = sealedCell();
        var first = load(original, "TRAY-01", 7);
        assertThat(first).hasStatusOk();
        assertThat(start()).hasStatusOk();
        assertThat(load(other, "TRAY-01", 8)).hasStatus(HttpStatus.CONFLICT);
        assertThat(load(original, "TRAY-01", 7))
                .hasStatusOk()
                .bodyJson()
                .isStrictlyEqualTo(first.getResponse().getContentAsString());

        when(clock.instant()).thenReturn(READY.plusSeconds(1));
        assertThat(complete()).hasStatusOk();
        assertThat(load(other, "TRAY-01", 8)).hasStatus(HttpStatus.CONFLICT);
        assertThat(load(other, "TRAY-02", 8)).hasStatusOk();
    }

    @Test
    void concurrentLoadIsEitherCountedAtStartOrRejected() throws Exception {
        assertThat(load(sealedCell(), "TRAY-01", 1)).hasStatusOk();
        var other = sealedCell();
        var barrier = new CyclicBarrier(2);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var loadRequest = executor.submit(() -> {
                barrier.await(5, TimeUnit.SECONDS);
                return load(other, "TRAY-01", 2);
            });
            var startRequest = executor.submit(() -> {
                barrier.await(5, TimeUnit.SECONDS);
                return start();
            });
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
