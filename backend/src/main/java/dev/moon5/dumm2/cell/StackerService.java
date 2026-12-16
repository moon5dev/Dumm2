package dev.moon5.dumm2.cell;

import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
@RequiredArgsConstructor
class StackerService {
    private final StackerRepository stackers;

    @Transactional(readOnly = true)
    public List<Stacker> listStackers() {
        return stackers.findAll(Sort.by("code"));
    }

    @Transactional(readOnly = true)
    public Stacker currentStacker(String code) {
        return stackers.findById(code).orElseThrow(UnknownStackerException::new);
    }

    @Transactional
    public Stacker mount(String code, Stacker.Slot slot, String lot, long revision) {
        var stacker = stackers.lockByCode(code).orElseThrow(UnknownStackerException::new);
        // 장착 응답이 유실되면 재전송된 변경 번호는 이미 지난 번호일 수 있다.
        if (lot.equals(stacker.lotAt(slot))) {
            return stacker;
        }
        if (revision != stacker.getRevision()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "장착 상태가 변경됐습니다. 현재 LOT를 확인하고 다시 시도하세요.");
        }
        stacker.mount(slot, lot);
        return stacker;
    }
}
