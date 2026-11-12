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
class WorkOrderGridTest {
    private static final String PAGE = "/api/mes/work-orders/page";
    private static final OffsetDateTime RELEASED = OffsetDateTime.parse("2030-05-16T15:00:00Z");

    @Autowired
    MockMvc mvc;

    @Autowired
    JdbcClient db;

    @Test
    void filtersAndSortsBeforePagingAcrossTheFullHistory() throws Exception {
        var oldest = order("DM-200", 1, RELEASED);
        complete(oldest, "DM-200", 1, RELEASED.plusSeconds(1));
        db.sql("""
                insert into erp_outbox (id, work_order_id, status, available_at)
                values (:id, :order, 'FAILED', :availableAt)
                """)
                .param("id", UUID.randomUUID())
                .param("order", oldest)
                .param("availableAt", RELEASED.plusSeconds(1))
                .update();
        for (int quantity = 2; quantity <= 52; quantity++) {
            order("DM-100", quantity, RELEASED.plusMinutes(quantity));
        }

        mvc.perform(get(PAGE).param("sort", "QUANTITY").param("direction", "ASC"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(20))
                .andExpect(jsonPath("$.items[0].id").value(oldest.toString()))
                .andExpect(jsonPath("$.items[19].quantity").value(20))
                .andExpect(jsonPath("$.hasMore").value(true));
        mvc.perform(get(PAGE)
                        .param("sort", "QUANTITY")
                        .param("direction", "ASC")
                        .param("page", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(12))
                .andExpect(jsonPath("$.items[0].quantity").value(41))
                .andExpect(jsonPath("$.page").value(2))
                .andExpect(jsonPath("$.hasMore").value(false));
        mvc.perform(get(PAGE).param("itemCode", " DM-200 ").param("erp", "FAILED"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].id").value(oldest.toString()))
                .andExpect(jsonPath("$.items[0].erpStatus").value("FAILED"));
        mvc.perform(get(PAGE).param("itemCode", "DM-100").param("erp", "FAILED"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items").isEmpty());
    }

    @Test
    void keepsUncompletedOrdersLastInBothDirections() throws Exception {
        var first = order("DM-100", 1, RELEASED);
        var second = order("DM-100", 1, RELEASED.plusMinutes(1));
        var uncompleted = order("DM-100", 1, RELEASED.plusMinutes(2));
        complete(second, "DM-100", 1, RELEASED.plusHours(1));
        complete(first, "DM-100", 1, RELEASED.plusHours(2));

        mvc.perform(get(PAGE)
                        .param("itemCode", "DM-100")
                        .param("sort", "COMPLETED_AT")
                        .param("direction", "ASC"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].id").value(second.toString()))
                .andExpect(jsonPath("$.items[1].id").value(first.toString()))
                .andExpect(jsonPath("$.items[2].id").value(uncompleted.toString()))
                .andExpect(jsonPath("$.items[2].completed").value(false));
        mvc.perform(get(PAGE)
                        .param("itemCode", "DM-100")
                        .param("sort", "COMPLETED_AT")
                        .param("direction", "DESC"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].id").value(first.toString()))
                .andExpect(jsonPath("$.items[2].id").value(uncompleted.toString()));
    }

    @Test
    void detailTellsWhenThisInstanceDoesNotPublishToErp() throws Exception {
        // 기본 단독 실행과 같이 dumm2.erp.enabled가 없으면 실적은 남지만 ERP 발송기는 뜨지 않는다.
        var id = order("DM-100", 1, RELEASED);

        mvc.perform(get("/api/mes/work-orders/" + id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.erpPublishing").value(false));
    }

    @Test
    void rejectsUnsupportedSortFilterAndPage() throws Exception {
        mvc.perform(get(PAGE).param("sort", "STATUS")).andExpect(status().isBadRequest());
        mvc.perform(get(PAGE).param("direction", "UP")).andExpect(status().isBadRequest());
        mvc.perform(get(PAGE).param("erp", "RETRYING")).andExpect(status().isBadRequest());
        mvc.perform(get(PAGE).param("page", "-1")).andExpect(status().isBadRequest());
    }

    private UUID order(String item, int quantity, OffsetDateTime releasedAt) {
        var id = UUID.randomUUID();
        db.sql("""
                insert into work_order (id, control_plan_id, item_code, plan_revision, quantity,
                                        torque_min, torque_max, released_at)
                select :id, id, item_code, revision, :quantity, 0.30, 0.34, :releasedAt
                from control_plan where item_code = :item and revision = 1
                """)
                .param("id", id)
                .param("quantity", quantity)
                .param("item", item)
                .param("releasedAt", releasedAt)
                .update();
        return id;
    }

    private void complete(UUID id, String item, int quantity, OffsetDateTime completedAt) {
        db.sql("""
                insert into production_result (work_order_id, request_id, item_code, torque, good_quantity,
                                               bad_quantity, completed_at)
                values (:id, :requestId, :item, 0.32, :quantity, 0, :completedAt)
                """)
                .param("id", id)
                .param("requestId", UUID.randomUUID())
                .param("item", item)
                .param("quantity", quantity)
                .param("completedAt", completedAt)
                .update();
    }
}
