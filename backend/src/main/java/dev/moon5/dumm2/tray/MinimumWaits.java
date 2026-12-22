package dev.moon5.dumm2.tray;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 시간 인터락이 있는 공정의 최소 대기 시간. 시작할 때 이 값으로 완료 가능 시각을 계산해 저장하므로, 설정을 바꿔도 이미 시작한 트레이의 기한은 그대로다.
 */
@ConfigurationProperties("dumm2.minimum-wait")
public record MinimumWaits(Duration preAging, Duration aging) {}
