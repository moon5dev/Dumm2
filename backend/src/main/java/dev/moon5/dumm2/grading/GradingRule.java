package dev.moon5.dumm2.grading;

import jakarta.persistence.*;
import java.time.Instant;
import lombok.*;
import org.springframework.data.domain.Persistable;

/** 판정 기준의 한 버전. 등록한 뒤에는 바꾸지 않으므로 값을 바꾸는 메서드가 없다. */
@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
class GradingRule implements Persistable<Integer> {
    @Id
    private Integer version;

    @Embedded
    private Thresholds thresholds;

    private Instant createdAt;

    // 번호를 직접 정하는 엔티티라서 Spring Data가 새 행인지 판단하지 못한다. 기존 번호면 덮어쓰지 않고 INSERT가 실패해야 한다.
    @Transient
    @Getter(AccessLevel.NONE)
    private boolean stored;

    GradingRule(int version, Thresholds thresholds, Instant createdAt) {
        this.version = version;
        this.thresholds = thresholds.scaled();
        this.createdAt = createdAt;
    }

    @Override
    public Integer getId() {
        return version;
    }

    @Override
    public boolean isNew() {
        return !stored;
    }

    @PostLoad
    @PostPersist
    void markStored() {
        stored = true;
    }
}
