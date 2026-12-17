package dev.moon5.dumm2.cell;

import static org.assertj.core.api.Assertions.assertThat;

import dev.moon5.dumm2.TestcontainersConfiguration;
import dev.moon5.dumm2.order.ProductionOrderService;
import dev.moon5.dumm2.order.ReceiveOrderRequest;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

/** 적층을 마친 셀 하나로 시작해 포장, 실링, 트레이 적재, 이력 조회를 확인한다. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class CellProcessApiTest {
    /** BIGINT 최댓값. 형식은 맞지만 발급된 적 없는 셀이다. */
    static final String MISSING_CELL = "CELL-9223372036854775807";

    @Autowired
    MockMvcTester mvc;

    @Autowired
    ProductionOrderService orders;

    @Autowired
    StackerService stackers;

    @Autowired
    CellAssemblyService assembly;

    @Autowired
    CellRepository cells;

    @Autowired
    JdbcTemplate jdbc;

    String cellId;

    @BeforeEach
    void stackCell() {
        orders.receive(new ReceiveOrderRequest("PO-PROCESS", "D2-P60", 2, LocalDate.of(2027, 1, 1)));
        stackers.mount(
                "STK-01",
                Stacker.Slot.CATHODE,
                "POS-A",
                stackers.currentStacker("STK-01").getRevision());
        stackers.mount(
                "STK-01",
                Stacker.Slot.ANODE,
                "NEG-A",
                stackers.currentStacker("STK-01").getRevision());
        stackers.mount(
                "STK-01",
                Stacker.Slot.SEPARATOR,
                "SEP-A",
                stackers.currentStacker("STK-01").getRevision());
        cellId = assemble();
    }

    String assemble() {
        return assembly.assemble(
                        new AssembleCellRequest("PO-PROCESS", "STK-01", UUID.randomUUID(), "POS-A", "NEG-A", "SEP-A"))
                .cell()
                .cellId();
    }

    @AfterEach
    void cleanCells() {
        jdbc.update("UPDATE tray_slot SET cell_id = NULL, loaded_at = NULL WHERE cell_id IS NOT NULL");
        cells.deleteAll();
    }

    MvcTestResult detail(String id) {
        return mvc.get().uri("/api/cells/{id}", id).exchange();
    }

    MvcTestResult history(String id) {
        return mvc.get().uri("/api/cells/{id}/history", id).exchange();
    }

    MvcTestResult packageCell(String id, String lot) {
        return mvc.put()
                .uri("/api/cells/{id}/packaging", id)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"pouchFilmLot\":\"" + lot + "\"}")
                .exchange();
    }

    MvcTestResult seal(String id, String lot) {
        return mvc.put()
                .uri("/api/cells/{id}/sealing", id)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"electrolyteLot\":\"" + lot + "\"}")
                .exchange();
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

    void finishAssembly(String id) {
        assertThat(packageCell(id, "FILM-A")).hasStatusOk();
        assertThat(seal(id, "EL-A")).hasStatusOk();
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

    @Nested
    class CellIds {
        /** CELL-0과 CELL-01은 발급하지 않는 형식이다. 마지막 값은 BIGINT 범위를 넘는다. */
        @ParameterizedTest
        @ValueSource(strings = {"CELL-0", "CELL-01", "cell-1", "CELL-9223372036854775808"})
        void rejectsMalformedCellIds(String id) {
            assertThat(detail(id)).hasStatus(HttpStatus.BAD_REQUEST);
            assertThat(history(id)).hasStatus(HttpStatus.BAD_REQUEST);
            assertThat(packageCell(id, "FILM-A")).hasStatus(HttpStatus.BAD_REQUEST);
        }

        @Test
        void rejectsCellsThatWereNeverIssued() {
            assertThat(history(MISSING_CELL)).hasStatus(HttpStatus.NOT_FOUND);
            assertThat(packageCell(MISSING_CELL, "FILM-A")).hasStatus(HttpStatus.NOT_FOUND);
            assertThat(load(MISSING_CELL, "TRAY-01", 1)).hasStatus(HttpStatus.NOT_FOUND);
        }
    }

    @Nested
    class Packaging {
        @Test
        void recordsTrimmedFilmLotAndKeepsStacking() {
            // given
            assertThat(detail(cellId)).bodyJson().extractingPath("$.packagedAt").isNull();

            // when
            var response = packageCell(cellId, " FILM-A ");

            // then
            assertThat(response).hasStatusOk();
            var json = assertThat(response).bodyJson();
            json.extractingPath("$.stacking.cellId").isEqualTo(cellId);
            json.extractingPath("$.stacking.cathodeLot").isEqualTo("POS-A");
            json.extractingPath("$.pouchFilmLot").isEqualTo("FILM-A");
            json.extractingPath("$.packagedAt").isNotNull();
        }

        @Test
        void retryWithSameLotReturnsTheFirstRecord() throws Exception {
            // given
            var first = packageCell(cellId, "FILM-A");

            // when
            var retry = packageCell(cellId, "FILM-A");

            // then
            assertThat(retry).hasStatusOk().bodyJson().isStrictlyEqualTo(body(first));
        }

        @Test
        void differentLotIsRejectedAndFirstRecordKept() throws Exception {
            // given
            var first = packageCell(cellId, "FILM-A");

            // when
            var response = packageCell(cellId, "FILM-B");

            // then
            assertThat(response).hasStatus(HttpStatus.CONFLICT);
            assertThat(detail(cellId)).hasStatusOk().bodyJson().isStrictlyEqualTo(body(first));
        }

        /** 61자는 LOT 컬럼 길이 60을 넘는다. */
        @ParameterizedTest
        @ValueSource(strings = {" ", "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA"})
        void rejectsBlankOrTooLongFilmLot(String lot) {
            // when
            var response = packageCell(cellId, lot);

            // then
            assertThat(response).hasStatus(HttpStatus.BAD_REQUEST);
            assertThat(detail(cellId)).bodyJson().extractingPath("$.packagedAt").isNull();
        }

        @Test
        void twoFilmLotsCompetingForOneCellLeaveOnePackagingResult() throws Exception {
            // when
            race(() -> packageCell(cellId, "FILM-A"), () -> packageCell(cellId, "FILM-B"));

            // then
            assertThat(history(cellId))
                    .bodyJson()
                    .extractingPath("$[*].processCode")
                    .asArray()
                    .containsExactly("STACKING", "PACKAGING");
            assertThat(jdbc.queryForObject("""
                    SELECT count(*) FROM packaging_result r JOIN cell_process_history h ON h.id = r.history_id
                    WHERE h.cell_id = ?
                    """, Integer.class, CellId.parse(cellId)))
                    .isOne();
        }
    }

    @Nested
    class Sealing {
        @Test
        void recordsTrimmedElectrolyteLotWithPackagingLot() {
            // given
            packageCell(cellId, "FILM-A");

            // when
            var response = seal(cellId, " EL-A ");

            // then
            assertThat(response).hasStatusOk();
            var json = assertThat(response).bodyJson();
            json.extractingPath("$.pouchFilmLot").isEqualTo("FILM-A");
            json.extractingPath("$.packagedAt").isNotNull();
            json.extractingPath("$.electrolyteLot").isEqualTo("EL-A");
            json.extractingPath("$.sealedAt").isNotNull();
        }

        @Test
        void cannotSealBeforePackaging() {
            // when
            var response = seal(cellId, "EL-A");

            // then
            assertThat(response).hasStatus(HttpStatus.CONFLICT);
            var json = assertThat(detail(cellId)).bodyJson();
            json.extractingPath("$.electrolyteLot").isNull();
            json.extractingPath("$.sealedAt").isNull();
        }

        @Test
        void rejectsBlankElectrolyteLot() {
            // given
            packageCell(cellId, "FILM-A");

            // when
            var response = seal(cellId, " ");

            // then
            assertThat(response).hasStatus(HttpStatus.BAD_REQUEST);
            var json = assertThat(detail(cellId)).bodyJson();
            json.extractingPath("$.electrolyteLot").isNull();
            json.extractingPath("$.sealedAt").isNull();
        }

        @Test
        void retryWithSameLotReturnsTheFirstRecord() throws Exception {
            // given
            packageCell(cellId, "FILM-A");
            var first = seal(cellId, "EL-A");

            // when
            var retry = seal(cellId, "EL-A");

            // then
            assertThat(retry).hasStatusOk().bodyJson().isStrictlyEqualTo(body(first));
        }

        @Test
        void differentLotIsRejectedAndFirstRecordKept() throws Exception {
            // given
            packageCell(cellId, "FILM-A");
            var first = seal(cellId, "EL-A");

            // when
            var response = seal(cellId, "EL-B");

            // then
            assertThat(response).hasStatus(HttpStatus.CONFLICT);
            assertThat(detail(cellId)).hasStatusOk().bodyJson().isStrictlyEqualTo(body(first));
        }

        @Test
        void packagingRetryAfterSealingChangesNothing() throws Exception {
            // given
            packageCell(cellId, "FILM-A");
            var sealed = seal(cellId, "EL-A");

            // when
            var retry = packageCell(cellId, "FILM-A");

            // then
            assertThat(retry).hasStatusOk();
            assertThat(detail(cellId)).hasStatusOk().bodyJson().isStrictlyEqualTo(body(sealed));
        }
    }

    @Nested
    class History {
        @Test
        void listsCompletedStepsInOrder() {
            // given
            finishAssembly(cellId);

            // when
            var response = history(cellId);

            // then
            var json = assertThat(response).hasStatusOk().bodyJson();
            json.extractingPath("$[*].processCode").asArray().containsExactly("STACKING", "PACKAGING", "SEALING");
            json.extractingPath("$[0].completedAt").isNotNull();
            json.extractingPath("$[1].completedAt").isNotNull();
            json.extractingPath("$[2].completedAt").isNotNull();
        }

        @Test
        void rejectedStepIsNotRecorded() {
            // given
            assertThat(seal(cellId, "EL-A")).hasStatus(HttpStatus.CONFLICT);

            // when
            var response = history(cellId);

            // then
            var json = assertThat(response).hasStatusOk().bodyJson();
            json.extractingPath("$").asArray().hasSize(1);
            json.extractingPath("$[0].processCode").isEqualTo("STACKING");
        }

        @Test
        void retriesAndConflictsDoNotChangeHistory() throws Exception {
            // given
            finishAssembly(cellId);
            var first = history(cellId);

            // when
            finishAssembly(cellId);
            assertThat(packageCell(cellId, "FILM-B")).hasStatus(HttpStatus.CONFLICT);

            // then
            assertThat(history(cellId)).bodyJson().isStrictlyEqualTo(body(first));
        }
    }

    @Nested
    class TrayLoading {
        @Test
        void loadsSealedCellIntoSlot() {
            // given
            finishAssembly(cellId);
            assertThat(detail(cellId)).bodyJson().extractingPath("$.traySlot").isNull();

            // when
            var response = load(cellId, "TRAY-01", 7);

            // then
            assertThat(response).hasStatusOk();
            var json = assertThat(response).bodyJson();
            json.extractingPath("$.trayCode").isEqualTo("TRAY-01");
            json.extractingPath("$.slotNo").isEqualTo(7);
            json.extractingPath("$.cellId").isEqualTo(cellId);
            json.extractingPath("$.loadedAt").isNotNull();
        }

        @Test
        void placementIsVisibleFromBothCellAndTray() {
            // given
            finishAssembly(cellId);

            // when
            load(cellId, "TRAY-01", 7);

            // then
            var location = assertThat(detail(cellId)).bodyJson();
            location.extractingPath("$.traySlot.trayCode").isEqualTo("TRAY-01");
            location.extractingPath("$.traySlot.slotNo").isEqualTo(7);
            var slots = assertThat(tray("TRAY-01")).hasStatusOk().bodyJson();
            slots.extractingPath("$").asArray().hasSize(24);
            slots.extractingPath("$[0].cellId").isNull();
            slots.extractingPath("$[6].cellId").isEqualTo(cellId);
            slots.extractingPath("$[23].slotNo").isEqualTo(24);
        }

        @Test
        void retryReturnsTheFirstPlacement() throws Exception {
            // given
            finishAssembly(cellId);
            var first = load(cellId, "TRAY-01", 7);

            // when
            var retry = load(cellId, "TRAY-01", 7);

            // then
            assertThat(retry).hasStatusOk().bodyJson().isStrictlyEqualTo(body(first));
        }

        @Test
        void loadedCellCannotMoveToAnotherSlot() {
            // given
            finishAssembly(cellId);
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
            packageCell(cellId, "FILM-A");

            // when
            var response = load(cellId, "TRAY-01", 1);

            // then
            assertThat(response).hasStatus(HttpStatus.CONFLICT);
            assertThat(detail(cellId)).bodyJson().extractingPath("$.traySlot").isNull();
        }

        /** 트레이는 1~24번 칸이다. */
        @ParameterizedTest
        @ValueSource(ints = {0, 25})
        void rejectsSlotOutsideTheTray(int slot) {
            // given
            finishAssembly(cellId);

            // when
            var response = load(cellId, "TRAY-01", slot);

            // then
            assertThat(response).hasStatus(HttpStatus.BAD_REQUEST);
            assertThat(detail(cellId)).bodyJson().extractingPath("$.traySlot").isNull();
        }

        @Test
        void rejectsUnknownTray() {
            // given
            finishAssembly(cellId);

            // when
            var response = load(cellId, "UNKNOWN", 1);

            // then
            assertThat(response).hasStatus(HttpStatus.NOT_FOUND);
            assertThat(tray("UNKNOWN")).hasStatus(HttpStatus.NOT_FOUND);
        }

        @Test
        void twoCellsCompetingForOneSlotLeaveOneOccupant() throws Exception {
            // given
            var other = assemble();
            finishAssembly(cellId);
            finishAssembly(other);

            // when
            race(() -> load(cellId, "TRAY-01", 24), () -> load(other, "TRAY-01", 24));

            // then
            var winner = jdbc.queryForObject(
                    "SELECT cell_id FROM tray_slot WHERE tray_code = 'TRAY-01' AND slot_no = 24", Long.class);
            assertThat(winner).isIn(CellId.parse(cellId), CellId.parse(other));
            assertThat(tray("TRAY-01"))
                    .bodyJson()
                    .extractingPath("$[23].cellId")
                    .isEqualTo(CellId.format(winner));
        }

        @Test
        void oneCellCompetingForTwoSlotsOccupiesOnlyOne() throws Exception {
            // given
            finishAssembly(cellId);

            // when
            race(() -> load(cellId, "TRAY-01", 1), () -> load(cellId, "TRAY-02", 1));

            // then
            assertThat(jdbc.queryForObject(
                            "SELECT count(*) FROM tray_slot WHERE cell_id = ?", Integer.class, CellId.parse(cellId)))
                    .isOne();
        }
    }
}
