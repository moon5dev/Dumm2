package dev.moon5.dumm2.mes;

import java.time.LocalDate;

import io.micrometer.observation.Observation;
import io.micrometer.observation.ObservationRegistry;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/mes/reports/daily-production")
class DailyProductionReportController {
    private final DailyProductionReports reports;
    private final ObservationRegistry observations;

    DailyProductionReportController(DailyProductionReports reports, ObservationRegistry observations) {
        this.reports = reports;
        this.observations = observations;
    }

    @GetMapping
    DailyProductionReports.Summary summary(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            @RequestParam(defaultValue = "") @Size(max = 255) String itemCode) {
        return Observation.createNotStarted("mes.daily-production.summary", observations)
                .observe(() -> reports.summary(date, itemCode));
    }

    @GetMapping("/orders")
    MesPage<DailyProductionReports.OrderRow> orders(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            @RequestParam(defaultValue = "") @Size(max = 255) String itemCode,
            @RequestParam(defaultValue = "ALL") DailyProductionReports.ResultFilter result,
            @RequestParam(defaultValue = "COMPLETED_AT") DailyProductionReports.OrderSort sort,
            @RequestParam(defaultValue = "DESC") SortDirection direction,
            @RequestParam(defaultValue = "0") @Min(0) @Max(MesPage.MAX_PAGE) int page) {
        return Observation.createNotStarted("mes.daily-production.orders", observations)
                .observe(() -> reports.orders(date, itemCode, result, sort, direction, page));
    }
}
