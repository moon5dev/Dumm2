package dev.moon5.dumm2.tray;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;
import static org.springframework.test.context.jdbc.Sql.ExecutionPhase.AFTER_TEST_METHOD;

import dev.moon5.dumm2.TestcontainersConfiguration;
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
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

/** 화성기에서 꺼낸 트레이의 168시간 에이징. 기본 시각은 {@link #START}다. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
@Sql("/sql/reset-tray-process.sql")
@Sql(scripts = "/sql/reset-tray-process.sql", executionPhase = AFTER_TEST_METHOD)
class TrayAgingApiTest {
    static final Instant PRE_AGING_START = Instant.parse("2027-01-01T01:00:00Z");
    static final Instant TRACK_IN = PRE_AGING_START.plus(Duration.ofHours(24));
    static final Instant START = TRACK_IN.plus(Duration.ofHours(10));
    static final Instant READY = START.plus(Duration.ofDays(7));
    static final String PATH = "/api/trays/TRAY-01/aging";

    @Autowired
    MockMvcTester mvc;

    @Autowired
    ApplicationContext context;

    TrayProcessFixture fixture;

    @MockitoBean
    Clock clock;

    @BeforeEach
    void prepareFixture() {
        fixture = new TrayProcessFixture(context);
    }

    void now(Instant instant) {
        when(clock.instant()).thenReturn(instant);
    }

    /** 프리에이징을 마치고 화성기 FRM-01 1번 칸에 넣은 상태. 시계는 {@link #TRACK_IN}이다. */
    void inFormation() {
        now(PRE_AGING_START);
        fixture.startPreAging("TRAY-01");
        now(TRACK_IN);
        fixture.completePreAging("TRAY-01");
        assertThat(mvc.put()
                        .uri("/api/trays/TRAY-01/formation/track-in")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"machineCode\":\"FRM-01\",\"positionNo\":1}"))
                .hasStatusOk();
    }

    /** 화성기에서 반출한 상태. 시계는 {@link #START}다. */
    void trackedOut() {
        inFormation();
        now(START);
        assertThat(mvc.put().uri("/api/trays/TRAY-01/formation/track-out")).hasStatusOk();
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
    void startRecordsReadyTime168HoursLater() {
        // given
        trackedOut();

        // when
        var response = start();

        // then
        var json = assertThat(response).hasStatusOk().bodyJson();
        json.extractingPath("$.status").isEqualTo("IN_PROGRESS");
        json.extractingPath("$.startedAt").isEqualTo(START.toString());
        json.extractingPath("$.readyAt").isEqualTo(READY.toString());
    }

    @Test
    void cannotStartWhileTrayIsInFormation() {
        // given
        inFormation();

        // when
        var response = start();

        // then
        assertThat(response).hasStatus(HttpStatus.CONFLICT);
        assertThat(current()).bodyJson().extractingPath("$.status").isEqualTo("NOT_STARTED");
    }

    @Test
    void cannotStartWithoutFormation() {
        // given
        now(PRE_AGING_START);
        fixture.startPreAging("TRAY-01");
        now(TRACK_IN);
        fixture.completePreAging("TRAY-01");

        // when
        var response = start();

        // then
        assertThat(response).hasStatus(HttpStatus.CONFLICT);
    }

    @Test
    void startRetryKeepsTheOriginalStartTime() throws Exception {
        // given
        trackedOut();
        var first = start();
        now(READY.minusNanos(1000));

        // when
        var retry = start();

        // then
        assertThat(retry).hasStatusOk().bodyJson().isStrictlyEqualTo(body(first));
    }

    @Test
    void unknownTrayIsNotFound() {
        var missing = "/api/trays/MISSING/aging";
        assertThat(mvc.get().uri(missing)).hasStatus(HttpStatus.NOT_FOUND);
        assertThat(mvc.put().uri(missing + "/start")).hasStatus(HttpStatus.NOT_FOUND);
        assertThat(mvc.put().uri(missing + "/complete")).hasStatus(HttpStatus.NOT_FOUND);
    }

    // 완료

    @Test
    void cannotCompleteBeforeStart() {
        // given
        trackedOut();

        // when
        var response = complete();

        // then
        assertThat(response).hasStatus(HttpStatus.CONFLICT);
    }

    @Test
    void cannotCompleteOneMicrosecondBefore168Hours() {
        // given
        trackedOut();
        start();
        now(READY.minusNanos(1000));

        // when
        var response = complete();

        // then
        assertThat(response).hasStatus(HttpStatus.CONFLICT);
        var json = assertThat(current()).bodyJson();
        json.extractingPath("$.status").isEqualTo("IN_PROGRESS");
        json.extractingPath("$.completedAt").isNull();
    }

    @Test
    void completesExactlyAt168Hours() {
        // given
        trackedOut();
        start();
        now(READY);
        assertThat(current()).bodyJson().extractingPath("$.status").isEqualTo("READY_TO_COMPLETE");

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
        trackedOut();
        start();
        now(READY);
        var done = complete();

        // when
        now(READY.plusSeconds(60));

        // then
        assertThat(complete()).hasStatusOk().bodyJson().isStrictlyEqualTo(body(done));
        assertThat(start()).hasStatusOk().bodyJson().isStrictlyEqualTo(body(done));
    }
}
