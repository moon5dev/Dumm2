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

    MvcTestResult mount(String code, String slot, String lot, long revision) {
        return mvc.put()
                .uri("/api/stackers/{code}/materials", code)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"slot":"%s","lot":"%s","revision":%d}
                        """.formatted(slot, lot, revision))
                .exchange();
    }

    @Test
    void listsStackersByCodeWithIndependentMaterialsAndRevisions() {
        assertThat(mount("STK-02", "CATHODE", "POS-B", 0)).hasStatusOk();
        assertThat(mount("STK-01", "CATHODE", "POS-A", 0)).hasStatusOk();
        assertThat(mount("STK-01", "ANODE", "NEG-A", 1)).hasStatusOk();
        assertThat(mount("STK-01", "SEPARATOR", "SEP-A", 2)).hasStatusOk();

        var result = mvc.get().uri("/api/stackers").exchange();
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
    void acceptsRepeatOfSameLotButRejectsStaleReplacement() {
        assertThat(mount("STK-01", "CATHODE", "POS-A", 0)).hasStatusOk();
        assertThat(mount("STK-01", "CATHODE", " POS-B ", 1)).hasStatusOk();
        var retry = mount("STK-01", "CATHODE", "POS-B", 1);
        assertThat(retry).hasStatusOk();
        assertThat(retry).bodyJson().extractingPath("$.revision").isEqualTo(2);
        assertThat(mount("STK-01", "CATHODE", "POS-X", 1)).hasStatus(HttpStatus.CONFLICT);

        var current = mvc.get().uri("/api/stackers/STK-01").exchange();
        assertThat(current).hasStatusOk();
        assertThat(current).bodyJson().extractingPath("$.cathodeLot").isEqualTo("POS-B");
        assertThat(current).bodyJson().extractingPath("$.revision").isEqualTo(2);
    }

    @Test
    void rejectsBlankLotWithoutChangingRevision() {
        assertThat(mount("STK-01", "SEPARATOR", " ", 0)).hasStatus(HttpStatus.BAD_REQUEST);
        var current = mvc.get().uri("/api/stackers/STK-01").exchange();
        assertThat(current).bodyJson().extractingPath("$.separatorLot").isNull();
        assertThat(current).bodyJson().extractingPath("$.revision").isEqualTo(0);
    }

    @Test
    void rejectsUnknownStackerForLookupAndMount() {
        assertThat(mvc.get().uri("/api/stackers/UNKNOWN")).hasStatus(HttpStatus.NOT_FOUND);
        assertThat(mount("UNKNOWN", "CATHODE", "POS-X", 0)).hasStatus(HttpStatus.NOT_FOUND);
    }
}
