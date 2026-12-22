package dev.moon5.dumm2.grading;

import java.time.Instant;

record GradingRuleResponse(int version, Thresholds thresholds, Instant createdAt) {
    static GradingRuleResponse from(GradingRule rule) {
        return new GradingRuleResponse(rule.getVersion(), rule.getThresholds(), rule.getCreatedAt());
    }
}
