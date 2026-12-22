package dev.moon5.dumm2.cell;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;
import static org.springframework.test.context.jdbc.Sql.ExecutionPhase.AFTER_TEST_METHOD;

import dev.moon5.dumm2.TestcontainersConfiguration;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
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
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

/** 프리에이징을 마친 트레이를 화성기 칸에 넣고 빼는 흐름. 기본 시각은 {@link #TRACK_IN}이다. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
@Sql("/sql/reset-tray-process.sql")
@Sql(scripts = "/sql/reset-tray-process.sql", executionPhase = AFTER_TEST_METHOD)
class TrayFormationApiTest {
    static final Instant PRE_AGING_START = Instant.parse("2027-01-01T01:00:00Z");
    static final Instant TRACK_IN = PRE_AGING_START.plus(Duration.ofHours(24));
    static final Instant TRACK_OUT = TRACK_IN.plus(Duration.ofHours(10));

    @Autowired
    MockMvcTester mvc;

    @Autowired
    ApplicationContext context;

    TrayProcessFixture fixture;

    @Autowired
    JdbcTemplate jdbc;

    @MockitoBean
    Clock clock;

    @BeforeEach
    void startAtPreAging() {
        fixture = new TrayProcessFixture(context);
        now(PRE_AGING_START);
    }

    void now(Instant instant) {
        when(clock.instant()).thenReturn(instant);
    }

    /** 프리에이징을 시작하고 24시간 뒤 완료한다. 시계는 {@link #TRACK_IN}에 멈춘다. */
    void preAged(String trayCode) {
        now(PRE_AGING_START);
        fixture.startPreAging(trayCode);
        now(TRACK_IN);
        fixture.completePreAging(trayCode);
    }

    MvcTestResult trackIn(String tray, String machine, int position) {
        return mvc.put()
                .uri("/api/trays/{tray}/formation/track-in", tray)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"machineCode":"%s","positionNo":%d}
                        """.formatted(machine, position))
                .exchange();
    }

    MvcTestResult trackOut(String tray) {
        return mvc.put().uri("/api/trays/{tray}/formation/track-out", tray).exchange();
    }

    MvcTestResult current(String tray) {
        return mvc.get().uri("/api/trays/{tray}/formation", tray).exchange();
    }

    MvcTestResult machines() {
        return mvc.get().uri("/api/formation-machines").exchange();
    }

    static String body(MvcTestResult result) throws Exception {
        return result.getResponse().getContentAsString();
    }

    // 투입

    @Test
    void tracksPreAgedTrayIntoPosition() {
        // given
        preAged("TRAY-01");

        // when
        var response = trackIn("TRAY-01", "FRM-02", 3);

        // then
        var json = assertThat(response).hasStatusOk().bodyJson();
        json.extractingPath("$.status").isEqualTo("IN_FORMATION");
        json.extractingPath("$.machineCode").isEqualTo("FRM-02");
        json.extractingPath("$.positionNo").isEqualTo(3);
        json.extractingPath("$.trackedInAt").isEqualTo(TRACK_IN.toString());
        json.extractingPath("$.trackedOutAt").isNull();
        var positions = assertThat(machines()).bodyJson();
        positions.extractingPath("$[1].code").isEqualTo("FRM-02");
        positions.extractingPath("$[1].positions[2].trayCode").isEqualTo("TRAY-01");
        positions.extractingPath("$[1].positions[3].trayCode").isNull();
    }

    @Test
    void trackInRetryReturnsTheFirstRecord() throws Exception {
        // given
        preAged("TRAY-01");
        var first = trackIn("TRAY-01", "FRM-01", 1);
        now(TRACK_IN.plusSeconds(30));

        // when
        var retry = trackIn("TRAY-01", "FRM-01", 1);

        // then
        assertThat(retry).hasStatusOk().bodyJson().isStrictlyEqualTo(body(first));
    }

    @Test
    void cannotTrackInBeforePreAgingCompletes() {
        // given
        fixture.startPreAging("TRAY-01");

        // when
        var response = trackIn("TRAY-01", "FRM-01", 1);

        // then
        assertThat(response).hasStatus(HttpStatus.CONFLICT);
        assertThat(current("TRAY-01")).bodyJson().extractingPath("$.status").isEqualTo("NOT_STARTED");
    }

    @Test
    void cannotTrackInToOccupiedPosition() {
        // given
        preAged("TRAY-01");
        preAged("TRAY-02");
        assertThat(trackIn("TRAY-01", "FRM-01", 5)).hasStatusOk();

        // when
        var response = trackIn("TRAY-02", "FRM-01", 5);

        // then
        assertThat(response).hasStatus(HttpStatus.CONFLICT);
        assertThat(current("TRAY-02")).bodyJson().extractingPath("$.status").isEqualTo("NOT_STARTED");
    }

    @Test
    void trackedInTrayCannotMoveToAnotherPosition() {
        // given
        preAged("TRAY-01");
        assertThat(trackIn("TRAY-01", "FRM-01", 5)).hasStatusOk();

        // when
        var response = trackIn("TRAY-01", "FRM-01", 6);

        // then
        assertThat(response).hasStatus(HttpStatus.CONFLICT);
        assertThat(current("TRAY-01")).bodyJson().extractingPath("$.positionNo").isEqualTo(5);
    }

    /** 화성기 한 대의 칸은 1~8번이다. */
    @ParameterizedTest
    @ValueSource(ints = {0, 9})
    void rejectsPositionOutsideTheMachine(int position) {
        // given
        preAged("TRAY-01");

        // when
        var response = trackIn("TRAY-01", "FRM-01", position);

        // then
        assertThat(response).hasStatus(HttpStatus.BAD_REQUEST);
    }

    @Test
    void unknownTrayOrMachineIsNotFound() {
        preAged("TRAY-01");

        assertThat(trackIn("TRAY-01", "FRM-99", 1)).hasStatus(HttpStatus.NOT_FOUND);
        assertThat(trackIn("MISSING", "FRM-01", 1)).hasStatus(HttpStatus.NOT_FOUND);
        assertThat(trackOut("MISSING")).hasStatus(HttpStatus.NOT_FOUND);
        assertThat(current("MISSING")).hasStatus(HttpStatus.NOT_FOUND);
    }

    // 반출

    @Test
    void trackOutFreesThePositionForTheNextTray() {
        // given
        preAged("TRAY-01");
        preAged("TRAY-02");
        assertThat(trackIn("TRAY-01", "FRM-01", 5)).hasStatusOk();
        now(TRACK_OUT);

        // when
        var response = trackOut("TRAY-01");

        // then
        var json = assertThat(response).hasStatusOk().bodyJson();
        json.extractingPath("$.status").isEqualTo("TRACKED_OUT");
        json.extractingPath("$.positionNo").isEqualTo(5);
        json.extractingPath("$.trackedOutAt").isEqualTo(TRACK_OUT.toString());
        assertThat(machines())
                .bodyJson()
                .extractingPath("$[0].positions[4].trayCode")
                .isNull();
        assertThat(trackIn("TRAY-02", "FRM-01", 5)).hasStatusOk();
    }

    @Test
    void trackOutRetryKeepsTheFirstTime() throws Exception {
        // given
        preAged("TRAY-01");
        assertThat(trackIn("TRAY-01", "FRM-01", 5)).hasStatusOk();
        now(TRACK_OUT);
        var first = trackOut("TRAY-01");
        now(TRACK_OUT.plusSeconds(60));

        // when
        var retry = trackOut("TRAY-01");

        // then
        assertThat(retry).hasStatusOk().bodyJson().isStrictlyEqualTo(body(first));
    }

    @Test
    void cannotTrackOutBeforeTrackIn() {
        // given
        preAged("TRAY-01");

        // when
        var response = trackOut("TRAY-01");

        // then
        assertThat(response).hasStatus(HttpStatus.CONFLICT);
    }

    // 동시 투입

    @Test
    void twoTraysCompetingForOnePositionLeaveOne() throws Exception {
        // given
        preAged("TRAY-01");
        preAged("TRAY-02");
        var start = new CyclicBarrier(2);
        try (var executor = Executors.newFixedThreadPool(2)) {
            // when
            var first = executor.submit(() -> {
                start.await(5, TimeUnit.SECONDS);
                return trackIn("TRAY-01", "FRM-03", 8).getResponse().getStatus();
            });
            var second = executor.submit(() -> {
                start.await(5, TimeUnit.SECONDS);
                return trackIn("TRAY-02", "FRM-03", 8).getResponse().getStatus();
            });

            // then
            assertThat(List.of(first.get(10, TimeUnit.SECONDS), second.get(10, TimeUnit.SECONDS)))
                    .containsExactlyInAnyOrder(200, 409);
        }
        assertThat(jdbc.queryForObject(
                        "SELECT count(*) FROM tray_formation WHERE machine_code = 'FRM-03' AND position_no = 8",
                        Integer.class))
                .isOne();
    }
}
