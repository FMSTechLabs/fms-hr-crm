package com.fms.hr_crm.tenant.leads;

import com.fms.hr_crm.tenant.export.Csv;

import com.fms.hr_crm.tenant.model.entity.Lead;
import com.fms.hr_crm.tenant.repository.LeadRepository;
import com.fms.hr_crm.tenant.security.RecordAccess;
import com.fms.hr_crm.tenant.security.TenantUser;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.util.Comparator;
import java.util.List;

/** Exports the leads a person may see as CSV, with the same columns the import reads. */
@Service
@RequiredArgsConstructor
@Slf4j
public class LeadExportService {

    static final List<String> HEADER = List.of("First name", "Last name", "Email", "Phone", "Source", "Status",
            "Notes", "Created");

    private final LeadRepository leads;
    private final RecordAccess recordAccess;

    @Transactional(readOnly = true)
    public byte[] exportCsv(TenantUser user) {
        var visible = recordAccess.visibleAssignees(user)
                .map(ids -> leads.findAllByTenantIdAndAssignedAgentIdIn(user.getTenantId(), ids))
                .orElseGet(() -> leads.findAllByTenantId(user.getTenantId()));
        var out = new StringBuilder("\uFEFF").append(Csv.line(HEADER)); // BOM: Excel reads UTF-8 names correctly
        visible.stream()
                .sorted(Comparator.comparing(Lead::getCreatedAt, Comparator.nullsLast(Comparator.naturalOrder())))
                .forEach(l -> out.append(Csv.line(java.util.Arrays.asList(l.getFirstName(), l.getLastName(), l.getEmail(),
                        l.getPhone(), l.getSource(), l.getStatus(), l.getNotes(),
                        l.getCreatedAt() == null ? null : l.getCreatedAt().toLocalDate()))));
        log.info("{} leads exported by {} in tenant {}", visible.size(), user.getEmail(), user.getTenantId());
        return out.toString().getBytes(StandardCharsets.UTF_8);
    }
}
