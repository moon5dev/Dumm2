package dev.moon5.dumm2.cell;

import dev.moon5.dumm2.order.ProductionOrderService;
import dev.moon5.dumm2.order.ReceiveOrderRequest;
import java.time.LocalDate;
import java.util.UUID;
import org.springframework.context.ApplicationContext;

/**
 * 화성·에이징 테스트의 준비물. 앞 공정은 API가 아니라 서비스로 빠르게 진행한다.
 *
 * <p>빈으로 등록하지 않는다. 테스트 설정이 달라지면 스프링 컨텍스트와 DB 컨테이너를 하나 더 띄우기 때문이다.
 */
class TrayProcessFixture {
    private final ProductionOrderService orders;
    private final StackerService stackers;
    private final CellAssemblyService assembly;
    private final CellProcessService processing;
    private final TrayPreAgingService preAging;

    TrayProcessFixture(ApplicationContext context) {
        orders = context.getBean(ProductionOrderService.class);
        stackers = context.getBean(StackerService.class);
        assembly = context.getBean(CellAssemblyService.class);
        processing = context.getBean(CellProcessService.class);
        preAging = context.getBean(TrayPreAgingService.class);
    }

    /** 실링까지 마친 셀 하나를 트레이 1번 칸에 담는다. */
    void loadSealedCell(String trayCode) {
        orders.receive(new ReceiveOrderRequest("PO-ACTIVATION", "D2-P60", 10, LocalDate.of(2027, 1, 31)));
        for (var slot : Stacker.Slot.values()) {
            var current = stackers.currentStacker("STK-01");
            stackers.mount("STK-01", slot, "LOT-" + slot, current.getRevision());
        }
        var cellId = assembly.assemble(new AssembleCellRequest(
                        "PO-ACTIVATION", "STK-01", UUID.randomUUID(), "LOT-CATHODE", "LOT-ANODE", "LOT-SEPARATOR"))
                .cell()
                .cellId();
        processing.recordPackaging(cellId, "FILM-A");
        processing.recordSealing(cellId, "EL-A");
        processing.loadIntoTray(cellId, trayCode, 1);
    }

    void startPreAging(String trayCode) {
        loadSealedCell(trayCode);
        preAging.start(trayCode);
    }

    void completePreAging(String trayCode) {
        preAging.complete(trayCode);
    }
}
