package dev.moon5.dumm2.mes;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Component
class ErpOutbox {
    static final int MAX_ATTEMPTS = 3;

    record Delivery(UUID id, String status, int attempts, String lastError) {}

    private record Candidate(UUID id, UUID workOrderId, int attempts) {}

    record Claim(UUID id, UUID token, int attempts, String erpOrderNumber, WorkOrders.Result result) {}

    private static final Logger log = LoggerFactory.getLogger(ErpOutbox.class);

    private final JdbcClient db;
    private final boolean publishing;

    ErpOutbox(JdbcClient db, @Value("${dumm2.erp.enabled:false}") boolean publishing) {
        this.db = db;
        this.publishing = publishing;
        if (!publishing) {
            // 실적은 계속 Outbox에 쌓이지만 이 인스턴스는 ERP로 보내지 않는다. 화면에서도 같은 사실을 알린다.
            log.warn(
                    "ERP publisher is disabled (dumm2.erp.enabled=false); completed results stay PENDING in the outbox");
        }
    }

    /** 이 인스턴스가 Outbox를 읽어 ERP로 발송하는지 여부. */
    boolean publishing() {
        return publishing;
    }

    void enqueue(WorkOrders.Result result) {
        db.sql("""
                insert into erp_outbox (id, work_order_id, status, available_at)
                values (:id, :orderId, 'PENDING', :now)
                """)
                .param("id", UUID.randomUUID())
                .param("orderId", result.workOrderId())
                .param("now", result.completedAt())
                .update();
    }

    Delivery delivery(UUID orderId) {
        return db.sql("select id, status, attempts, last_error from erp_outbox where work_order_id = :id")
                .param("id", orderId)
                .query(Delivery.class)
                .optional()
                .orElse(null);
    }

    @Transactional
    Optional<Claim> claim() {
        var now = now();
        var candidate =
                db.sql("""
                select id, work_order_id, attempts
                from erp_outbox
                where status in ('PENDING', 'SENDING') and available_at <= :now
                order by available_at, id
                limit 1 for update skip locked
                """).param("now", now).query(Candidate.class).optional().orElse(null);
        if (candidate == null) {
            return Optional.empty();
        }
        if (candidate.attempts() >= MAX_ATTEMPTS) {
            db.sql(
                            "update erp_outbox set status = 'FAILED', lease_token = null, last_error = 'Lease expired' where id = :id")
                    .param("id", candidate.id())
                    .update();
            return Optional.empty();
        }

        var token = UUID.randomUUID();
        db.sql("""
                update erp_outbox set status = 'SENDING', attempts = attempts + 1,
                    lease_token = :token, available_at = :expires where id = :id
                """)
                .param("token", token)
                .param("expires", now.plusSeconds(30))
                .param("id", candidate.id())
                .update();
        var result = db.sql("select * from production_result where work_order_id = :id")
                .param("id", candidate.workOrderId())
                .query(WorkOrders.Result.class)
                .single();
        var erpOrderNumber = db.sql("select erp_order_number from work_order where id = :id")
                .param("id", candidate.workOrderId())
                .query(String.class)
                .optional()
                .orElse(null);
        return Optional.of(new Claim(candidate.id(), token, candidate.attempts() + 1, erpOrderNumber, result));
    }

    boolean sent(Claim claim) {
        return finish(claim, "SENT", null, now());
    }

    boolean failed(Claim claim, String error) {
        var status = claim.attempts() >= MAX_ATTEMPTS ? "FAILED" : "PENDING";
        return finish(claim, status, error, now().plusSeconds(1L << (claim.attempts() - 1)));
    }

    void retry(UUID orderId) {
        int updated = db.sql("""
                update erp_outbox set status = 'PENDING', attempts = 0, available_at = :now,
                    last_error = null, lease_token = null
                where work_order_id = :id and status = 'FAILED'
                """).param("now", now()).param("id", orderId).update();
        if (updated == 0) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "실패 상태인 전송만 재처리할 수 있습니다.");
        }
    }

    private boolean finish(Claim claim, String status, String error, OffsetDateTime availableAt) {
        return db.sql("""
                update erp_outbox set status = :status, last_error = :error,
                    available_at = :availableAt, lease_token = null
                where id = :id and lease_token = :token
                """)
                        .param("status", status)
                        .param("error", error)
                        .param("availableAt", availableAt)
                        .param("id", claim.id())
                        .param("token", claim.token())
                        .update()
                == 1;
    }

    private static OffsetDateTime now() {
        return OffsetDateTime.now(ZoneOffset.UTC);
    }
}
