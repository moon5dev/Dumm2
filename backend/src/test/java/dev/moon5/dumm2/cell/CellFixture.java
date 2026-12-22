package dev.moon5.dumm2.cell;

import dev.moon5.dumm2.order.ProductionOrderService;
import dev.moon5.dumm2.order.ReceiveOrderRequest;
import java.time.LocalDate;
import java.util.UUID;
import org.springframework.context.ApplicationContext;

/**
 * 다른 패키지의 테스트가 앞 공정(오더 수신, 롤 장착, 적층, 포장, 실링)을 빠르게 마치게 한다. 셀 패키지의 서비스는 밖에 공개하지 않으므로
 * 같은 패키지에 있는 이 클래스가 대신 부른다.
 *
 * <p>빈으로 등록하지 않는다. 테스트 설정이 달라지면 스프링 컨텍스트와 DB 컨테이너를 하나 더 띄우기 때문이다.
 */
public final class CellFixture {
    /** 트레이 한 판(24칸)을 채울 수 있는 수량. */
    private static final int QUANTITY = 24;

    private final String orderNo;
    private final CellAssemblyService assembly;
    private final CellProcessService processing;

    /** 오더를 받고 STK-01에 롤 세 개를 장착해 둔다. */
    public CellFixture(ApplicationContext context, String orderNo) {
        this.orderNo = orderNo;
        assembly = context.getBean(CellAssemblyService.class);
        processing = context.getBean(CellProcessService.class);
        context.getBean(ProductionOrderService.class)
                .receive(new ReceiveOrderRequest(orderNo, "D2-P60", QUANTITY, LocalDate.of(2027, 1, 31)));
        var stackers = context.getBean(StackerService.class);
        for (var slot : Stacker.Slot.values()) {
            stackers.mount(
                    "STK-01",
                    slot,
                    "LOT-" + slot,
                    stackers.currentStacker("STK-01").getRevision());
        }
    }

    public String stackedCell() {
        return assembly.assemble(new AssembleCellRequest(
                        orderNo, "STK-01", UUID.randomUUID(), "LOT-CATHODE", "LOT-ANODE", "LOT-SEPARATOR"))
                .cell()
                .cellId();
    }

    public String packagedCell() {
        var cellId = stackedCell();
        processing.recordPackaging(cellId, "FILM-A");
        return cellId;
    }

    public String sealedCell() {
        var cellId = packagedCell();
        processing.recordSealing(cellId, "EL-A");
        return cellId;
    }
}
