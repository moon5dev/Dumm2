package dev.moon5.dumm2.tray;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.context.jdbc.Sql.ExecutionPhase.AFTER_TEST_METHOD;

import dev.moon5.dumm2.TestcontainersConfiguration;
import dev.moon5.dumm2.cell.CellFixture;
import dev.moon5.dumm2.cell.CellId;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

/** 실링까지 마친 셀을 트레이 칸에 담는다. 셀이 어느 칸에 있는지도 트레이 쪽 API가 답한다. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
@Sql("/sql/reset-tray-process.sql")
@Sql(scripts = "/sql/reset-tray-process.sql", executionPhase = AFTER_TEST_METHOD)
class TrayLoadingApiTest {
    /** BIGINT 최댓값. 형식은 맞지만 발급된 적 없는 셀이다. */
    static final String MISSING_CELL = "CELL-9223372036854775807";

    @Autowired
    MockMvcTester mvc;

    @Autowired
    ApplicationContext context;

    @Autowired
    JdbcTemplate jdbc;

    CellFixture cells;

    @BeforeEach
    void prepareLine() {
        cells = new CellFixture(context, "PO-LOADING");
    }

    MvcTestResult load(String id, String tray, int slot) {
        return mvc.put()
                .uri("/api/trays/{tray}/slots/{slot}", tray, slot)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"cellId\":\"" + id + "\"}")
                .exchange();
    }

    MvcTestResult tray(String code) {
        return mvc.get().uri("/api/trays/{code}", code).exchange();
    }

    MvcTestResult slotOf(String id) {
        return mvc.get().uri("/api/cells/{id}/tray-slot", id).exchange();
    }

    static String body(MvcTestResult result) throws Exception {
        return result.getResponse().getContentAsString();
    }

    /** 두 요청을 같은 순간에 출발시킨다. 어느 쪽이 이길지는 정하지 않고 하나만 성공했는지 본다. */
    static void race(Callable<MvcTestResult> first, Callable<MvcTestResult> second) throws Exception {
        var start = new CyclicBarrier(2);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var a = executor.submit(() -> {
                start.await(5, TimeUnit.SECONDS);
                return first.call().getResponse().getStatus();
            });
            var b = executor.submit(() -> {
                start.await(5, TimeUnit.SECONDS);
                return second.call().getResponse().getStatus();
            });
            assertThat(List.of(a.get(10, TimeUnit.SECONDS), b.get(10, TimeUnit.SECONDS)))
                    .containsExactlyInAnyOrder(200, 409);
        }
    }

    @Test
    void loadsSealedCellIntoSlot() {
        // given
        var cellId = cells.sealedCell();
        assertThat(slotOf(cellId)).hasStatus(HttpStatus.NOT_FOUND);

        // when
        var response = load(cellId, "TRAY-01", 7);

        // then
        var json = assertThat(response).hasStatusOk().bodyJson();
        json.extractingPath("$.trayCode").isEqualTo("TRAY-01");
        json.extractingPath("$.slotNo").isEqualTo(7);
        json.extractingPath("$.cellId").isEqualTo(cellId);
        json.extractingPath("$.loadedAt").isNotNull();
    }

    @Test
    void placementIsVisibleFromBothCellAndTray() {
        // given
        var cellId = cells.sealedCell();

        // when
        load(cellId, "TRAY-01", 7);

        // then
        var location = assertThat(slotOf(cellId)).hasStatusOk().bodyJson();
        location.extractingPath("$.trayCode").isEqualTo("TRAY-01");
        location.extractingPath("$.slotNo").isEqualTo(7);
        var slots = assertThat(tray("TRAY-01")).hasStatusOk().bodyJson();
        slots.extractingPath("$").asArray().hasSize(24);
        slots.extractingPath("$[0].cellId").isNull();
        slots.extractingPath("$[6].cellId").isEqualTo(cellId);
        slots.extractingPath("$[23].slotNo").isEqualTo(24);
    }

    @Test
    void retryReturnsTheFirstPlacement() throws Exception {
        // given
        var cellId = cells.sealedCell();
        var first = load(cellId, "TRAY-01", 7);

        // when
        var retry = load(cellId, "TRAY-01", 7);

        // then
        assertThat(retry).hasStatusOk().bodyJson().isStrictlyEqualTo(body(first));
    }

    @Test
    void loadedCellCannotMoveToAnotherSlot() {
        // given
        var cellId = cells.sealedCell();
        load(cellId, "TRAY-01", 7);

        // when
        var response = load(cellId, "TRAY-02", 7);

        // then
        assertThat(response).hasStatus(HttpStatus.CONFLICT);
        assertThat(tray("TRAY-02")).bodyJson().extractingPath("$[6].cellId").isNull();
    }

    @Test
    void rejectsUnsealedCell() {
        // given: 포장만 했다.
        var cellId = cells.packagedCell();

        // when
        var response = load(cellId, "TRAY-01", 1);

        // then
        assertThat(response).hasStatus(HttpStatus.CONFLICT);
        assertThat(slotOf(cellId)).hasStatus(HttpStatus.NOT_FOUND);
    }

    @Test
    void rejectsMalformedOrUnissuedCells() {
        assertThat(load("CELL-0", "TRAY-01", 1)).hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(slotOf("CELL-0")).hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(load(MISSING_CELL, "TRAY-01", 1)).hasStatus(HttpStatus.NOT_FOUND);
    }

    /** 트레이는 1~24번 칸이다. */
    @ParameterizedTest
    @ValueSource(ints = {0, 25})
    void rejectsSlotOutsideTheTray(int slot) {
        // given
        var cellId = cells.sealedCell();

        // when
        var response = load(cellId, "TRAY-01", slot);

        // then
        assertThat(response).hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(slotOf(cellId)).hasStatus(HttpStatus.NOT_FOUND);
    }

    @Test
    void rejectsUnknownTray() {
        // given
        var cellId = cells.sealedCell();

        // when
        var response = load(cellId, "UNKNOWN", 1);

        // then
        assertThat(response).hasStatus(HttpStatus.NOT_FOUND);
        assertThat(tray("UNKNOWN")).hasStatus(HttpStatus.NOT_FOUND);
    }

    @Test
    void twoCellsCompetingForOneSlotLeaveOneOccupant() throws Exception {
        // given
        var cellId = cells.sealedCell();
        var other = cells.sealedCell();

        // when
        race(() -> load(cellId, "TRAY-01", 24), () -> load(other, "TRAY-01", 24));

        // then
        var winner = jdbc.queryForObject(
                "SELECT cell_id FROM tray_slot WHERE tray_code = 'TRAY-01' AND slot_no = 24", Long.class);
        assertThat(winner).isIn(CellId.parse(cellId), CellId.parse(other));
        assertThat(tray("TRAY-01")).bodyJson().extractingPath("$[23].cellId").isEqualTo(CellId.format(winner));
    }

    @Test
    void oneCellCompetingForTwoSlotsOccupiesOnlyOne() throws Exception {
        // given
        var cellId = cells.sealedCell();

        // when
        race(() -> load(cellId, "TRAY-01", 1), () -> load(cellId, "TRAY-02", 1));

        // then
        assertThat(jdbc.queryForObject(
                        "SELECT count(*) FROM tray_slot WHERE cell_id = ?", Integer.class, CellId.parse(cellId)))
                .isOne();
    }
}
