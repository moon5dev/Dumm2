package dev.moon5.dumm2.cell;

import java.time.Instant;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
@RequiredArgsConstructor
class CellProcessService {
    private final CellRepository cells;
    private final TraySlotRepository slots;
    private final TrayRepository trays;
    private final TrayPreAgingRepository preAgings;

    record Detail(
            CellResponse stacking,
            String pouchFilmLot,
            Instant packagedAt,
            String electrolyteLot,
            Instant sealedAt,
            TraySlotResponse traySlot) {}

    private Detail detailOf(Cell cell) {
        var packaging = cell.packaging();
        var sealing = cell.sealing();
        var location = sealing.isEmpty()
                ? null
                : slots.findByCellId(cell.getId()).map(TraySlotResponse::from).orElse(null);
        return new Detail(
                CellResponse.from(cell.stacking()),
                packaging.map(PackagingResult::getPouchFilmLot).orElse(null),
                packaging.map(PackagingResult::getCompletedAt).orElse(null),
                sealing.map(SealingResult::getElectrolyteLot).orElse(null),
                sealing.map(SealingResult::getCompletedAt).orElse(null),
                location);
    }

    record Completion(CellProcessHistory.ProcessCode processCode, Instant completedAt) {}

    @Transactional(readOnly = true)
    public List<Completion> history(String cellId) {
        var cell = cells.findById(CellId.parse(cellId)).orElseThrow(this::unknownCell);
        return cell.history().stream()
                .map(result -> new Completion(result.getProcessCode(), result.getCompletedAt()))
                .toList();
    }

    @Transactional(readOnly = true)
    public Detail detail(String cellId) {
        var cell = cells.findById(CellId.parse(cellId)).orElseThrow(this::unknownCell);
        return detailOf(cell);
    }

    @Transactional
    public Detail recordPackaging(String cellId, String lot) {
        var cell = lockCell(cellId);
        var existing = cell.packaging();
        if (existing.isEmpty()) {
            cell.recordPackaging(lot);
        } else if (!lot.equals(existing.get().getPouchFilmLot())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "이미 기록한 파우치 필름 LOT와 다릅니다.");
        }
        return detailOf(cell);
    }

    @Transactional
    public Detail recordSealing(String cellId, String lot) {
        var cell = lockCell(cellId);
        if (cell.packaging().isEmpty()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "탭 용접·포장 실적을 먼저 등록하세요.");
        }
        var existing = cell.sealing();
        if (existing.isEmpty()) {
            cell.recordSealing(lot);
        } else if (!lot.equals(existing.get().getElectrolyteLot())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "이미 기록한 전해액 LOT와 다릅니다.");
        }
        return detailOf(cell);
    }

    @Transactional(readOnly = true)
    public List<TraySlotResponse> traySlots(String trayCode) {
        var tray = slots.findByTrayCodeOrderBySlotNo(trayCode);
        if (tray.isEmpty()) {
            throw unknownTray();
        }
        return tray.stream().map(TraySlotResponse::from).toList();
    }

    @Transactional
    public TraySlotResponse loadIntoTray(String cellId, String trayCode, int slotNo) {
        // 셀 → 트레이(공유) → 칸 순서로 잠근다. 프리에이징 시작은 트레이에 배타 잠금을 건다.
        var cell = lockCell(cellId);
        if (cell.sealing().isEmpty()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "주액·1차 실링 실적을 먼저 등록하세요.");
        }
        var tray = trays.lockForLoading(trayCode).orElseThrow(this::unknownTray);
        var slot = slots.lockSlot(tray.getCode(), slotNo).orElseThrow(this::unknownTray);
        if (cell.getId().equals(slot.getCellId())) {
            return TraySlotResponse.from(slot);
        }
        if (preAgings.existsByTrayCode(trayCode)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "프리에이징을 시작한 트레이에는 추가 적재할 수 없습니다.");
        }
        if (slot.getCellId() != null) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "이미 다른 셀이 있는 칸입니다.");
        }
        if (slots.findByCellId(cell.getId()).isPresent()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "이미 다른 칸에 적재한 셀입니다.");
        }
        slot.load(cell.getId());
        return TraySlotResponse.from(slot);
    }

    private ResponseStatusException unknownTray() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "트레이를 찾을 수 없습니다.");
    }

    private Cell lockCell(String cellId) {
        return cells.lockById(CellId.parse(cellId)).orElseThrow(this::unknownCell);
    }

    private ResponseStatusException unknownCell() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "셀을 찾을 수 없습니다.");
    }
}
