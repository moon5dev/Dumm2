package dev.moon5.dumm2.mes;

import io.micrometer.observation.Observation;
import io.micrometer.observation.ObservationRegistry;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.NestedExceptionUtils;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

@Component
@EnableScheduling
@ConditionalOnProperty(name = "dumm2.erp.enabled", havingValue = "true")
class ErpPublisher {
    private static final Logger log = LoggerFactory.getLogger(ErpPublisher.class);

    record ProductionCompleted(UUID eventId, String eventType, String erpOrderNumber, WorkOrders.Result result) {}

    private final ErpOutbox outbox;
    private final RestClient erp;
    private final ObservationRegistry observations;

    ErpPublisher(
            ErpOutbox outbox,
            RestClient.Builder builder,
            ObservationRegistry observations,
            @Value("${dumm2.erp.base-url}") String baseUrl) {
        this.outbox = outbox;
        this.observations = observations;
        var client = HttpClient.newBuilder()
                .version(HttpClient.Version.HTTP_1_1)
                .connectTimeout(Duration.ofSeconds(2))
                .build();
        var requests = new JdkClientHttpRequestFactory(client);
        requests.setReadTimeout(Duration.ofSeconds(2));
        erp = builder.baseUrl(baseUrl).requestFactory(requests).build();
    }

    @Scheduled(fixedDelayString = "${dumm2.erp.poll-delay:1000}")
    void poll() {
        outbox.claim()
                .ifPresent(claim -> Observation.createNotStarted("mes.erp.publish", observations)
                        .observe(() -> publish(claim)));
    }

    private void publish(ErpOutbox.Claim claim) {
        // The DB claim commits before network I/O. Retries reuse the same external idempotency key.
        HttpStatusCode status;
        try {
            status = erp.post()
                    .uri("/production-results")
                    .contentType(MediaType.APPLICATION_JSON)
                    .header("Idempotency-Key", claim.id().toString())
                    .body(new ProductionCompleted(
                            claim.id(), "production.completed", claim.erpOrderNumber(), claim.result()))
                    .exchange((request, response) -> response.getStatusCode());
        } catch (RestClientException error) {
            fail(
                    claim,
                    NestedExceptionUtils.getMostSpecificCause(error).getClass().getSimpleName());
            return;
        }
        if (!status.is2xxSuccessful()) {
            fail(claim, "HTTP " + status.value());
            return;
        }

        if (outbox.sent(claim)) {
            log.atInfo()
                    .addKeyValue("eventId", claim.id())
                    .addKeyValue("attempt", claim.attempts())
                    .log("ERP result delivered");
        }
    }

    private void fail(ErpOutbox.Claim claim, String reason) {
        if (outbox.failed(claim, reason)) {
            log.atWarn()
                    .addKeyValue("eventId", claim.id())
                    .addKeyValue("attempt", claim.attempts())
                    .addKeyValue("reason", reason)
                    .log("ERP result delivery failed");
        }
    }
}
