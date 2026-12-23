package dev.moon5.dumm2.cell;

import static org.assertj.core.api.Assertions.assertThat;

import dev.moon5.dumm2.TestcontainersConfiguration;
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
class StackerApiTest {
    @Autowired
    MockMvcTester mvc;

    /** {@code revision}은 작업자 화면이 마지막으로 본 장착 상태다. */
    MvcTestResult mount(String code, String slot, String lot, long revision) {
        return mvc.put()
                .uri("/api/stackers/{code}/materials/{slot}", code, slot)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"lot":"%s","revision":%d}
                        """.formatted(lot, revision))
                .exchange();
    }

    MvcTestResult current(String code) {
        return mvc.get().uri("/api/stackers/{code}", code).exchange();
    }

    @Test
    void listsStackersByCodeWithIndependentMaterialsAndRevisions() {
        // given
        mount("STK-02", "CATHODE", "POS-B", 0);
        mount("STK-01", "CATHODE", "POS-A", 0);
        mount("STK-01", "ANODE", "NEG-A", 1);
        mount("STK-01", "SEPARATOR", "SEP-A", 2);

        // when
        var result = mvc.get().uri("/api/stackers").exchange();

        // then
        assertThat(result).hasStatusOk();
        var states = assertThat(result).bodyJson();
        states.extractingPath("$[0].code").isEqualTo("STK-01");
        states.extractingPath("$[0].cathodeLot").isEqualTo("POS-A");
        states.extractingPath("$[0].anodeLot").isEqualTo("NEG-A");
        states.extractingPath("$[0].separatorLot").isEqualTo("SEP-A");
        states.extractingPath("$[0].revision").isEqualTo(3);
        states.extractingPath("$[1].code").isEqualTo("STK-02");
        states.extractingPath("$[1].cathodeLot").isEqualTo("POS-B");
        states.extractingPath("$[1].anodeLot").isNull();
        states.extractingPath("$[1].separatorLot").isNull();
        states.extractingPath("$[1].revision").isEqualTo(1);
    }

    @Test
    void replacingALotStoresTrimmedLotAndRaisesRevision() {
        // given
        mount("STK-01", "CATHODE", "POS-A", 0);

        // when
        var response = mount("STK-01", "CATHODE", " POS-B ", 1);

        // then
        assertThat(response).hasStatusOk();
        var json = assertThat(response).bodyJson();
        json.extractingPath("$.cathodeLot").isEqualTo("POS-B");
        json.extractingPath("$.revision").isEqualTo(2);
    }

    @Test
    void retryOfTheSameReplacementIsAccepted() {
        // given: 응답을 못 받은 작업자 화면은 여전히 리비전 1을 들고 있다.
        mount("STK-01", "CATHODE", "POS-A", 0);
        mount("STK-01", "CATHODE", "POS-B", 1);

        // when
        var retry = mount("STK-01", "CATHODE", "POS-B", 1);

        // then
        assertThat(retry).hasStatusOk();
        assertThat(retry).bodyJson().extractingPath("$.revision").isEqualTo(2);
    }

    @Test
    void staleReplacementIsRejected() {
        // given: 다른 작업자가 먼저 POS-B로 바꿨다.
        mount("STK-01", "CATHODE", "POS-A", 0);
        mount("STK-01", "CATHODE", "POS-B", 1);

        // when
        var response = mount("STK-01", "CATHODE", "POS-X", 1);

        // then
        assertThat(response).hasStatus(HttpStatus.CONFLICT);
        var state = assertThat(current("STK-01")).hasStatusOk().bodyJson();
        state.extractingPath("$.cathodeLot").isEqualTo("POS-B");
        state.extractingPath("$.revision").isEqualTo(2);
    }

    @Test
    void rejectsBlankLotWithoutChangingRevision() {
        // when
        var response = mount("STK-01", "SEPARATOR", " ", 0);

        // then
        assertThat(response).hasStatus(HttpStatus.BAD_REQUEST);
        var state = assertThat(current("STK-01")).bodyJson();
        state.extractingPath("$.separatorLot").isNull();
        state.extractingPath("$.revision").isEqualTo(0);
    }

    @Test
    void rejectsUnknownSlotWithoutChangingRevision() {
        // when
        var response = mount("STK-01", "ELECTROLYTE", "EL-1", 0);

        // then
        assertThat(response).hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(current("STK-01")).bodyJson().extractingPath("$.revision").isEqualTo(0);
    }

    @Test
    void rejectsUnknownStackerForLookupAndMount() {
        assertThat(current("UNKNOWN")).hasStatus(HttpStatus.NOT_FOUND);
        assertThat(mount("UNKNOWN", "CATHODE", "POS-X", 0)).hasStatus(HttpStatus.NOT_FOUND);
    }
}
