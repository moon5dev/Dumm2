package dev.moon5.dumm2.cell;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.context.properties.source.ConfigurationPropertySources;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.core.io.ClassPathResource;

/** 설정 파일만 읽어 바인딩한다. 오타로 데모 대기 시간이 기본값으로 돌아가는 것을 막는다. */
class MinimumWaitsTest {

    static MinimumWaits bind(String file) throws IOException {
        var sources = new YamlPropertySourceLoader().load(file, new ClassPathResource(file));
        return new Binder(ConfigurationPropertySources.from(sources))
                .bind("dumm2.minimum-wait", MinimumWaits.class)
                .get();
    }

    @Test
    void defaultWaitsFollowTheFactorySettings() throws IOException {
        assertThat(bind("application.yaml")).isEqualTo(new MinimumWaits(Duration.ofHours(24), Duration.ofDays(7)));
    }

    @Test
    void demoProfileShortensBothWaits() throws IOException {
        assertThat(bind("application-demo.yaml"))
                .isEqualTo(new MinimumWaits(Duration.ofMinutes(1), Duration.ofMinutes(2)));
    }
}
