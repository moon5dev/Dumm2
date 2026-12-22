package dev.moon5.dumm2.tray;

import dev.moon5.dumm2.cell.CellFixture;
import org.springframework.context.ApplicationContext;

/**
 * 화성·에이징 테스트의 준비물. 앞 공정은 API가 아니라 서비스로 빠르게 진행한다.
 *
 * <p>빈으로 등록하지 않는다. 테스트 설정이 달라지면 스프링 컨텍스트와 DB 컨테이너를 하나 더 띄우기 때문이다.
 */
class TrayProcessFixture {
    private final CellFixture cells;
    private final TrayLoadingService loading;
    private final TrayPreAgingService preAging;

    TrayProcessFixture(ApplicationContext context) {
        cells = new CellFixture(context, "PO-ACTIVATION");
        loading = context.getBean(TrayLoadingService.class);
        preAging = context.getBean(TrayPreAgingService.class);
    }

    /** 실링까지 마친 셀 하나를 트레이 1번 칸에 담는다. */
    void loadSealedCell(String trayCode) {
        loading.loadIntoTray(cells.sealedCell(), trayCode, 1);
    }

    void startPreAging(String trayCode) {
        loadSealedCell(trayCode);
        preAging.start(trayCode);
    }

    void completePreAging(String trayCode) {
        preAging.complete(trayCode);
    }
}
