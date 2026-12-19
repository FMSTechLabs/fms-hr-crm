package com.fms.hr_crm.tenant.timeline;

import com.fms.hr_crm.tenant.exception.ResourceNotFoundException;
import com.fms.hr_crm.tenant.repository.ClientRepository;
import com.fms.hr_crm.tenant.repository.LeadRepository;
import com.fms.hr_crm.tenant.repository.PropertyRepository;
import com.fms.hr_crm.tenant.security.RecordAccess;
import com.fms.hr_crm.tenant.security.TenantUser;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.UUID;

/**
 * Whether a person may see a lead, client or property: they need the record type's view permission, and the record
 * must be within their data scope (own, team or all). A record they may not see is reported as not found.
 */
@Component
@RequiredArgsConstructor
public class RecordVisibility {

    private final LeadRepository leads;
    private final ClientRepository clients;
    private final PropertyRepository properties;
    private final RecordAccess recordAccess;

    public record VisibleRecord(RecordType type, UUID id, String title, UUID assigneeId, LocalDateTime createdAt) {
    }

    public VisibleRecord require(TenantUser user, RecordType type, UUID id) {
        if (!user.can(type.view())) {
            throw new AccessDeniedException("Needs " + type.view());
        }
        var tenantId = user.getTenantId();
        var record = switch (type) {
            case LEAD -> leads.findByIdAndTenantId(id, tenantId)
                    .map(l -> new VisibleRecord(type, id, name(l.getFirstName(), l.getLastName()), l.getAssignedAgentId(), l.getCreatedAt()));
            case CLIENT -> clients.findByIdAndTenantId(id, tenantId)
                    .map(c -> new VisibleRecord(type, id, name(c.getFirstName(), c.getLastName()), c.getAssignedAgentId(), c.getCreatedAt()));
            case PROPERTY -> properties.findByIdAndTenantId(id, tenantId)
                    .map(p -> new VisibleRecord(type, id, p.getTitle(), p.getAssignedAgentId(), p.getCreatedAt()));
        };
        return record.filter(r -> recordAccess.canSee(user, r.assigneeId()))
                .orElseThrow(() -> new ResourceNotFoundException(label(type), id));
    }

    private static String label(RecordType type) {
        return type.name().charAt(0) + type.name().substring(1).toLowerCase();
    }

    static String name(String first, String last) {
        return ((first == null ? "" : first) + " " + (last == null ? "" : last)).strip();
    }
}
