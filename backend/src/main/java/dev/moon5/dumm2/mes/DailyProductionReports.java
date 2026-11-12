package dev.moon5.dumm2.mes;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
class DailyProductionReports {
    private static final ZoneId REPORT_ZONE = ZoneId.of("Asia/Seoul");
    private static final String ERP_PENDING = "e.status in ('PENDING', 'SENDING', 'FAILED')";
    private static final String COMPLETED_ORDERS = """
            from production_result r
            left join erp_outbox e on e.work_order_id = r.work_order_id
            where r.completed_at >= :start and r.completed_at < :end
            """;

    enum ResultFilter {
        ALL(""),
        GOOD(" and r.good_quantity > 0"),
        BAD(" and r.bad_quantity > 0"),
        ERP_PENDING(" and " + DailyProductionReports.ERP_PENDING);

        private final String sql;

        ResultFilter(String sql) {
            this.sql = sql;
        }
    }

    record Totals(long goodQuantity, long badQuantity, long erpPendingOrders) {}

    record ItemTotals(String itemCode, long goodQuantity, long badQuantity, long erpPendingOrders) {}

    record Summary(LocalDate date, String zone, Totals totals, List<ItemTotals> items) {}

    record OrderRow(
            UUID workOrderId,
            String itemCode,
            OffsetDateTime completedAt,
            int goodQuantity,
            int badQuantity,
            String erpStatus) {}

    enum OrderSort {
        COMPLETED_AT("r.completed_at"),
        ITEM_CODE("r.item_code"),
        GOOD_QUANTITY("r.good_quantity"),
        BAD_QUANTITY("r.bad_quantity");

        private final String column;

        OrderSort(String column) {
            this.column = column;
        }
    }

    private final JdbcClient db;

    DailyProductionReports(JdbcClient db) {
        this.db = db;
    }

    Summary summary(LocalDate date, String itemCode) {
        var items = query("""
                select r.item_code, sum(r.good_quantity) as good_quantity, sum(r.bad_quantity) as bad_quantity,
                       sum(case when %s then 1 else 0 end) as erp_pending_orders
                """.formatted(ERP_PENDING), " group by r.item_code order by r.item_code", date, itemCode)
                .query(ItemTotals.class)
                .list();

        long good = 0;
        long bad = 0;
        long pending = 0;
        for (var item : items) {
            good += item.goodQuantity();
            bad += item.badQuantity();
            pending += item.erpPendingOrders();
        }
        return new Summary(date, REPORT_ZONE.getId(), new Totals(good, bad, pending), items);
    }

    MesPage<OrderRow> orders(
            LocalDate date, String itemCode, ResultFilter result, OrderSort sort, SortDirection direction, int page) {
        var query = query("""
                select r.work_order_id, r.item_code, r.completed_at, r.good_quantity, r.bad_quantity,
                       e.status as erp_status
                """, result.sql + """
                 order by %s %s, r.work_order_id desc
                 limit :limit offset :offset
                """.formatted(sort.column, direction), date, itemCode);
        return MesPage.read(query, OrderRow.class, page);
    }

    private JdbcClient.StatementSpec query(String select, String suffix, LocalDate date, String itemCode) {
        if (date.getYear() < 1 || date.getYear() > 9999) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "조회 일자는 0001년부터 9999년까지 입력할 수 있습니다.");
        }
        var item = itemCode.strip();
        // Use consecutive local midnights, then compare instants in the database.
        var start = date.atStartOfDay(REPORT_ZONE).toOffsetDateTime();
        var end = date.plusDays(1).atStartOfDay(REPORT_ZONE).toOffsetDateTime();
        var statement = db.sql(
                        select + COMPLETED_ORDERS + (item.isEmpty() ? "" : " and r.item_code = :itemCode") + suffix)
                .param("start", start)
                .param("end", end);
        return item.isEmpty() ? statement : statement.param("itemCode", item);
    }
}
