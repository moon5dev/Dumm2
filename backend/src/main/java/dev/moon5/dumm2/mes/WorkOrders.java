package dev.moon5.dumm2.mes;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;

@Service
class WorkOrders {
    private static final String ORDER_LIST = """
            select w.id, w.item_code, w.plan_revision, w.quantity, w.released_at, w.erp_order_number,
                   r.work_order_id is not null as completed, r.completed_at, e.status as erp_status
            from work_order w
            left join production_result r on r.work_order_id = w.id
            left join erp_outbox e on e.work_order_id = w.id
            """;

    enum GridSort {
        RELEASED_AT("w.released_at"),
        COMPLETED_AT("r.completed_at"),
        ITEM_CODE("w.item_code"),
        QUANTITY("w.quantity");

        private final String column;

        GridSort(String column) {
            this.column = column;
        }
    }

    enum ErpFilter {
        ALL,
        PENDING,
        SENDING,
        SENT,
        FAILED,
        UNTRACKED
    }

    record Order(
            UUID id,
            long controlPlanId,
            String itemCode,
            int planRevision,
            int quantity,
            BigDecimal torqueMin,
            BigDecimal torqueMax,
            OffsetDateTime releasedAt,
            String erpOrderNumber) {
        Result recordResult(UUID requestId, BigDecimal torque, OffsetDateTime completedAt) {
            boolean passed = torque.compareTo(torqueMin) >= 0 && torque.compareTo(torqueMax) <= 0;
            return new Result(
                    id,
                    requestId,
                    itemCode,
                    torque.setScale(3),
                    passed ? quantity : 0,
                    passed ? 0 : quantity,
                    completedAt.truncatedTo(ChronoUnit.MICROS));
        }
    }

    record Result(
            UUID workOrderId,
            UUID requestId,
            String itemCode,
            BigDecimal torque,
            int goodQuantity,
            int badQuantity,
            OffsetDateTime completedAt) {
        boolean isReplayOf(UUID id, BigDecimal measuredTorque) {
            return requestId.equals(id) && torque.compareTo(measuredTorque) == 0;
        }
    }

    record GridRow(
            UUID id,
            String itemCode,
            int planRevision,
            int quantity,
            OffsetDateTime releasedAt,
            boolean completed,
            OffsetDateTime completedAt,
            String erpStatus,
            String erpOrderNumber) {}

    record Detail(Order order, Result result, ErpOutbox.Delivery erp, boolean erpPublishing) {}

    record Receipt(Order order, boolean created) {}

    private final ControlPlanRepository plans;
    private final JdbcClient db;
    private final ErpOutbox outbox;
    private final TransactionTemplate intakeTransaction;

    WorkOrders(
            ControlPlanRepository plans,
            JdbcClient db,
            ErpOutbox outbox,
            PlatformTransactionManager transactionManager) {
        this.plans = plans;
        this.db = db;
        this.outbox = outbox;
        this.intakeTransaction = new TransactionTemplate(transactionManager);
    }

    Receipt receive(String erpOrderNumber, String itemCode, int quantity) {
        var number = erpOrderNumber.strip();
        var item = itemCode.strip();
        try {
            return intakeTransaction.execute(status -> findErpOrder(number)
                    .map(order -> replay(order, item, quantity))
                    .orElseGet(() -> new Receipt(insertErpOrder(number, item, quantity), true)));
        } catch (DuplicateKeyException duplicate) {
            // A concurrent insert won the unique key. Read it after rolling back this insert.
            return findErpOrder(number)
                    .map(order -> replay(order, item, quantity))
                    .orElseThrow(() -> duplicate);
        }
    }

    private Optional<Order> findErpOrder(String erpOrderNumber) {
        return db.sql("select * from work_order where erp_order_number = :number")
                .param("number", erpOrderNumber)
                .query(Order.class)
                .optional();
    }

    private Receipt replay(Order order, String itemCode, int quantity) {
        if (!order.itemCode().equals(itemCode) || order.quantity() != quantity) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "같은 ERP 주문번호에 다른 품목 또는 수량이 등록돼 있습니다.");
        }
        return new Receipt(order, false);
    }

    private Order insertErpOrder(String erpOrderNumber, String itemCode, int quantity) {
        var plan = plans.findFirstByItemCodeAndStatusOrderByRevisionDesc(itemCode, ControlPlan.Status.APPROVED)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.CONFLICT, "해당 품목의 승인된 관리계획서를 찾을 수 없습니다."));
        // 이름이 아닌 특성 코드로 찾는다. 이 예제는 토크 하나로 지시 수량 전체를 판정한다.
        var torque = plan.pointsOf(ControlPoint.Characteristic.TORQUE);
        if (torque.size() != 1) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "토크(TORQUE) 기준이 하나인 관리계획서가 필요합니다.");
        }

        var order = new Order(
                UUID.randomUUID(),
                plan.id,
                plan.itemCode,
                plan.revision,
                quantity,
                torque.get(0).lowerLimit,
                torque.get(0).upperLimit,
                OffsetDateTime.now(ZoneOffset.UTC).truncatedTo(ChronoUnit.MICROS),
                erpOrderNumber);
        db.sql("""
                insert into work_order (id, control_plan_id, item_code, plan_revision, quantity,
                                        torque_min, torque_max, released_at, erp_order_number)
                values (:id, :controlPlanId, :itemCode, :planRevision, :quantity,
                        :torqueMin, :torqueMax, :releasedAt, :erpOrderNumber)
                """).paramSource(order).update();
        return order;
    }

    @Transactional
    Result complete(UUID id, UUID requestId, BigDecimal torque) {
        // Serialize completion per order. The result's primary key also protects the invariant at the DB.
        var order = db.sql("select * from work_order where id = :id for update")
                .param("id", id)
                .query(Order.class)
                .optional()
                .orElseThrow(WorkOrders::missingOrder);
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

    MesPage<GridRow> page(String itemCode, ErpFilter erp, GridSort sort, SortDirection direction, int page) {
        var item = itemCode.strip();
        var itemCondition = item.isEmpty() ? "" : " and w.item_code = :item";
        var erpCondition = switch (erp) {
            case ALL -> "";
            case UNTRACKED -> " and e.status is null";
            default -> " and e.status = :erp";
        };
        var nulls = sort == GridSort.COMPLETED_AT ? " nulls last" : "";
        var query = db.sql(ORDER_LIST + "where 1 = 1" + itemCondition + erpCondition
                + """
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
                .param("id", id)
                .query(Order.class)
                .optional()
                .orElseThrow(WorkOrders::missingOrder);
        var result = result(id);
        return new Detail(order, result, result == null ? null : outbox.delivery(id), outbox.publishing());
    }

    List<Result> history(String itemCode, OffsetDateTime since, int limit) {
        return db.sql("""
                select work_order_id, request_id, item_code, torque, good_quantity, bad_quantity, completed_at
                from production_result
                where item_code = :itemCode and completed_at >= :since
                order by completed_at desc, work_order_id desc
                limit :limit
                """)
                .param("itemCode", itemCode)
                .param("since", since)
                .param("limit", limit)
                .query(Result.class)
                .list();
    }

    private Result result(UUID id) {
        return db.sql("select * from production_result where work_order_id = :id")
                .param("id", id)
                .query(Result.class)
                .optional()
                .orElse(null);
    }

    private static ResponseStatusException missingOrder() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "작업지시를 찾을 수 없습니다.");
    }
}
