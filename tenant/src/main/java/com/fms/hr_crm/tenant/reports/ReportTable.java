package com.fms.hr_crm.tenant.reports;

import java.time.LocalDate;
import java.util.List;

/** A report's result: a title, the period it covers, column names and rows of plain values (text or numbers). */
public record ReportTable(String report, String title, String description, LocalDate from, LocalDate to,
                          List<String> columns, List<List<Object>> rows) {
}
