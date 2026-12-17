package dev.moon5.dumm2.cell;

import dev.moon5.dumm2.order.ProductionOrderRepository;
import dev.moon5.dumm2.product.ProductType;
import java.util.List;
import lombok.RequiredArgsConstructor;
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

    record Result(CellResponse cell, boolean created) {}

    @Transactional
    public Result assemble(AssembleCellRequest request) {
        // 두 설비가 같은 오더의 마지막 한 개를 동시에 등록하지 못하도록 오더를 먼저 잠근다.
        var order = orders.lockByOrderNo(request.orderNo())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "생산오더를 찾을 수 없습니다."));
        if (order.getProduct().getType() != ProductType.CELL) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "셀 제품 오더만 조립할 수 있습니다.");
        }
        var existing = cells.findByOrderNoAndRequestId(request.orderNo(), request.requestId());
        if (existing.isPresent()) {
            // 롤 교체 후에도 같은 요청은 최초 등록 당시의 설비와 LOT로 확인한다.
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
        var stacker = stackers.lockByCode(request.stackerCode()).orElseThrow(UnknownStackerException::new);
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
