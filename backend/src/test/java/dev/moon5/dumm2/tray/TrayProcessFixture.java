package dev.moon5.dumm2.tray;

import dev.moon5.dumm2.cell.CellFixture;
import java.time.Duration;
import java.time.Instant;
import java.util.function.Consumer;
import org.springframework.context.ApplicationContext;

/**
 * 트레이 공정과 그 뒤 공정 테스트의 준비물. 앞 공정은 API가 아니라 서비스로 빠르게 진행한다. 트레이 패키지의 서비스는 밖에 공개하지 않으므로 같은
 * 패키지에 있는 이 클래스가 대신 부른다.
 *
 * <p>빈으로 등록하지 않는다. 테스트 설정이 달라지면 스프링 컨텍스트와 DB 컨테이너를 하나 더 띄우기 때문이다.
 */
public final class TrayProcessFixture {
    /** 프리에이징 24시간 뒤 화성기에 넣고 10시간 뒤 꺼낸다. */
    private static final Duration UNTIL_AGING = Duration.ofHours(34);

    private static final Duration AGING = Duration.ofDays(7);

    private final CellFixture cells;
    private final TrayLoadingService loading;
    private final TrayPreAgingService preAging;
    private final TrayFormationService formation;
    private final TrayAgingService aging;

    public TrayProcessFixture(ApplicationContext context) {
        cells = new CellFixture(context, "PO-ACTIVATION");
        loading = context.getBean(TrayLoadingService.class);
        preAging = context.getBean(TrayPreAgingService.class);
        formation = context.getBean(TrayFormationService.class);
        aging = context.getBean(TrayAgingService.class);
    }

    public String sealedCell() {
        return cells.sealedCell();
    }

    /** 실링까지 마친 셀 하나를 트레이 1번 칸에 담는다. */
    String loadSealedCell(String trayCode) {
        var cellId = cells.sealedCell();
        loading.loadIntoTray(cellId, trayCode, 1);
        return cellId;
    }

    String startPreAging(String trayCode) {
        var cellId = loadSealedCell(trayCode);
        preAging.start(trayCode);
        return cellId;
    }

    void completePreAging(String trayCode) {
        preAging.complete(trayCode);
    }

    /**
     * {@code start}에 프리에이징을 시작해 화성기 FRM-01 1번 칸을 거쳐 에이징을 시작한 셀. 단계마다 시계를 옮겨야 하므로 테스트의 시계를 바꾸는 함수를
     * 받는다.
     */
    public String inAging(String trayCode, Consumer<Instant> clock, Instant start) {
        clock.accept(start);
        var cellId = startPreAging(trayCode);
        clock.accept(start.plus(Duration.ofHours(24)));
        completePreAging(trayCode);
        formation.trackIn(trayCode, "FRM-01", 1);
        clock.accept(start.plus(UNTIL_AGING));
        formation.trackOut(trayCode);
        aging.start(trayCode);
        return cellId;
    }

    /** {@link #inAging}에 이어 168시간 뒤 에이징을 완료한 셀. 시계는 그 완료 시각에 멈춘다. */
    public String agedCell(String trayCode, Consumer<Instant> clock, Instant start) {
        var cellId = inAging(trayCode, clock, start);
        clock.accept(start.plus(UNTIL_AGING).plus(AGING));
        aging.complete(trayCode);
        return cellId;
    }
}
