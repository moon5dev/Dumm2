package dev.moon5.dumm2.grading;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

interface GradingRuleRepository extends JpaRepository<GradingRule, Integer> {
    /** 현재 기준은 가장 높은 버전이다. */
    Optional<GradingRule> findFirstByOrderByVersionDesc();
}
