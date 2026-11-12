package dev.moon5.dumm2;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

import org.assertj.core.util.Throwables;
import org.junit.jupiter.api.Test;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;

class DatabaseStartupTest {

    @Test
    void waitsForPostgresThroughFlywayRetriesBeforeTouchingTheDatabase() {
        // Kubernetes는 DB와 앱을 동시에 띄운다. 마이그레이션 경로를 정하려고 먼저 DB에 접속하면
        // Flyway의 접속 재시도가 시작되기도 전에 앱이 죽어 CrashLoopBackOff가 된다.
        var startup = catchThrowable(() -> new SpringApplicationBuilder(Dumm2Application.class)
                .web(WebApplicationType.NONE)
                .run(
                        "--spring.profiles.active=postgres",
                        "--spring.datasource.url=jdbc:postgresql://127.0.0.1:1/dumm2",
                        "--spring.datasource.hikari.connection-timeout=250",
                        "--spring.flyway.connect-retries=1",
                        "--spring.flyway.connect-retries-interval=1s"));

        var trace = Throwables.getStackTrace(startup);
        assertThat(trace).contains("Unable to obtain connection from database");
        assertThat(trace).doesNotContain("Could not get Connection for extracting meta-data");
    }
}
