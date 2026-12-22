package dev.moon5.dumm2.tray;

import dev.moon5.dumm2.cell.SealedCells;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/**
 * 등급 판정이 트레이 패키지에 요청하는 창구. 셀을 잠그고 그 셀의 트레이가 에이징을 마쳤는지 확인한다.
 *
 * <p>에이징 완료는 되돌릴 수 없으므로 트레이는 잠그지 않는다. 완료와 판정이 겹치면 판정이 완료 전 상태를 보고 거절할 뿐이다.
 */
@Component
@RequiredArgsConstructor
public class AgedCells {
    private final SealedCells sealedCells;
    private final TraySlotRepository slots;
    private final TrayAgingRepository agings;

    @Transactional(propagation = Propagation.MANDATORY)
    public long lock(String cellId) {
        long cell = sealedCells.lock(cellId);
        var slot = slots.findByCellId(cell)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.CONFLICT, "트레이에 담지 않은 셀입니다."));
        boolean aged = agings.findByTrayCode(slot.getTrayCode())
                .map(run -> run.getCompletedAt() != null)
                .orElse(false);
        if (!aged) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "에이징을 완료한 트레이의 셀만 판정할 수 있습니다.");
        }
        return cell;
    }
}
