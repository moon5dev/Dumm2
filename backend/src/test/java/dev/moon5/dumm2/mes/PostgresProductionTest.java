package dev.moon5.dumm2.mes;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.matchingJsonPath;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.awaitility.Awaitility.await;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.github.tomakehurst.wiremock.WireMockServer;
import com.github.tomakehurst.wiremock.client.WireMock;
import java.nio.charset.StandardCharsets;
import java.sql.DriverManager;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.FlywayException;
import org.flywaydb.core.api.configuration.FluentConfiguration;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.PostgreSQLContainer;

@Tag("postgres")
@ActiveProfiles("postgres")
@SpringBootTest(properties = {"dumm2.erp.enabled=true", "dumm2.erp.poll-delay=100"})
@AutoConfigureMockMvc
@Import(PostgresProductionTest.Containers.class)
class PostgresProductionTest {
    private static final String ORDERS = "/api/mes/work-orders";
    private static final String ERP_ORDERS = "/api/erp/production-orders";
    private static final WireMockServer ERP = new WireMockServer(0);

    @TestConfiguration(proxyBeanMethods = false)
    static class Containers {
        @Bean
        @ServiceConnection
        PostgreSQLContainer<?> postgres() {
            return new PostgreSQLContainer<>("postgres:17-alpine");
        }
    }

    @Autowired
    PostgreSQLContainer<?> postgres;

    @Autowired
    MockMvc mvc;

    @Autowired
    ObjectMapper json;

