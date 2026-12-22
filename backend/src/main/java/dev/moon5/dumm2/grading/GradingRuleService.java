package dev.moon5.dumm2.grading;

import java.time.Clock;
import java.time.temporal.ChronoUnit;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
@RequiredArgsConstructor
class GradingRuleService {
    private final GradingRuleRepository rules;
    private final Clock clock;

    record RegisterResult(GradingRule rule, boolean created) {}

    @Transactional(readOnly = true)
    public GradingRule current() {
        return rules.findFirstByOrderByVersionDesc().orElseThrow(() -> new IllegalStateException("판정 기준이 없습니다."));
    }

    /**
     * 바탕으로 삼은 버전의 다음 번호로 새 기준을 저장한다. 같은 버전을 보고 두 명이 동시에 등록하면 기본 키가 하나만 남긴다.
     *
     * <p>생산오더 수신과 같은 이유로 트랜잭션으로 묶지 않는다. 저장이 실패하면 그 트랜잭션이 롤백된 뒤 먼저 등록된 기준을 다시 읽는다.
     */
    public RegisterResult register(int basedOnVersion, Thresholds thresholds) {
        if (!thresholds.aIsStricterThanB()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A 기준은 B 기준과 같거나 더 엄격해야 합니다.");
        }
        if (!rules.existsById(basedOnVersion)) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT, "판정 기준 v" + basedOnVersion + "이 없습니다. 현재 기준을 확인하고 다시 등록하세요.");
        }
        int next = basedOnVersion + 1;
        try {
            var saved = rules.saveAndFlush(
                    new GradingRule(next, thresholds, clock.instant().truncatedTo(ChronoUnit.MICROS)));
            return new RegisterResult(saved, true);
        } catch (DataIntegrityViolationException e) {
            var winner = rules.findById(next).orElseThrow(() -> e);
            if (!winner.getThresholds().sameAs(thresholds)) {
                throw new ResponseStatusException(
                        HttpStatus.CONFLICT, "판정 기준이 이미 v" + next + "로 바뀌었습니다. 현재 기준을 확인하고 다시 등록하세요.");
            }
            return new RegisterResult(winner, false);
        }
    }
}
