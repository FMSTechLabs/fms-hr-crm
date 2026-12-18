package com.fms.hr_crm.tenant.security;

import com.fms.hr_crm.tenant.model.enums.UserStatus;
import com.fms.hr_crm.tenant.repository.TenantUserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.HashSet;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Record-level rule: whose records a user may see, by their {@link com.fms.hr_crm.tenant.model.enums.DataScope}.
 * Records are matched on the user they are assigned to (the login id).
 */
@Component
@RequiredArgsConstructor
public class RecordAccess {

    private final TenantUserRepository users;

    /**
     * The users whose records the caller may see, or empty when the caller sees every record of the tenant.
     * TEAM includes the caller and everyone in their team; OWN only the caller.
     */
    public Optional<Set<UUID>> visibleAssignees(TenantUser user) {
        return switch (user.getDataScope()) {
            case ALL -> Optional.empty();
            case OWN -> Optional.of(Set.of(user.getUserId()));
            case TEAM -> Optional.of(team(user));
        };
    }

    /** Whether the caller may see a record assigned to {@code assigneeId} (null means unassigned). */
    public boolean canSee(TenantUser user, UUID assigneeId) {
        return visibleAssignees(user).map(ids -> assigneeId != null && ids.contains(assigneeId)).orElse(true);
    }

    private Set<UUID> team(TenantUser user) {
        var ids = new HashSet<UUID>();
        ids.add(user.getUserId());
        var teamId = user.getAccess().teamId();
        if (teamId != null) {
            users.findAllByTenantIdAndTeamIdAndStatusNot(user.getTenantId(), teamId, UserStatus.DELETED).stream()
                    .map(com.fms.hr_crm.tenant.model.entity.TenantUser::getAuthUserId)
                    .filter(Objects::nonNull)
                    .forEach(ids::add);
        }
        return ids;
    }
}
