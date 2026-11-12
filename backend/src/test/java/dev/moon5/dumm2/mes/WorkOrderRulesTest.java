package dev.moon5.dumm2.mes;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class WorkOrderRulesTest {
    private static final UUID ORDER_ID = UUID.fromString("00000000-0000-0000-0000-000000000001");
    private static final UUID REQUEST_ID = UUID.fromString("00000000-0000-0000-0000-000000000002");
    private static final OffsetDateTime COMPLETED_AT = OffsetDateTime.parse("2026-01-01T00:01:00.123456789Z");

    private final WorkOrders.Order order = new WorkOrders.Order(
            ORDER_ID,
            1,
            "DM-100",
            1,
            100,
            new BigDecimal("0.300"),
            new BigDecimal("0.450"),
            OffsetDateTime.parse("2026-01-01T00:00:00Z"),
            null);

    @ParameterizedTest
    @CsvSource({"0.299, 0, 100", "0.300, 100, 0", "0.320, 100, 0", "0.450, 100, 0", "0.451, 0, 100"})
    void judgesWholeBatchAgainstInclusivePinnedBounds(String torque, int good, int bad) {
        var result = order.recordResult(REQUEST_ID, new BigDecimal(torque), COMPLETED_AT);

        assertThat(result.goodQuantity()).isEqualTo(good);
        assertThat(result.badQuantity()).isEqualTo(bad);
        assertThat(result.goodQuantity() + result.badQuantity()).isEqualTo(order.quantity());
    }

    @Test
    void normalizesResultToThePrecisionStoredByPostgres() {
        var result = order.recordResult(REQUEST_ID, new BigDecimal("0.32"), COMPLETED_AT);

        assertThat(result.torque()).isEqualTo(new BigDecimal("0.320"));
        assertThat(result.completedAt()).isEqualTo(OffsetDateTime.parse("2026-01-01T00:01:00.123456Z"));
    }

    @Test
    void identifiesReplayByRequestIdAndNumericMeasurement() {
        var result = order.recordResult(REQUEST_ID, new BigDecimal("0.320"), COMPLETED_AT);

        assertThat(result.isReplayOf(REQUEST_ID, new BigDecimal("0.32"))).isTrue();
        assertThat(result.isReplayOf(REQUEST_ID, new BigDecimal("0.321"))).isFalse();
        assertThat(result.isReplayOf(ORDER_ID, new BigDecimal("0.32"))).isFalse();
    }
}
