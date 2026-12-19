package com.fms.hr_crm.tenant.timeline;

import com.fms.hr_crm.tenant.model.dto.response.NoteResponse;
import com.fms.hr_crm.tenant.security.TenantUser;
import com.fms.hr_crm.tenant.service.NoteService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/** The activity timeline of a lead, client or property, and notes for read-only users. */
@RestController
@RequiredArgsConstructor
public class ActivityController {

    private final ActivityTimelineService timelineService;
    private final NoteService noteService;

    @GetMapping({"/api/tenant/agent/timeline", "/api/tenant/viewer/timeline"})
    public List<TimelineEntry> timeline(@AuthenticationPrincipal TenantUser user, @RequestParam String entityType,
                                        @RequestParam UUID entityId) {
        return timelineService.timeline(user, RecordType.parse(entityType), entityId);
    }

    @GetMapping("/api/tenant/viewer/notes")
    public List<NoteResponse> notes(@AuthenticationPrincipal TenantUser user, @RequestParam String entityType,
                                    @RequestParam UUID entityId) {
        return noteService.listNotes(user, entityType, entityId);
    }
}