    @Autowired
    JdbcClient db;

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry properties) {
        ERP.start();
        properties.add("dumm2.erp.base-url", ERP::baseUrl);
    }

    @AfterAll
    static void stopErp() {
        ERP.stop();
    }

    @Test
    void upgradesV1WithExistingData() throws Exception {
        var initial = migrations("upgrade_test").target("1").load();
        assertThat(initial.migrate().migrationsExecuted).isEqualTo(1);

        try (var connection = DriverManager.getConnection(
                        postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword());
                var sql = connection.createStatement()) {
            sql.executeUpdate("""
                    insert into upgrade_test.post(version, title, body, author, created_at)
                    values (0, 'V1 data', 'kept through migration', 'demo', current_timestamp)
                    """);
            var upgraded = migrations("upgrade_test").load();
            assertThat(upgraded.migrate().migrationsExecuted).isEqualTo(6);
            try (var rows = sql.executeQuery("select title from upgrade_test.post")) {
                assertThat(rows.next()).isTrue();
                assertThat(rows.getString(1)).isEqualTo("V1 data");
            }
        }
    }

    @Test
    void backfillsCharacteristicCodesAndRollsBackOnAnUnknownPointName() throws Exception {
        try (var connection = DriverManager.getConnection(
                        postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword());
                var sql = connection.createStatement()) {
            for (var schema : List.of("characteristic_known", "characteristic_unknown")) {
                migrations(schema).target("6").load().migrate();
                sql.execute("""
                        set search_path to %s;
                        insert into routing(id, code, revision) values (1, 'RT-FAN', 1);
                        insert into routing_step(id, routing_id, step_no, name, work_center)
                        values (1, 1, 30, 'PCB 체결', 'WC-ASM'), (2, 1, 40, '완성품 검사', 'WC-EOL');
                        insert into control_plan(id, item_code, item_name, revision, routing_id, status)
                        values (1, 'DM-100', '표준형 팬 모터', 1, 1, 'APPROVED');
                        insert into control_point(plan_id, step_id, name, lower_limit, upper_limit, unit, method)
                        values (1, 1, '체결 토크', 0.30, 0.45, 'N·m', '토크 렌치'),
                               (1, 2, '회전수', 2600, 3000, 'rpm', 'EOL 검사기');
                        reset search_path;
                        """.formatted(schema));
            }
            sql.execute("""
                    insert into characteristic_unknown.control_point(plan_id, step_id, name, lower_limit, upper_limit, unit, method)
                    values (1, 2, '소음', 0, 40, 'dB', '소음계')
                    """);

            assertThat(migrations("characteristic_known").load().migrate().migrationsExecuted)
                    .isEqualTo(1);
            try (var rows = sql.executeQuery(
                    "select characteristic from characteristic_known.control_point order by step_id")) {
                assertThat(rows.next()).isTrue();
                assertThat(rows.getString(1)).isEqualTo("TORQUE");
                assertThat(rows.next()).isTrue();
                assertThat(rows.getString(1)).isEqualTo("SPEED");
            }

            // PostgreSQL은 DDL도 트랜잭션 안에서 되돌린다. V7은 절반만 적용되지 않고 V6 상태로 남는다.
            var unknown = migrations("characteristic_unknown").load();
            assertThatThrownBy(unknown::migrate).isInstanceOf(FlywayException.class);
            assertThat(unknown.info().current().getVersion().getVersion()).isEqualTo("6");
            try (var columns = sql.executeQuery("""
                    select count(*) from information_schema.columns
                    where table_schema = 'characteristic_unknown' and table_name = 'control_point'
                      and column_name = 'characteristic'
                    """)) {
                assertThat(columns.next()).isTrue();
                assertThat(columns.getInt(1)).isZero();
            }
        }
    }

    @Test
    void receivesConcurrentErpOrdersOnceAndRejectsChangedPayload() throws Exception {
        var session = login();
        var csrf = csrf(session);
        var payload = """
                {"orderNumber":"ERP-CONCURRENT","itemCode":"DM-200","quantity":75}
                """;
        var start = new CountDownLatch(1);
        var pool = Executors.newFixedThreadPool(2);
        try {
            var first = pool.submit(() -> {
                start.await();
                return receiveOrder(session, csrf, payload);
            });
            var second = pool.submit(() -> {
                start.await();
                return receiveOrder(session, csrf, payload);
            });
            start.countDown();
            var firstReceipt = first.get(8, TimeUnit.SECONDS);
            var secondReceipt = second.get(8, TimeUnit.SECONDS);
            assertThat(List.of(firstReceipt.getStatus(), secondReceipt.getStatus()))
                    .containsExactlyInAnyOrder(201, 200);
            assertThat(firstReceipt.getContentAsString()).isEqualTo(secondReceipt.getContentAsString());
        } finally {
            pool.shutdownNow();
        }
        assertThat(db.sql("select count(*) from work_order where erp_order_number = 'ERP-CONCURRENT'")
                        .query(Long.class)
                        .single())
                .isEqualTo(1);
        assertThat(receiveOrder(session, csrf, payload.replace("75", "76")).getStatus())
                .isEqualTo(409);
        assertThat(receiveOrder(session, csrf, payload.replace("DM-200", "DM-100"))
                        .getStatus())
                .isEqualTo(409);
        assertThat(receiveOrder(session, csrf, payload.replace("75", "75.5")).getStatus())
                .isEqualTo(400);
        // 작업지시는 ERP 오더 접수로만 열린다. MES에는 지시를 직접 만드는 경로가 없다.
        mvc.perform(post(ORDERS)
                        .session(session)
                        .header("X-CSRF-TOKEN", csrf)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isNotFound());
    }

    @Test
    void preservesPinnedSpecAndRetriesSameEventAfterTimeoutAndHttpFailure() throws Exception {
        ERP.stubFor(WireMock.post(urlEqualTo("/production-results"))
                .inScenario("outage")
                .whenScenarioStateIs("Started")
                .willSetStateTo("Unavailable")
                .willReturn(aResponse().withStatus(202).withFixedDelay(3500)));
        ERP.stubFor(WireMock.post(urlEqualTo("/production-results"))
                .inScenario("outage")
                .whenScenarioStateIs("Unavailable")
                .willReturn(aResponse().withStatus(503)));
        var session = login();
        var csrf = csrf(session);
        long draft = db.sql("select id from control_plan where item_code = 'DM-100' and revision = 2")
                .query(Long.class)
                .single();

        var erpOrder = """
                {"orderNumber":"ERP-PINNED","itemCode":"DM-100","quantity":100}
                """;
        assertThat(receiveOrder(session, csrf, erpOrder.replace("DM-100", "UNKNOWN"))
                        .getStatus())
                .isEqualTo(409);
        var receipt = receiveOrder(session, csrf, erpOrder);
        assertThat(receipt.getStatus()).isEqualTo(201);
        var order = json.readTree(receipt.getContentAsString());
        assertThat(order.path("planRevision").asInt()).isEqualTo(1);
        var orderId = UUID.fromString(order.path("id").asText());
        assertThat(receipt.getHeader("Location")).isEqualTo(ORDERS + "/" + orderId);

        db.sql("update control_plan set status = 'APPROVED' where id = :id")
                .param("id", draft)
                .update();
        var completion = ORDERS + "/" + orderId + "/completion";
        var requestId = UUID.randomUUID();
        var payload = "{\"requestId\":\"" + requestId + "\",\"torque\":0.32}";
        var start = new CountDownLatch(1);
        var pool = Executors.newFixedThreadPool(2);
        try {
            var replay = receiveOrder(session, csrf, erpOrder);
            assertThat(replay.getStatus()).isEqualTo(200);
            assertThat(replay.getContentAsString()).isEqualTo(receipt.getContentAsString());
            var nextOrder = receiveOrder(session, csrf, erpOrder.replace("ERP-PINNED", "ERP-NEW-REVISION"));
            assertThat(nextOrder.getStatus()).isEqualTo(201);
            assertThat(json.readTree(nextOrder.getContentAsString())
                            .path("planRevision")
                            .asInt())
                    .isEqualTo(2);
            var first = pool.submit(() -> complete(start, completion, session, csrf, payload));
            var second = pool.submit(() -> complete(start, completion, session, csrf, payload));
            start.countDown();
            assertThat(first.get(8, TimeUnit.SECONDS)).isEqualTo(second.get(8, TimeUnit.SECONDS));
        } finally {
            pool.shutdownNow();
            db.sql("update control_plan set status = 'DRAFT' where id = :id")
                    .param("id", draft)
                    .update();
        }
        mvc.perform(post(completion)
                        .session(session)
                        .header("X-CSRF-TOKEN", csrf)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload.replace("0.32", "0.40")))
                .andExpect(status().isConflict());

        var eventId = db.sql("select id from erp_outbox where work_order_id = :id")
                .param("id", orderId)
                .query(UUID.class)
                .single();
        await().atMost(Duration.ofSeconds(15))
                .untilAsserted(() -> assertThat(deliveryStatus(eventId)).isEqualTo("FAILED"));
        mvc.perform(get(ORDERS + "/" + orderId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.order.planRevision").value(1))
                .andExpect(jsonPath("$.order.erpOrderNumber").value("ERP-PINNED"))
                .andExpect(jsonPath("$.result.goodQuantity").value(100))
                .andExpect(jsonPath("$.erp.attempts").value(3))
                .andExpect(jsonPath("$.erpPublishing").value(true));
        ERP.verify(
                3,
                postRequestedFor(urlEqualTo("/production-results"))
                        .withHeader("Idempotency-Key", equalTo(eventId.toString())));

        ERP.resetMappings();
        ERP.stubFor(WireMock.post(urlEqualTo("/production-results"))
                .willReturn(aResponse().withStatus(202)));
        mvc.perform(post(ORDERS + "/" + orderId + "/erp-retry").session(session).header("X-CSRF-TOKEN", csrf))
                .andExpect(status().isNoContent());
        await().atMost(Duration.ofSeconds(6))
                .untilAsserted(() -> assertThat(deliveryStatus(eventId)).isEqualTo("SENT"));
        ERP.verify(
                4,
                postRequestedFor(urlEqualTo("/production-results"))
                        .withHeader("Idempotency-Key", equalTo(eventId.toString()))
                        .withRequestBody(matchingJsonPath("$.erpOrderNumber", equalTo("ERP-PINNED"))));
        mvc.perform(get("/api/mes/production-results").param("itemCode", "DM-100"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1));

        var completedAt = db.sql("select completed_at from production_result where work_order_id = :id")
                .param("id", orderId)
                .query(OffsetDateTime.class)
                .single();
        var reportDay = completedAt
                .atZoneSameInstant(ZoneId.of("Asia/Seoul"))
                .toLocalDate()
                .toString();
        mvc.perform(get(ORDERS + "/page")
                        .param("itemCode", "DM-100")
                        .param("erp", "SENT")
                        .param("sort", "COMPLETED_AT")
                        .param("direction", "ASC"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].id").value(orderId.toString()))
                .andExpect(jsonPath("$.items[0].completedAt").exists())
                .andExpect(jsonPath("$.hasMore").value(false));
        var report = "/api/mes/reports/daily-production";
        mvc.perform(get(report).param("date", reportDay).param("itemCode", "DM-100"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totals.goodQuantity").value(100))
                .andExpect(jsonPath("$.totals.erpPendingOrders").value(0));
        mvc.perform(get(report + "/orders")
                        .param("date", reportDay)
                        .param("itemCode", "DM-100")
                        .param("sort", "GOOD_QUANTITY"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].workOrderId").value(orderId.toString()))
                .andExpect(jsonPath("$.items[0].erpStatus").value("SENT"));
    }

    @Test
    void storesAndReadsBoardAttachmentOnPostgres() throws Exception {
        var session = login();
        var csrf = csrf(session);
        var bytes = "PostgreSQL 파일".getBytes(StandardCharsets.UTF_8);
        var file = new MockMultipartFile("files", "실적.txt", "text/plain", bytes);
        var location = mvc.perform(multipart("/api/board/posts")
                        .file(file)
                        .session(session)
                        .param("title", "PG attachment")
                        .param("body", "sample")
                        .header("X-CSRF-TOKEN", csrf))
                .andExpect(status().isCreated())
                .andReturn()
                .getResponse()
                .getHeader("Location");
        var detail = mvc.perform(get(location))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();
        long attachmentId = json.readTree(detail).at("/attachments/0/id").asLong();
        mvc.perform(get(location + "/attachments/" + attachmentId))
                .andExpect(status().isOk())
                .andExpect(content().bytes(bytes));
        mvc.perform(delete(location).session(session).header("X-CSRF-TOKEN", csrf))
                .andExpect(status().isNoContent());
    }

    private String complete(CountDownLatch start, String url, MockHttpSession session, String csrf, String payload)
            throws Exception {
        start.await();
        return mvc.perform(post(url)
                        .session(session)
                        .header("X-CSRF-TOKEN", csrf)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.goodQuantity").value(100))
                .andReturn()
                .getResponse()
                .getContentAsString();
    }

    private MockHttpServletResponse receiveOrder(MockHttpSession session, String csrf, String payload)
            throws Exception {
        return mvc.perform(post(ERP_ORDERS)
                        .session(session)
                        .header("X-CSRF-TOKEN", csrf)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andReturn()
                .getResponse();
    }

    private String deliveryStatus(UUID eventId) {
        return db.sql("select status from erp_outbox where id = :id")
                .param("id", eventId)
                .query(String.class)
                .single();
    }

    private FluentConfiguration migrations(String schema) {
        return Flyway.configure()
                .dataSource(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword())
                .schemas(schema)
                .locations("classpath:db/migration", "classpath:db/vendor/postgresql");
    }

    private MockHttpSession login() throws Exception {
        var session = new MockHttpSession();
        mvc.perform(post("/api/login")
                        .session(session)
                        .header("X-CSRF-TOKEN", csrf(session))
                        .param("username", "demo")
                        .param("password", "test-fixture-password"))
                .andExpect(status().isNoContent());
        return session;
    }

    private String csrf(MockHttpSession session) throws Exception {
        var response = mvc.perform(get("/api/csrf").session(session))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();
        return json.readTree(response).path("token").asText();
    }
}
