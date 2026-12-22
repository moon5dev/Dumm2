package dev.moon5.dumm2.grading;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;
import static org.springframework.test.context.jdbc.Sql.ExecutionPhase.AFTER_TEST_METHOD;

import dev.moon5.dumm2.TestcontainersConfiguration;
import dev.moon5.dumm2.cell.CellId;
import dev.moon5.dumm2.tray.TrayProcessFixture;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

/** 에이징을 마친 셀의 등급 판정. 기준은 v1(용량 A 60.00 Ah 이상, 내부저항 A 0.800 mΩ 이하, 자가방전 A 0.100 mV/일 이하)에서 시작한다. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
@Sql("/sql/reset-tray-process.sql")
@Sql(scripts = "/sql/reset-tray-process.sql", executionPhase = AFTER_TEST_METHOD)
class CellGradingApiTest {
    static final Instant PRE_AGING_START = Instant.parse("2027-01-01T01:00:00Z");
    static final Instant AGING_COMPLETED =
            PRE_AGING_START.plus(Duration.ofHours(34)).plus(Duration.ofDays(7));
    static final Instant GRADED_AT = AGING_COMPLETED.plus(Duration.ofHours(1));

    /** 세 항목 모두 A. */
    static final String GOOD = measured("60.20", "0.750", "0.080");

    /** 용량만 B(59.50 Ah). 용량 A 기준을 59.50 Ah로 낮추면 A가 된다. */
    static final String LOW_CAPACITY = measured("59.50", "0.750", "0.080");

    @Autowired
    MockMvcTester mvc;

    @Autowired
    ApplicationContext context;

    @Autowired
    JdbcTemplate jdbc;

    @MockitoBean
    Clock clock;

    TrayProcessFixture fixture;

    @BeforeEach
    void prepareFixture() {
        fixture = new TrayProcessFixture(context);
    }

    void now(Instant instant) {
        when(clock.instant()).thenReturn(instant);
    }

    /** 에이징을 마친 셀. 시계는 {@link #GRADED_AT}이다. */
    String agedCell(String trayCode) {
        var cellId = fixture.agedCell(trayCode, this::now, PRE_AGING_START);
        now(GRADED_AT);
        return cellId;
    }

    static String measured(String capacityAh, String acirMilliohm, String selfDischargeMvPerDay) {
        return "{\"capacityAh\":%s,\"acirMilliohm\":%s,\"selfDischargeMvPerDay\":%s}"
                .formatted(capacityAh, acirMilliohm, selfDischargeMvPerDay);
    }

    MvcTestResult grade(String cellId, String measurement) {
        return mvc.put()
                .uri("/api/cells/{id}/grading", cellId)
                .contentType(MediaType.APPLICATION_JSON)
                .content(measurement)
                .exchange();
    }

    MvcTestResult grading(String cellId) {
        return mvc.get().uri("/api/cells/{id}/grading", cellId).exchange();
    }

    @Test
    void gradesAnAgedCellWithTheCurrentRule() {
        // given
        var cellId = agedCell("TRAY-01");
        assertThat(grading(cellId)).hasStatus(HttpStatus.NOT_FOUND);

        // when
        var response = grade(cellId, GOOD);

        // then
        assertThat(response).hasStatus(HttpStatus.CREATED);
        assertThat(response).bodyJson().extractingPath("$.grade").isEqualTo("A");
        assertThat(response).bodyJson().extractingPath("$.ruleVersion").isEqualTo(1);
        assertThat(response).bodyJson().extractingPath("$.reasons").asArray().isEmpty();
        assertThat(response).bodyJson().extractingPath("$.gradedAt").isEqualTo(GRADED_AT.toString());
        assertThat(grading(cellId)).bodyJson().extractingPath("$.grade").isEqualTo("A");
    }

    @Test
    void worstItemDecidesTheGradeAndEachMissedItemIsExplained() {
        // given
        var cellId = agedCell("TRAY-01");

        // when: 자릿수를 덜 적어 보내도 DB 자릿수로 맞춰 저장한다.
        var response = grade(cellId, measured("59.5", "0.75", "0.25"));

        // then
        assertThat(response).hasStatus(HttpStatus.CREATED);
        assertThat(response).bodyJson().extractingPath("$.grade").isEqualTo("NG");
        assertThat(response)
                .bodyJson()
                .extractingPath("$.reasons")
                .asArray()
                .containsExactly("용량 59.50 Ah → B (A는 60.00 Ah 이상)", "자가방전 0.250 mV/일 → 불량 (B는 0.200 mV/일 이하)");
        assertThat(jdbc.queryForObject(
                        "SELECT grade FROM cell_grading WHERE cell_id = ?", String.class, CellId.parse(cellId)))
                .isEqualTo("NG");
    }

    @Test
    void pastGradingKeepsItsRuleAfterTheRuleChanges() {
        // given: v1에서 B로 판정한 셀
        var earlier = agedCell("TRAY-01");
        assertThat(grade(earlier, LOW_CAPACITY))
                .bodyJson()
                .extractingPath("$.grade")
                .isEqualTo("B");

        // when: 용량 A 기준을 59.50 Ah로 낮춘 v2를 등록한다.
        assertThat(mvc.post()
                        .uri("/api/grading-rules")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"basedOnVersion":1,"thresholds":{"capacityMinA":59.50,"capacityMinB":59.00,\
                                "acirMaxA":0.800,"acirMaxB":1.000,"selfDischargeMaxA":0.100,"selfDischargeMaxB":0.200}}"""))
                .hasStatus(HttpStatus.CREATED);
        var later = agedCell("TRAY-02");

        // then: 이전 셀은 v1과 B를 그대로 보여 주고, 같은 측정값의 새 셀은 v2로 A다.
        var past = grading(earlier);
        assertThat(past).bodyJson().extractingPath("$.grade").isEqualTo("B");
        assertThat(past).bodyJson().extractingPath("$.ruleVersion").isEqualTo(1);
        assertThat(past).bodyJson().extractingPath("$.reasons[0]").isEqualTo("용량 59.50 Ah → B (A는 60.00 Ah 이상)");
        var resent = grade(earlier, measured("59.5", "0.75", "0.08"));
        assertThat(resent).hasStatusOk();
        assertThat(resent).bodyJson().extractingPath("$.ruleVersion").isEqualTo(1);
        var next = grade(later, LOW_CAPACITY);
        assertThat(next).hasStatus(HttpStatus.CREATED);
        assertThat(next).bodyJson().extractingPath("$.grade").isEqualTo("A");
        assertThat(next).bodyJson().extractingPath("$.ruleVersion").isEqualTo(2);
    }

    @Test
    void differentMeasurementForAGradedCellIsRejected() {
        // given
        var cellId = agedCell("TRAY-01");
        assertThat(grade(cellId, GOOD)).hasStatus(HttpStatus.CREATED);

        // when
        var response = grade(cellId, LOW_CAPACITY);

        // then
        assertThat(response).hasStatus(HttpStatus.CONFLICT);
        assertThat(grading(cellId)).bodyJson().extractingPath("$.grade").isEqualTo("A");
    }

    @Test
    void cannotGradeBeforeAgingCompletes() {
        // given: 에이징을 시작만 했다. 완료 가능 시각도 지났지만 완료를 확정하지 않았다.
        var cellId = fixture.inAging("TRAY-01", this::now, PRE_AGING_START);
        now(GRADED_AT);

        // when
        var response = grade(cellId, GOOD);

        // then
        assertThat(response).hasStatus(HttpStatus.CONFLICT);
        assertThat(response).bodyJson().extractingPath("$.detail").isEqualTo("에이징을 완료한 트레이의 셀만 판정할 수 있습니다.");
        assertThat(grading(cellId)).hasStatus(HttpStatus.NOT_FOUND);
    }

    @Test
    void cannotGradeACellOutsideATray() {
        var cellId = fixture.sealedCell();

        var response = grade(cellId, GOOD);

        assertThat(response).hasStatus(HttpStatus.CONFLICT);
        assertThat(response).bodyJson().extractingPath("$.detail").isEqualTo("트레이에 담지 않은 셀입니다.");
    }

    @Test
    void rejectsMeasurementsOutOfRangeOrPrecision() {
        // given
        var cellId = agedCell("TRAY-01");

        // when, then
        assertThat(grade(cellId, measured("60.201", "0.750", "0.080"))).hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(grade(cellId, measured("60.20", "0", "0.080"))).hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(grade(cellId, measured("60.20", "0.750", "-0.001"))).hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(grade(cellId, measured("60.20", "0.750", "null"))).hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(grading(cellId)).hasStatus(HttpStatus.NOT_FOUND);
    }

    @Test
    void rejectsMalformedOrUnissuedCells() {
        now(GRADED_AT);

        assertThat(grade("CELL-0", GOOD)).hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(grading("CELL-0")).hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(grade("CELL-999999", GOOD)).hasStatus(HttpStatus.NOT_FOUND);
        assertThat(grading("CELL-999999")).hasStatus(HttpStatus.NOT_FOUND);
    }

    @Test
    void twoGradingsOfOneCellLeaveOne() throws Exception {
        // given
        var cellId = agedCell("TRAY-01");

        // when
        var statuses = GradingRuleApiTest.race(() -> grade(cellId, GOOD), () -> grade(cellId, LOW_CAPACITY));

        // then
        assertThat(statuses).containsExactlyInAnyOrder(201, 409);
        assertThat(jdbc.queryForObject(
                        "SELECT count(*) FROM cell_grading WHERE cell_id = ?", Integer.class, CellId.parse(cellId)))
                .isOne();
    }
}
