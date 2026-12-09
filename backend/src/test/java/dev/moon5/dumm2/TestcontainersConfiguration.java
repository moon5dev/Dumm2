package dev.moon5.dumm2;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * 업무 테스트가 함께 쓰는 PostgreSQL 컨테이너. 이 설정을 @Import한 테스트 클래스들은 스프링 컨텍스트와 컨테이너를 하나 공유한다.
 *
 * <p>DB를 일부러 멈추는 HealthWhenDatabaseDownTest는 공유하면 안 되므로 자기 컨테이너를 따로 띄운다.
 */
@TestConfiguration(proxyBeanMethods = false)
public class TestcontainersConfiguration {

    @Bean
    @ServiceConnection
    PostgreSQLContainer postgres() {
        return new PostgreSQLContainer("postgres:19-alpine");
    }
}
