package dev.moon5.dumm2.tray;

import dev.moon5.dumm2.cell.CellId;
import dev.moon5.dumm2.cell.SealedCells;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
@RequiredArgsConstructor
class TrayLoadingService {
    private final SealedCells sealedCells;
    private final TrayRepository trays;
    private final TraySlotRepository slots;
    private final TrayPreAgingRepository preAgings;

    @Transactional(readOnly = true)
    public List<TraySlotResponse> traySlots(String trayCode) {
        var tray = slots.findByTrayCodeOrderBySlotNo(trayCode);
        if (tray.isEmpty()) {
            throw unknownTray();
        }
        return tray.stream().map(TraySlotResponse::from).toList();
    }

    @Transactional(readOnly = true)
    public TraySlotResponse slotOf(String cellId) {
        return slots.findByCellId(CellId.parse(cellId))
                .map(TraySlotResponse::from)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "트레이에 담지 않은 셀입니다."));
    }

    @Transactional
    public TraySlotResponse loadIntoTray(String cellId, String trayCode, int slotNo) {
        // 셀 → 트레이(공유) → 칸 순서로 잠근다. 프리에이징 시작은 트레이에 배타 잠금을 건다.
        long cell = sealedCells.lock(cellId);
        var tray = trays.lockForLoading(trayCode).orElseThrow(this::unknownTray);
        var slot = slots.lockSlot(tray.getCode(), slotNo).orElseThrow(this::unknownTray);
        if (Long.valueOf(cell).equals(slot.getCellId())) {
            return TraySlotResponse.from(slot);
        }
        if (preAgings.existsByTrayCode(trayCode)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "프리에이징을 시작한 트레이에는 추가 적재할 수 없습니다.");
        }
        if (slot.getCellId() != null) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "이미 다른 셀이 있는 칸입니다.");
        }
        if (slots.findByCellId(cell).isPresent()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "이미 다른 칸에 적재한 셀입니다.");
        }
        slot.load(cell);
        return TraySlotResponse.from(slot);
    }

    private ResponseStatusException unknownTray() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "트레이를 찾을 수 없습니다.");
    }
}
