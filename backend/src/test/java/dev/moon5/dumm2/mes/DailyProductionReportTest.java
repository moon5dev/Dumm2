package dev.moon5.dumm2.mes;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.OffsetDateTime;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class DailyProductionReportTest {
    private static final String REPORT = "/api/mes/reports/daily-production";
    private static final String DAY = "2030-05-17";
    private static final OffsetDateTime START = OffsetDateTime.parse("2030-05-16T15:00:00Z");

    @Autowired
    MockMvc mvc;

    @Autowired
    JdbcClient db;

    @Test
    void groupsBySeoulCompletionDayAndItemWithExclusiveEnd() throws Exception {
        result("DM-100", START.minusNanos(1000), 900, 0, "PENDING");
        result("DM-100", START, 100, 0, "SENT");
        result("DM-100", START.plusHours(2), 0, 25, "FAILED");
        result("DM-200", START.plusDays(1).minusNanos(1000), 30, 0, null);
        result("DM-200", START.plusDays(1), 800, 0, "PENDING");

        mvc.perform(get(REPORT).param("date", DAY))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.date").value(DAY))
                .andExpect(jsonPath("$.zone").value("Asia/Seoul"))
                .andExpect(jsonPath("$.totals.goodQuantity").value(130))
                .andExpect(jsonPath("$.totals.badQuantity").value(25))
                .andExpect(jsonPath("$.totals.erpPendingOrders").value(1))
                .andExpect(jsonPath("$.items.length()").value(2))
                .andExpect(jsonPath("$.items[0].itemCode").value("DM-100"))
                .andExpect(jsonPath("$.items[1].goodQuantity").value(30));
        mvc.perform(get(REPORT).param("date", DAY).param("itemCode", " DM-100 "))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totals.goodQuantity").value(100))
                .andExpect(jsonPath("$.items.length()").value(1));
        mvc.perform(get(REPORT).param("date", DAY).param("itemCode", "unknown"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totals.goodQuantity").value(0))
                .andExpect(jsonPath("$.totals.badQuantity").value(0))
                .andExpect(jsonPath("$.items").isEmpty());
    }

    @Test
    void drillDownMatchesQuantitiesAndCurrentErpStatus() throws Exception {
        var failed = result("DM-100", START, 0, 7, "FAILED");
        var pending = result("DM-200", START.plusHours(1), 3, 0, "PENDING");
        result("DM-100", START.plusHours(2), 4, 0, "SENDING");
        var sent = result("DM-100", START.plusHours(3), 5, 0, "SENT");

        mvc.perform(get(REPORT + "/orders")
                        .param("date", DAY)
                        .param("itemCode", "DM-100")
                        .param("result", "BAD"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].workOrderId").value(failed.toString()))
                .andExpect(jsonPath("$.items[0].erpStatus").value("FAILED"));
        mvc.perform(get(REPORT + "/orders")
                        .param("date", DAY)
                        .param("itemCode", "DM-100")
                        .param("result", "GOOD"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(2))
                .andExpect(jsonPath("$.items[0].workOrderId").value(sent.toString()));
        mvc.perform(get(REPORT + "/orders").param("date", DAY).param("result", "ERP_PENDING"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(3))
                .andExpect(jsonPath("$.items[0].erpStatus").value("SENDING"))
                .andExpect(jsonPath("$.items[1].workOrderId").value(pending.toString()));

        db.sql("update erp_outbox set status = 'SENT' where work_order_id = :id")
                .param("id", failed)
                .update();
        mvc.perform(get(REPORT).param("date", DAY).param("itemCode", "DM-100"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totals.erpPendingOrders").value(1))
                .andExpect(jsonPath("$.totals.badQuantity").value(7));
        mvc.perform(get(REPORT + "/orders")
                        .param("date", DAY)
                        .param("itemCode", "DM-100")
                        .param("result", "ERP_PENDING"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].erpStatus").value("SENDING"));
    }

    @Test
    void usesWorkOrderIdAsTieBreakerAndReturnsOnlyOnePage() throws Exception {
        UUID first = null;
        UUID last = null;
        for (int i = 0; i < 21; i++) {
            var order = result("DM-100", START, 1, 0, null);
            if (first == null || order.toString().compareTo(first.toString()) > 0) first = order;
            if (last == null || order.toString().compareTo(last.toString()) < 0) last = order;
        }
        mvc.perform(get(REPORT + "/orders").param("date", DAY))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(20))
                .andExpect(jsonPath("$.items[0].workOrderId").value(first.toString()))
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.hasMore").value(true));
        mvc.perform(get(REPORT + "/orders").param("date", DAY).param("page", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].workOrderId").value(last.toString()))
                .andExpect(jsonPath("$.page").value(1))
                .andExpect(jsonPath("$.hasMore").value(false));
    }

    @Test
    void sortsAllMatchingResultsBeforePaging() throws Exception {
        var lowest = result("DM-100", START, 0, 1, "PENDING");
        for (int quantity = 2; quantity <= 21; quantity++) {
            result("DM-100", START.plusMinutes(quantity), 0, quantity, "PENDING");
        }
        result("DM-100", START, 500, 0, "PENDING");
        result("DM-200", START, 0, 40, "PENDING");
        mvc.perform(get(REPORT + "/orders")
                        .param("date", DAY)
                        .param("itemCode", "DM-100")
                        .param("result", "BAD")
                        .param("sort", "BAD_QUANTITY")
                        .param("direction", "ASC"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].workOrderId").value(lowest.toString()))
                .andExpect(jsonPath("$.items[19].badQuantity").value(20))
                .andExpect(jsonPath("$.hasMore").value(true));
        mvc.perform(get(REPORT + "/orders")
                        .param("date", DAY)
                        .param("itemCode", "DM-100")
                        .param("result", "BAD")
                        .param("sort", "BAD_QUANTITY")
                        .param("direction", "ASC")
                        .param("page", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].badQuantity").value(21))
                .andExpect(jsonPath("$.hasMore").value(false));
    }

    @Test
    void rejectsInvalidDateAndPagination() throws Exception {
        mvc.perform(get(REPORT).param("date", "2030-02-30")).andExpect(status().isBadRequest());
        mvc.perform(get(REPORT).param("date", "0000-01-01")).andExpect(status().isBadRequest());
        mvc.perform(get(REPORT + "/orders").param("date", DAY).param("page", "-1"))
                .andExpect(status().isBadRequest());
    }

    private UUID result(String item, OffsetDateTime completedAt, int good, int bad, String erp) {
        var order = UUID.randomUUID();
        db.sql("""
                insert into work_order (id, control_plan_id, item_code, plan_revision, quantity,
                                        torque_min, torque_max, released_at)
                select :id, id, item_code, revision, :quantity, 0.30, 0.34, :releasedAt
                from control_plan where item_code = :item and revision = 1
                """)
                .param("id", order)
                .param("quantity", good + bad)
                .param("item", item)
                .param("releasedAt", completedAt.minusDays(2))
                .update();
        db.sql("""
                insert into production_result (work_order_id, request_id, item_code, torque, good_quantity,
                                               bad_quantity, completed_at)
                values (:order, :request, :item, 0.32, :good, :bad, :completedAt)
                """)
                .param("order", order)
                .param("request", UUID.randomUUID())
                .param("item", item)
                .param("good", good)
                .param("bad", bad)
                .param("completedAt", completedAt)
                .update();
        if (erp != null) {
            db.sql("""
                    insert into erp_outbox (id, work_order_id, status, available_at)
                    values (:event, :order, :status, :availableAt)
                    """)
                    .param("event", UUID.randomUUID())
                    .param("order", order)
                    .param("status", erp)
                    .param("availableAt", completedAt)
                    .update();
        }
        return order;
    }
}
