package dev.moon5.dumm2.cell;

import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/**
 * 셀 다음 공정(트레이 적재)이 셀 패키지에 요청하는 창구. 셀 기록을 바꾸는 메서드는 밖에 공개하지 않는다.
 *
 * <p>잠금은 호출한 쪽 트랜잭션이 끝날 때까지 유지된다. 트랜잭션 없이 부르면 잠금이 바로 풀리므로 막는다.
 */
@Component
@RequiredArgsConstructor
public class SealedCells {
    private final CellRepository cells;

    /** 셀 행을 잠그고 실링까지 마쳤는지 확인한 뒤 셀 번호를 돌려준다. */
    @Transactional(propagation = Propagation.MANDATORY)
    public long lock(String cellId) {
        var cell = cells.lockById(CellId.parse(cellId))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "셀을 찾을 수 없습니다."));
        if (cell.sealing().isEmpty()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "주액·1차 실링 실적을 먼저 등록하세요.");
        }
        return cell.getId();
    }
}
