package dev.moon5.dumm2;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
class HealthWhenDatabaseDownTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:19-alpine");

    @Autowired
    MockMvcTester mvc;

    @Test
    void healthIsDownWith503WhenPostgresStopsAfterStartup() {
        // 서버가 DB에 붙어 뜬 뒤에 DB가 죽는 상황을 만든다.
        postgres.stop();

        var response = mvc.get().uri("/actuator/health").exchange();

        assertThat(response).hasStatus(HttpStatus.SERVICE_UNAVAILABLE);
        assertThat(response).bodyJson().extractingPath("$.status").isEqualTo("DOWN");
        assertThat(response).bodyJson().extractingPath("$.components.db.status").isEqualTo("DOWN");
    }
}
