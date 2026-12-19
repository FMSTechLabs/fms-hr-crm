package com.fms.hr_crm.tenant.leads;

import com.fms.hr_crm.tenant.export.Csv;

import com.fms.hr_crm.tenant.account.TenantAuditRecorder;
import com.fms.hr_crm.tenant.model.entity.Lead;
import com.fms.hr_crm.tenant.model.enums.LeadStatus;
import com.fms.hr_crm.tenant.repository.LeadRepository;
import com.fms.hr_crm.tenant.security.TenantUser;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Imports leads from a CSV file. Columns are found by their header (first name, last name, email, phone, source,
 * status, notes; spaces, case and underscores do not matter). A lead that matches an existing one by email or phone
 * is skipped unless asked otherwise. A preview checks everything and saves nothing.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class LeadImportService {

    public static final int MAX_ROWS = 5000;
    public static final int MAX_BYTES = 2 * 1024 * 1024;

    private final LeadRepository leads;
    private final LeadAssignees assignees;
    private final TenantAuditRecorder audit;

    public enum Duplicates { SKIP, CREATE }

    public record RowProblem(int line, String message) {
    }

    public record ImportReport(boolean preview, int rows, int created, int duplicates, int failed,
                               List<RowProblem> problems) {
    }

    private static final Map<String, String> HEADERS = Map.ofEntries(
            Map.entry("firstname", "firstName"), Map.entry("first", "firstName"), Map.entry("name", "firstName"),
            Map.entry("lastname", "lastName"), Map.entry("last", "lastName"), Map.entry("surname", "lastName"),
            Map.entry("email", "email"), Map.entry("emailaddress", "email"),
            Map.entry("phone", "phone"), Map.entry("mobile", "phone"), Map.entry("phonenumber", "phone"),
            Map.entry("source", "source"), Map.entry("status", "status"), Map.entry("notes", "notes"),
            Map.entry("note", "notes"));

    @Transactional
    public ImportReport importCsv(TenantUser user, byte[] file, boolean preview, Duplicates duplicates, UUID agentId) {
        var tenantId = user.getTenantId();
        if (file == null || file.length == 0) {
            throw new IllegalArgumentException("The file is empty");
        }
        if (file.length > MAX_BYTES) {
            throw new IllegalArgumentException("The file is larger than 2 MB");
        }
        // the chosen colleague; otherwise the importer when they have a profile here; otherwise unassigned
        UUID assignee;
        if (agentId != null) {
            if (!agentId.equals(user.getUserId()) && !user.can(com.fms.hr_crm.common.security.Permission.LEADS_ASSIGN)) {
                throw new org.springframework.security.access.AccessDeniedException("Giving leads to others needs LEADS_ASSIGN");
            }
            assignees.requireActive(tenantId, agentId);
            assignee = agentId;
        } else {
            assignee = assignees.isActive(tenantId, user.getUserId()) ? user.getUserId() : null;
        }

        var rows = Csv.parse(new String(file, StandardCharsets.UTF_8));
        if (rows.isEmpty()) {
            throw new IllegalArgumentException("The file has no header row");
        }
        if (rows.size() - 1 > MAX_ROWS) {
            throw new IllegalArgumentException("At most " + MAX_ROWS + " leads can be imported at once");
        }
        var columns = columns(rows.get(0));
        if (!columns.containsKey("firstName")) {
            throw new IllegalArgumentException("A 'First name' column is needed");
        }

        Set<String> emails = new HashSet<>();
        Set<String> phones = new HashSet<>();
        for (var lead : leads.findAllByTenantId(tenantId)) {
            addKeys(emails, phones, LeadKeys.email(lead), LeadKeys.phone(lead));
        }

        var problems = new ArrayList<RowProblem>();
        var toSave = new ArrayList<Lead>();
        int duplicateCount = 0;
        for (int i = 1; i < rows.size(); i++) {
            int line = i + 1;
            var values = values(columns, rows.get(i));
            var firstName = values.get("firstName");
            if (firstName == null) {
                problems.add(new RowProblem(line, "First name is missing"));
                continue;
            }
            LeadStatus status;
            try {
                status = values.get("status") == null ? LeadStatus.NEW
                        : LeadStatus.valueOf(values.get("status").toUpperCase(Locale.ROOT).replace(' ', '_'));
            } catch (IllegalArgumentException e) {
                problems.add(new RowProblem(line, "Unknown status '" + values.get("status") + "'"));
                continue;
            }
            var email = values.get("email");
            if (email != null && !email.matches("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$")) {
                problems.add(new RowProblem(line, "'" + email + "' is not an email address"));
                continue;
            }
            var emailKey = LeadKeys.email(email);
            var phoneKey = LeadKeys.phone(values.get("phone"));
            boolean duplicate = (emailKey != null && emails.contains(emailKey)) || (phoneKey != null && phones.contains(phoneKey));
            if (duplicate) {
                duplicateCount++;
                if (duplicates == Duplicates.SKIP) {
                    problems.add(new RowProblem(line, "Skipped: a lead with this email or phone already exists"));
                    continue;
                }
            }
            addKeys(emails, phones, emailKey, phoneKey);
            toSave.add(Lead.builder().tenantId(tenantId).firstName(cut(firstName, 255))
                    .lastName(cut(values.get("lastName"), 255)).email(cut(email, 255)).phone(cut(values.get("phone"), 50))
                    .source(cut(values.get("source") == null ? "Import" : values.get("source"), 255)).status(status)
                    .notes(values.get("notes")).assignedAgentId(assignee).build());
        }
        int failed = (int) problems.stream().filter(p -> !p.message().startsWith("Skipped")).count();
        if (!preview && !toSave.isEmpty()) {
            leads.saveAll(toSave);
            audit.record(tenantId, "LEADS_IMPORTED", toSave.size() + " leads imported from a file");
            log.info("{} leads imported in tenant {} ({} duplicates, {} failed)", toSave.size(), tenantId, duplicateCount, failed);
        }
        return new ImportReport(preview, rows.size() - 1, toSave.size(), duplicateCount, failed,
                problems.size() > 200 ? problems.subList(0, 200) : problems);
    }

    private static void addKeys(Set<String> emails, Set<String> phones, String email, String phone) {
        if (email != null) emails.add(email);
        if (phone != null) phones.add(phone);
    }

    private static Map<String, Integer> columns(List<String> header) {
        var columns = new HashMap<String, Integer>();
        for (int i = 0; i < header.size(); i++) {
            var key = header.get(i).toLowerCase(Locale.ROOT).replaceAll("[\\s_\\-]", "");
            var field = HEADERS.get(key);
            if (field != null) {
                columns.putIfAbsent(field, i);
            }
        }
        return columns;
    }

    private static Map<String, String> values(Map<String, Integer> columns, List<String> row) {
        var values = new HashMap<String, String>();
        columns.forEach((field, index) -> {
            if (index < row.size() && !row.get(index).isBlank()) {
                values.put(field, row.get(index).strip());
            }
        });
        return values;
    }

    private static String cut(String value, int max) {
        return value == null || value.length() <= max ? value : value.substring(0, max);
    }
}
