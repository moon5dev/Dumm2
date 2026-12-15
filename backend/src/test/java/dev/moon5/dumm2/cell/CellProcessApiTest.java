package dev.moon5.dumm2.cell;

import static org.assertj.core.api.Assertions.assertThat;

import dev.moon5.dumm2.TestcontainersConfiguration;
import dev.moon5.dumm2.order.ProductionOrderService;
import dev.moon5.dumm2.order.ReceiveOrderRequest;
import java.time.LocalDate;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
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
class CellProcessApiTest {
    @Autowired
    MockMvcTester mvc;

    @Autowired
    ProductionOrderService orders;

    @Autowired
    CellAssemblyService assembly;

    @Autowired
    CellRepository cells;

    String cellId;

    @BeforeEach
    void stackCell() {
        orders.receive(new ReceiveOrderRequest("PO-PROCESS", "D2-P60", 2, LocalDate.of(2027, 1, 1)));
        var revision = assembly.currentStacker("STK-01").getRevision();
        revision = assembly.mount("STK-01", Stacker.Slot.CATHODE, "POS-A", revision)
                .getRevision();
        revision =
                assembly.mount("STK-01", Stacker.Slot.ANODE, "NEG-A", revision).getRevision();
        assembly.mount("STK-01", Stacker.Slot.SEPARATOR, "SEP-A", revision);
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
}
