package dev.moon5.dumm2.mes;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
class WorkOrders {
    private static final String ORDER_LIST = """
            select w.id, w.item_code, w.plan_revision, w.quantity, w.released_at,
                   r.work_order_id is not null as completed, r.completed_at, e.status as erp_status
            from work_order w
            left join production_result r on r.work_order_id = w.id
            left join erp_outbox e on e.work_order_id = w.id
            """;

    enum GridSort {
        RELEASED_AT("w.released_at"), COMPLETED_AT("r.completed_at"), ITEM_CODE("w.item_code"),
        QUANTITY("w.quantity");

        private final String column;

        GridSort(String column) {
            this.column = column;
        }
    }

    enum ErpFilter {
        ALL, PENDING, SENDING, SENT, FAILED, UNTRACKED
    }

    record Order(UUID id, long controlPlanId, String itemCode, int planRevision, int quantity,
                 BigDecimal torqueMin, BigDecimal torqueMax, OffsetDateTime releasedAt) {
        Result recordResult(UUID requestId, BigDecimal torque, OffsetDateTime completedAt) {
            boolean passed = torque.compareTo(torqueMin) >= 0 && torque.compareTo(torqueMax) <= 0;
            return new Result(id, requestId, itemCode, torque.setScale(3), passed ? quantity : 0,
                    passed ? 0 : quantity, completedAt.truncatedTo(ChronoUnit.MICROS));
        }
    }

    record Result(UUID workOrderId, UUID requestId, String itemCode, BigDecimal torque,
                  int goodQuantity, int badQuantity, OffsetDateTime completedAt) {
        boolean isReplayOf(UUID id, BigDecimal measuredTorque) {
            return requestId.equals(id) && torque.compareTo(measuredTorque) == 0;
        }
    }

    record Summary(UUID id, String itemCode, int planRevision, int quantity, OffsetDateTime releasedAt,
                   boolean completed, String erpStatus) {}

    record GridRow(UUID id, String itemCode, int planRevision, int quantity, OffsetDateTime releasedAt,
                   boolean completed, OffsetDateTime completedAt, String erpStatus) {}

    record Detail(Order order, Result result, ErpOutbox.Delivery erp) {}

    private final ControlPlanRepository plans;
    private final JdbcClient db;
    private final ErpOutbox outbox;

    WorkOrders(ControlPlanRepository plans, JdbcClient db, ErpOutbox outbox) {
        this.plans = plans;
        this.db = db;
        this.outbox = outbox;
    }

    @Transactional
    Order release(long planId, int quantity) {
        var plan = plans.findById(planId).orElseThrow(
                () -> new ResponseStatusException(HttpStatus.NOT_FOUND, "관리계획서를 찾을 수 없습니다."));
        if (plan.status != ControlPlan.Status.APPROVED) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "승인된 관리계획서만 발행에 사용할 수 있습니다.");
        }
        var torque = plan.points.stream().filter(point -> point.name.equals("체결 토크")).toList();
        if (torque.size() != 1) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "체결 토크 기준이 하나인 계획서가 필요합니다.");
        }

        var order = new Order(UUID.randomUUID(), planId, plan.itemCode, plan.revision, quantity,
                torque.get(0).lowerLimit, torque.get(0).upperLimit, OffsetDateTime.now(ZoneOffset.UTC));
        db.sql("""
                insert into work_order (id, control_plan_id, item_code, plan_revision, quantity,
                                        torque_min, torque_max, released_at)
                values (:id, :controlPlanId, :itemCode, :planRevision, :quantity, :torqueMin, :torqueMax, :releasedAt)
                """).paramSource(order).update();
        return order;
    }

    @Transactional
    Result complete(UUID id, UUID requestId, BigDecimal torque) {
        // Serialize completion per order. The result's primary key also protects the invariant at the DB.
        var order = db.sql("select * from work_order where id = :id for update")
                .param("id", id).query(Order.class).optional().orElseThrow(WorkOrders::missingOrder);
        var existing = result(id);
        if (existing != null) {
            if (existing.isReplayOf(requestId, torque)) {
                return existing;
            }
            throw new ResponseStatusException(HttpStatus.CONFLICT, "이미 완료된 작업지시입니다.");
        }

        var result = order.recordResult(requestId, torque, OffsetDateTime.now(ZoneOffset.UTC));
        db.sql("""
                insert into production_result (work_order_id, request_id, item_code, torque,
                                               good_quantity, bad_quantity, completed_at)
                values (:workOrderId, :requestId, :itemCode, :torque, :goodQuantity, :badQuantity, :completedAt)
                """).paramSource(result).update();
        outbox.enqueue(result);
        return result;
    }

    List<Summary> list() {
        return db.sql(ORDER_LIST + """
                order by w.released_at desc, w.id desc
                limit 50
                """).query(Summary.class).list();
    }

    MesPage<GridRow> page(String itemCode, ErpFilter erp, GridSort sort, SortDirection direction, int page) {
        var item = itemCode.strip();
        var itemCondition = item.isEmpty() ? "" : " and w.item_code = :item";
        var erpCondition = switch (erp) {
            case ALL -> "";
            case UNTRACKED -> " and e.status is null";
            default -> " and e.status = :erp";
        };
        var nulls = sort == GridSort.COMPLETED_AT ? " nulls last" : "";
        var query = db.sql(ORDER_LIST + "where 1 = 1" + itemCondition + erpCondition + """
                 order by %s %s%s, w.id desc
                 limit :limit offset :offset
                """.formatted(sort.column, direction, nulls));
        if (!item.isEmpty()) {
            query.param("item", item);
        }
        if (erp != ErpFilter.ALL && erp != ErpFilter.UNTRACKED) {
            query.param("erp", erp.name());
        }
        return MesPage.read(query, GridRow.class, page);
    }

    @Transactional(readOnly = true)
    Detail detail(UUID id) {
        var order = db.sql("select * from work_order where id = :id")
                .param("id", id).query(Order.class).optional().orElseThrow(WorkOrders::missingOrder);
        var result = result(id);
        return new Detail(order, result, result == null ? null : outbox.delivery(id));
    }

    List<Result> history(String itemCode, OffsetDateTime since, int limit) {
        return db.sql("""
                select work_order_id, request_id, item_code, torque, good_quantity, bad_quantity, completed_at
                from production_result
                where item_code = :itemCode and completed_at >= :since
                order by completed_at desc, work_order_id desc
                limit :limit
                """).param("itemCode", itemCode).param("since", since).param("limit", limit)
                .query(Result.class).list();
    }

    private Result result(UUID id) {
        return db.sql("select * from production_result where work_order_id = :id")
                .param("id", id).query(Result.class).optional().orElse(null);
    }

    private static ResponseStatusException missingOrder() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "작업지시를 찾을 수 없습니다.");
    }
}
