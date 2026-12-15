package dev.moon5.dumm2.cell;

import java.time.Instant;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
@RequiredArgsConstructor
class CellProcessService {
    private final CellRepository cells;

    record Detail(CellResponse stacking, String pouchFilmLot, Instant packagedAt) {
        static Detail from(AssembledCell cell) {
            return new Detail(CellResponse.from(cell), cell.getPouchFilmLot(), cell.getPackagedAt());
        }
    }

    @Transactional(readOnly = true)
    public Detail detail(String cellId) {
        var cell = cells.findById(CellId.parse(cellId)).orElseThrow(this::unknownCell);
        return Detail.from(cell);
    }

    @Transactional
    public Detail recordPackaging(String cellId, String lot) {
        var cell = lockCell(cellId);
        if (cell.getPackagedAt() == null) {
            cell.recordPackaging(lot);
        } else if (!lot.equals(cell.getPouchFilmLot())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "이미 기록한 파우치 필름 LOT와 다릅니다.");
        }
        return Detail.from(cell);
    }

    private AssembledCell lockCell(String cellId) {
        return cells.lockById(CellId.parse(cellId)).orElseThrow(this::unknownCell);
    }

    private ResponseStatusException unknownCell() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "셀을 찾을 수 없습니다.");
    }
}
