package dev.moon5.dumm2.grading;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;
import lombok.*;
import org.springframework.data.domain.Persistable;

/** 셀 한 개의 판정. 적용한 기준 버전과 측정값을 함께 남겨 같은 판정을 다시 계산할 수 있게 한다. */
@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
class CellGrading implements Persistable<Long> {
    @Id
    private Long cellId;

    private int ruleVersion;

    @Enumerated(EnumType.STRING)
    private Grade grade;

    private BigDecimal capacityAh;
    private BigDecimal acirMilliohm;
    private BigDecimal selfDischargeMvPerDay;
    private Instant gradedAt;

    // 기본 키가 셀 ID라서 Spring Data가 새 행인지 판단하지 못한다(GradingRule과 같은 이유).
    @Transient
    @Getter(AccessLevel.NONE)
    private boolean stored;

    CellGrading(long cellId, GradingRule rule, Measurement measurement, Instant gradedAt) {
        var scaled = measurement.scaled();
        this.cellId = cellId;
        this.ruleVersion = rule.getVersion();
        this.grade = rule.getThresholds().judge(scaled).grade();
        this.capacityAh = scaled.capacityAh();
        this.acirMilliohm = scaled.acirMilliohm();
        this.selfDischargeMvPerDay = scaled.selfDischargeMvPerDay();
        this.gradedAt = gradedAt;
    }

    Measurement measurement() {
        return new Measurement(capacityAh, acirMilliohm, selfDischargeMvPerDay);
    }

    @Override
    public Long getId() {
        return cellId;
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
