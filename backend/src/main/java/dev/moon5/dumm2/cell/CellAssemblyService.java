package dev.moon5.dumm2.cell;

import dev.moon5.dumm2.order.ProductionOrderRepository;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
@RequiredArgsConstructor
class CellAssemblyService {
    private final ProductionOrderRepository orders;
    private final CellRepository cells;
    private final StackerRepository stackers;

    public List<Stacker> listStackers() {
        return stackers.findAll(Sort.by("code"));
    }

    public Stacker currentStacker(String code) {
        return stackers.findById(code).orElseThrow(this::unknownStacker);
    }

    private Stacker lockStacker(String code) {
        return stackers.lockByCode(code).orElseThrow(this::unknownStacker);
    }

    private ResponseStatusException unknownStacker() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "적층기를 찾을 수 없습니다.");
    }

    @Transactional
    public Stacker mount(String code, Stacker.Slot slot, String lot, long revision) {
        var stacker = lockStacker(code);
        if (lot.equals(stacker.lotAt(slot))) {
            return stacker;
        }
        if (revision != stacker.getRevision()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "장착 상태가 변경됐습니다. 현재 LOT를 확인하고 다시 시도하세요.");
        }
        stacker.mount(slot, lot);
        return stacker;
    }

    record Result(CellResponse cell, boolean created) {}

    @Transactional
    public Result assemble(AssembleCellRequest request) {
        // 같은 오더의 남은 수량 확인과 셀 등록을 직렬화한다.
        var order = orders.lockByOrderNo(request.orderNo())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "생산오더를 찾을 수 없습니다."));
        if (!order.getProductCode().equals("D2-P60")) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "셀 제품 오더만 조립할 수 있습니다.");
        }
        var existing = cells.findByOrderNoAndRequestId(request.orderNo(), request.requestId());
        if (existing.isPresent()) {
            var stacking = existing.get().stacking();
            if (!request.stackerCode().equals(stacking.getStackerCode())
                    || !request.matches(stacking.getCathodeLot(), stacking.getAnodeLot(), stacking.getSeparatorLot())) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "이미 처리한 요청의 설비 또는 LOT와 다릅니다.");
            }
            return new Result(CellResponse.from(stacking), false);
        }
        if (cells.countByOrderNo(request.orderNo()) >= order.getQuantity()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "오더 지시 수량을 모두 등록했습니다.");
        }
        // 재시도는 이전 셀의 LOT로 판정하고, 신규 등록만 설비의 현재 LOT와 대조한다.
        var stacker = lockStacker(request.stackerCode());
        if (!stacker.ready()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "양극 롤, 음극 롤, 분리막을 모두 장착하세요.");
        }
        if (!request.matches(stacker.getCathodeLot(), stacker.getAnodeLot(), stacker.getSeparatorLot())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "자재가 교체됐습니다. 현재 LOT를 확인하고 다시 등록하세요.");
        }
        var cell = cells.save(new Cell(request, stacker));
        return new Result(CellResponse.from(cell.stacking()), true);
    }

    @Transactional(readOnly = true)
    public List<CellResponse> list(String orderNo) {
        return cells.listStackingResults(orderNo).stream()
                .map(CellResponse::from)
                .toList();
    }
}
