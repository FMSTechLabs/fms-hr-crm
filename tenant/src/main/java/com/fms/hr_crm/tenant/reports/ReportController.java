package com.fms.hr_crm.tenant.reports;

import com.fms.hr_crm.tenant.export.Csv;
import com.fms.hr_crm.tenant.export.XlsxWriter;
import com.fms.hr_crm.tenant.security.TenantUser;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/** The agency's reports, shown as tables or downloaded as CSV or Excel. */
@RestController
@RequestMapping("/api/tenant/admin/reports")
@RequiredArgsConstructor
public class ReportController {

    private final ReportService reports;

    public record ReportInfo(String id, String title, String description) {
    }

    @GetMapping
    public List<ReportInfo> list() {
        return Arrays.stream(ReportType.values()).map(t -> new ReportInfo(t.name(), t.title(), t.description())).toList();
    }

    @GetMapping("/{report}")
    public ReportTable run(@AuthenticationPrincipal TenantUser user, @PathVariable String report,
                           @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                           @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return reports.run(user, ReportType.parse(report), from, to);
    }

    @GetMapping("/{report}/export")
    public ResponseEntity<byte[]> export(@AuthenticationPrincipal TenantUser user, @PathVariable String report,
                                         @RequestParam(defaultValue = "csv") String format,
                                         @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                                         @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        var table = reports.run(user, ReportType.parse(report), from, to);
        var name = table.report().toLowerCase(Locale.ROOT).replace('_', '-') + "-" + table.from() + "-to-" + table.to();
        return switch (format.toLowerCase(Locale.ROOT)) {
            case "csv" -> {
                var out = new StringBuilder("\uFEFF").append(Csv.line(table.columns()));
                table.rows().forEach(r -> out.append(Csv.line(r)));
                yield file(name + ".csv", new MediaType("text", "csv", StandardCharsets.UTF_8),
                        out.toString().getBytes(StandardCharsets.UTF_8));
            }
            case "xlsx" -> file(name + ".xlsx", MediaType.parseMediaType(XlsxWriter.CONTENT_TYPE),
                    XlsxWriter.write(table.title(), table.columns(), table.rows()));
            default -> throw new IllegalArgumentException("Choose csv or xlsx");
        };
    }

    private static ResponseEntity<byte[]> file(String name, MediaType type, byte[] body) {
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + name + "\"")
                .contentType(type)
                .body(body);
    }
}
