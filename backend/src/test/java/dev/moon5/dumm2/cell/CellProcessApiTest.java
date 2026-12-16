package dev.moon5.dumm2.cell;

import static org.assertj.core.api.Assertions.assertThat;

import dev.moon5.dumm2.TestcontainersConfiguration;
import dev.moon5.dumm2.order.ProductionOrderService;
import dev.moon5.dumm2.order.ReceiveOrderRequest;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.*;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class CellProcessApiTest {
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
        var revision = stackers.currentStacker("STK-01").getRevision();
        revision = stackers.mount("STK-01", Stacker.Slot.CATHODE, "POS-A", revision)
                .getRevision();
        revision =
                stackers.mount("STK-01", Stacker.Slot.ANODE, "NEG-A", revision).getRevision();
        stackers.mount("STK-01", Stacker.Slot.SEPARATOR, "SEP-A", revision);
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

    MvcTestResult packageCell(String id, String lot) {
        return mvc.put()
                .uri("/api/cells/{id}/packaging", id)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"pouchFilmLot\":\"" + lot + "\"}")
                .exchange();
    }

    MvcTestResult detail(String id) {
        return mvc.get().uri("/api/cells/{id}", id).exchange();
    }

    @Test
    void preservesStackingAndFirstPackagingOnRetryAndConflict() throws Exception {
        assertThat(detail(cellId)).bodyJson().extractingPath("$.packagedAt").isNull();
        var first = packageCell(cellId, " FILM-A ");
        assertThat(first).hasStatusOk();
        var json = assertThat(first).bodyJson();
        json.extractingPath("$.stacking.cellId").isEqualTo(cellId);
        json.extractingPath("$.stacking.cathodeLot").isEqualTo("POS-A");
        json.extractingPath("$.pouchFilmLot").isEqualTo("FILM-A");
        json.extractingPath("$.packagedAt").isNotNull();

        var expected = first.getResponse().getContentAsString();
        assertThat(packageCell(cellId, "FILM-A")).hasStatusOk().bodyJson().isStrictlyEqualTo(expected);
        assertThat(packageCell(cellId, "FILM-B")).hasStatus(HttpStatus.CONFLICT);
        assertThat(detail(cellId)).hasStatusOk().bodyJson().isStrictlyEqualTo(expected);
    }

    @Test
    void rejectsMalformedOrMissingCellsAndInvalidFilmLots() {
        assertThat(detail("CELL-01")).hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(packageCell("CELL-9223372036854775808", "FILM-A")).hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(packageCell("CELL-9223372036854775807", "FILM-A")).hasStatus(HttpStatus.NOT_FOUND);
        assertThat(packageCell(cellId, " ")).hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(packageCell(cellId, "A".repeat(61))).hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(detail(cellId)).bodyJson().extractingPath("$.packagedAt").isNull();
    }

    MvcTestResult seal(String id, String lot) {
        return mvc.put()
                .uri("/api/cells/{id}/sealing", id)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"electrolyteLot\":\"" + lot + "\"}")
                .exchange();
    }

    @Test
    void cannotSealBeforePackagingOrWithoutElectrolyte() {
        assertThat(seal(cellId, "EL-A")).hasStatus(HttpStatus.CONFLICT);
        assertThat(packageCell(cellId, "FILM-A")).hasStatusOk();
        assertThat(seal(cellId, " ")).hasStatus(HttpStatus.BAD_REQUEST);
        var json = assertThat(detail(cellId)).bodyJson();
        json.extractingPath("$.electrolyteLot").isNull();
        json.extractingPath("$.sealedAt").isNull();
    }

    @Test
    void sealingKeepsBothLotsAndFirstCompletionTimes() throws Exception {
        assertThat(packageCell(cellId, "FILM-A")).hasStatusOk();
        var first = seal(cellId, " EL-A ");
        assertThat(first).hasStatusOk();
        var json = assertThat(first).bodyJson();
        json.extractingPath("$.pouchFilmLot").isEqualTo("FILM-A");
        json.extractingPath("$.packagedAt").isNotNull();
        json.extractingPath("$.electrolyteLot").isEqualTo("EL-A");
        json.extractingPath("$.sealedAt").isNotNull();

        var expected = first.getResponse().getContentAsString();
        assertThat(seal(cellId, "EL-A")).hasStatusOk().bodyJson().isStrictlyEqualTo(expected);
        assertThat(seal(cellId, "EL-B")).hasStatus(HttpStatus.CONFLICT);
        assertThat(packageCell(cellId, "FILM-A")).hasStatusOk();
        assertThat(detail(cellId)).hasStatusOk().bodyJson().isStrictlyEqualTo(expected);
    }

    MvcTestResult history(String id) {
        return mvc.get().uri("/api/cells/{id}/history", id).exchange();
    }

    @Test
    void historyContainsOnlyCompletedStepsAndIgnoresRetries() throws Exception {
        assertThat(history("CELL-9223372036854775807")).hasStatus(HttpStatus.NOT_FOUND);
        assertThat(history("CELL-0")).hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(seal(cellId, "EL-A")).hasStatus(HttpStatus.CONFLICT);
        var initial = assertThat(history(cellId)).hasStatusOk().bodyJson();
        initial.extractingPath("$").asArray().hasSize(1);
        initial.extractingPath("$[0].processCode").isEqualTo("STACKING");
        initial.extractingPath("$[0].completedAt").isNotNull();

        finishAssembly(cellId);
        var first = history(cellId);
        var json = assertThat(first).hasStatusOk().bodyJson();
        json.extractingPath("$[*].processCode").asArray().containsExactly("STACKING", "PACKAGING", "SEALING");
        json.extractingPath("$[1].completedAt").isNotNull();
        json.extractingPath("$[2].completedAt").isNotNull();

        finishAssembly(cellId);
        assertThat(packageCell(cellId, "FILM-B")).hasStatus(HttpStatus.CONFLICT);
        assertThat(history(cellId))
                .bodyJson()
                .isStrictlyEqualTo(first.getResponse().getContentAsString());
    }

    @Test
    void twoFilmLotsCompetingForOneCellLeaveOnePackagingResult() throws Exception {
        race(() -> packageCell(cellId, "FILM-A"), () -> packageCell(cellId, "FILM-B"));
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

    @Test
    void looksUpTheSamePlacementByCellAndTrayEvenAfterRetry() throws Exception {
        finishAssembly(cellId);
        assertThat(detail(cellId)).bodyJson().extractingPath("$.traySlot").isNull();
        var first = load(cellId, "TRAY-01", 7);
        assertThat(first).hasStatusOk();
        var json = assertThat(first).bodyJson();
        json.extractingPath("$.trayCode").isEqualTo("TRAY-01");
        json.extractingPath("$.slotNo").isEqualTo(7);
        json.extractingPath("$.cellId").isEqualTo(cellId);
        json.extractingPath("$.loadedAt").isNotNull();
        var expected = first.getResponse().getContentAsString();
        assertThat(load(cellId, "TRAY-01", 7)).hasStatusOk().bodyJson().isStrictlyEqualTo(expected);
        assertThat(load(cellId, "TRAY-02", 7)).hasStatus(HttpStatus.CONFLICT);
        var location = assertThat(detail(cellId)).bodyJson();
        location.extractingPath("$.traySlot.trayCode").isEqualTo("TRAY-01");
        location.extractingPath("$.traySlot.slotNo").isEqualTo(7);
        var slots = assertThat(tray("TRAY-01")).hasStatusOk().bodyJson();
        slots.extractingPath("$").asArray().hasSize(24);
        slots.extractingPath("$[0].cellId").isNull();
        slots.extractingPath("$[6].cellId").isEqualTo(cellId);
        slots.extractingPath("$[23].slotNo").isEqualTo(24);
        assertThat(tray("TRAY-02")).bodyJson().extractingPath("$[6].cellId").isNull();
    }

    @Test
    void rejectsUnsealedCellsAndInvalidDestinations() {
        assertThat(packageCell(cellId, "FILM-A")).hasStatusOk();
        assertThat(load(cellId, "TRAY-01", 1)).hasStatus(HttpStatus.CONFLICT);
        assertThat(seal(cellId, "EL-A")).hasStatusOk();
        assertThat(load(cellId, "TRAY-01", 0)).hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(load(cellId, "TRAY-01", 25)).hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(load(cellId, "UNKNOWN", 1)).hasStatus(HttpStatus.NOT_FOUND);
        assertThat(tray("UNKNOWN")).hasStatus(HttpStatus.NOT_FOUND);
        assertThat(load("CELL-9223372036854775807", "TRAY-01", 1)).hasStatus(HttpStatus.NOT_FOUND);
        assertThat(detail(cellId)).bodyJson().extractingPath("$.traySlot").isNull();
    }

    @Test
    void twoCellsCompetingForOneSlotLeaveOneOccupant() throws Exception {
        var other = assemble();
        finishAssembly(cellId);
        finishAssembly(other);
        race(() -> load(cellId, "TRAY-01", 24), () -> load(other, "TRAY-01", 24));
        var winner = jdbc.queryForObject(
                "SELECT cell_id FROM tray_slot WHERE tray_code = 'TRAY-01' AND slot_no = 24", Long.class);
        assertThat(winner).isIn(CellId.parse(cellId), CellId.parse(other));
        assertThat(tray("TRAY-01")).bodyJson().extractingPath("$[23].cellId").isEqualTo(CellId.format(winner));
    }

    @Test
    void oneCellCompetingForTwoSlotsOccupiesOnlyOne() throws Exception {
        finishAssembly(cellId);
        race(() -> load(cellId, "TRAY-01", 1), () -> load(cellId, "TRAY-02", 1));
        assertThat(jdbc.queryForObject(
                        "SELECT count(*) FROM tray_slot WHERE cell_id = ?", Integer.class, CellId.parse(cellId)))
                .isOne();
    }

    void race(Callable<MvcTestResult> first, Callable<MvcTestResult> second) throws Exception {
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
}
