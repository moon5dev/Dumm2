package dev.moon5.dumm2.board;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.stereotype.Component;

@Component
class AttachmentMetrics {
    static final String NAME = "dumm2.board.attachment.transfer";

    private final Counter uploads;
    private final Counter downloads;

    AttachmentMetrics(MeterRegistry registry) {
        uploads = Counter.builder(NAME)
                .baseUnit("bytes")
                .description("Bytes committed on upload or prepared for a successful download")
                .tag("direction", "upload")
                .register(registry);
        downloads = Counter.builder(NAME)
                .baseUnit("bytes")
                .description("Bytes committed on upload or prepared for a successful download")
                .tag("direction", "download")
                .register(registry);
    }

    void uploaded(long bytes) {
        uploads.increment((double) bytes);
    }

    void downloadPrepared(long bytes) {
        downloads.increment((double) bytes);
    }
}
