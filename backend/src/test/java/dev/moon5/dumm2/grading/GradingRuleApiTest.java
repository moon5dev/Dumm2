package dev.moon5.dumm2.grading;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.context.jdbc.Sql.ExecutionPhase.AFTER_TEST_METHOD;

import dev.moon5.dumm2.TestcontainersConfiguration;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

/** 판정 기준 조회와 새 버전 등록. 마이그레이션이 넣은 v1에서 시작한다. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
@Sql("/sql/reset-tray-process.sql")
@Sql(scripts = "/sql/reset-tray-process.sql", executionPhase = AFTER_TEST_METHOD)
class GradingRuleApiTest {
    /** v1에서 용량 A 기준만 59.50 Ah로 낮춘 기준. */
    static final String LOWER_CAPACITY = thresholds("59.50", "59.00", "0.800", "1.000", "0.100", "0.200");

    @Autowired
    MockMvcTester mvc;

    @Autowired
    JdbcTemplate jdbc;

    static String thresholds(String capA, String capB, String acirA, String acirB, String kA, String kB) {
        return """
                {"capacityMinA":%s,"capacityMinB":%s,"acirMaxA":%s,"acirMaxB":%s,\
                "selfDischargeMaxA":%s,"selfDischargeMaxB":%s}""".formatted(capA, capB, acirA, acirB, kA, kB);
    }

    MvcTestResult register(int basedOnVersion, String thresholds) {
        return mvc.post()
                .uri("/api/grading-rules")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"basedOnVersion\":" + basedOnVersion + ",\"thresholds\":" + thresholds + "}")
                .exchange();
    }

    MvcTestResult current() {
        return mvc.get().uri("/api/grading-rules/current").exchange();
    }

    @Test
    void currentRuleStartsAtVersionOneFromTheFactorySettings() {
        var response = current();

        assertThat(response).hasStatusOk();
        assertThat(response).bodyJson().extractingPath("$.version").isEqualTo(1);
        assertThat(response)
                .bodyJson()
                .extractingPath("$.thresholds.capacityMinA")
                .isEqualTo(60.0);
        assertThat(response).bodyJson().extractingPath("$.thresholds.acirMaxB").isEqualTo(1.0);
        assertThat(response)
                .bodyJson()
                .extractingPath("$.thresholds.selfDischargeMaxA")
                .isEqualTo(0.1);
    }

    @Test
    void registersTheNextVersionAndMakesItCurrent() {
        // when
        var response = register(1, LOWER_CAPACITY);

        // then
        assertThat(response).hasStatus(HttpStatus.CREATED);
        assertThat(response).bodyJson().extractingPath("$.version").isEqualTo(2);
        assertThat(current()).bodyJson().extractingPath("$.version").isEqualTo(2);
        assertThat(current())
                .bodyJson()
                .extractingPath("$.thresholds.capacityMinA")
                .isEqualTo(59.5);
    }

    @Test
    void resendingTheSameRuleReturnsTheVersionItCreated() {
        // given
        assertThat(register(1, LOWER_CAPACITY)).hasStatus(HttpStatus.CREATED);

        // when: 응답을 못 받은 화면이 같은 요청을 다시 보낸다. 자릿수 표기만 다르다.
        var resent = register(1, thresholds("59.5", "59", "0.8", "1", "0.1", "0.2"));

        // then
        assertThat(resent).hasStatusOk();
        assertThat(resent).bodyJson().extractingPath("$.version").isEqualTo(2);
        assertThat(current()).bodyJson().extractingPath("$.version").isEqualTo(2);
    }

    @Test
    void ruleBasedOnAnOutdatedVersionIsRejected() {
        // given
        assertThat(register(1, LOWER_CAPACITY)).hasStatus(HttpStatus.CREATED);

        // when: 다른 담당자가 아직 v1을 보고 다른 값으로 등록한다.
        var stale = register(1, thresholds("60.00", "59.00", "0.750", "1.000", "0.100", "0.200"));

        // then
        assertThat(stale).hasStatus(HttpStatus.CONFLICT);
        assertThat(stale).bodyJson().extractingPath("$.detail").asString().contains("v2");
        assertThat(current())
                .bodyJson()
                .extractingPath("$.thresholds.capacityMinA")
                .isEqualTo(59.5);
    }

    @Test
    void rejectsARuleWhoseAIsLooserThanB() {
        var response = register(1, thresholds("58.00", "59.00", "0.800", "1.000", "0.100", "0.200"));

        assertThat(response).hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(response).bodyJson().extractingPath("$.detail").isEqualTo("A 기준은 B 기준과 같거나 더 엄격해야 합니다.");
        assertThat(current()).bodyJson().extractingPath("$.version").isEqualTo(1);
    }

    @Test
    void rejectsUnknownBaseVersionAndMalformedThresholds() {
        assertThat(register(5, LOWER_CAPACITY)).hasStatus(HttpStatus.CONFLICT);
        assertThat(register(0, LOWER_CAPACITY)).hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(register(1, thresholds("59.505", "59.00", "0.800", "1.000", "0.100", "0.200")))
                .hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(register(1, thresholds("59.50", "59.00", "0", "1.000", "0.100", "0.200")))
                .hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(register(1, thresholds("59.50", "59.00", "0.800", "1.000", "null", "0.200")))
                .hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(current()).bodyJson().extractingPath("$.version").isEqualTo(1);
    }

    @Test
    void twoRulesBasedOnTheSameVersionLeaveOne() throws Exception {
        // when
        var statuses = race(
                () -> register(1, LOWER_CAPACITY),
                () -> register(1, thresholds("60.00", "59.00", "0.750", "1.000", "0.100", "0.200")));

        // then
        assertThat(statuses).containsExactlyInAnyOrder(201, 409);
        assertThat(jdbc.queryForObject("SELECT max(version) FROM grading_rule", Integer.class))
                .isEqualTo(2);
    }

    /** 두 요청을 같은 순간에 출발시키고 응답 코드를 돌려준다. 어느 쪽이 이길지는 정하지 않는다. */
    static List<Integer> race(Callable<MvcTestResult> first, Callable<MvcTestResult> second) throws Exception {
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
            return List.of(a.get(10, TimeUnit.SECONDS), b.get(10, TimeUnit.SECONDS));
        }
    }
}
