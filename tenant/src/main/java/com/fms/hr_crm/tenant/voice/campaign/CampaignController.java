package com.fms.hr_crm.tenant.voice.campaign;

import com.fms.hr_crm.tenant.security.TenantUser;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/** AI calling campaigns of the signed-in agency. */
@RestController
@RequestMapping("/api/tenant/voice/campaigns")
@RequiredArgsConstructor
@PreAuthorize("hasAuthority('AI_SETTINGS_MANAGE')")
public class CampaignController {

    private final CampaignService campaigns;

    @GetMapping
    public List<CampaignViews.Campaign> list(@AuthenticationPrincipal TenantUser user) {
        return campaigns.list(user);
    }

    @PostMapping("/preview")
    public CampaignViews.Preview preview(@AuthenticationPrincipal TenantUser user, @RequestBody(required = false) CampaignFilter filter) {
        return campaigns.preview(user, filter);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public CampaignViews.Campaign create(@AuthenticationPrincipal TenantUser user, @RequestBody CampaignViews.CreateRequest request) {
        return campaigns.create(user, request);
    }

    @GetMapping("/{id}")
    public CampaignViews.Campaign get(@AuthenticationPrincipal TenantUser user, @PathVariable UUID id) {
        return campaigns.get(user, id);
    }

    @GetMapping("/{id}/leads")
    public List<CampaignViews.Lead> leads(@AuthenticationPrincipal TenantUser user, @PathVariable UUID id) {
        return campaigns.leads(user, id);
    }

    @PostMapping({"/{id}/start", "/{id}/resume"})
    public CampaignViews.Campaign start(@AuthenticationPrincipal TenantUser user, @PathVariable UUID id) {
        return campaigns.start(user, id);
    }

    @PostMapping("/{id}/pause")
    public CampaignViews.Campaign pause(@AuthenticationPrincipal TenantUser user, @PathVariable UUID id) {
        return campaigns.pause(user, id);
    }

    @PostMapping("/{id}/stop")
    public CampaignViews.Campaign stop(@AuthenticationPrincipal TenantUser user, @PathVariable UUID id) {
        return campaigns.stop(user, id);
    }
}
