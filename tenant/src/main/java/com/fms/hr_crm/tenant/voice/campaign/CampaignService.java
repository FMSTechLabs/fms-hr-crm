package com.fms.hr_crm.tenant.voice.campaign;

import com.fms.hr_crm.tenant.account.TenantAuditRecorder;
import com.fms.hr_crm.tenant.billing.PlanGuard;
import com.fms.hr_crm.tenant.model.entity.Lead;
import com.fms.hr_crm.tenant.repository.LeadRepository;
import com.fms.hr_crm.tenant.security.RecordAccess;
import com.fms.hr_crm.tenant.security.TenantUser;
import com.fms.hr_crm.tenant.voice.compliance.SuppressedNumberRepository;
import com.fms.hr_crm.tenant.voice.exception.VoiceCallConflictException;
import com.fms.hr_crm.tenant.voice.exception.VoiceResourceNotFoundException;
import com.fms.hr_crm.tenant.voice.provider.model.PhoneNumbers;
import com.fms.hr_crm.tenant.voice.repository.VoiceProviderConfigRepository;
import com.fms.hr_crm.tenant.voice.service.calls.PhoneNumberNormalizer;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Creating and controlling AI calling campaigns. The lead list is fixed when the campaign is created, and each lead
 * is checked then (phone, do not call, do-not-call list) and again just before its call.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class CampaignService {

    static final int MAX_LEADS = 2000;
    static final int PREVIEW_SKIPPED = 50;

    private final VoiceCampaignRepository campaigns;
    private final VoiceCampaignLeadRepository campaignLeads;
    private final LeadRepository leads;
    private final SuppressedNumberRepository suppressed;
    private final VoiceProviderConfigRepository providers;
    private final PhoneNumberNormalizer phones;
    private final RecordAccess access;
    private final PlanGuard planGuard;
    private final TenantAuditRecorder audit;
    private final Clock clock;

    private record Checked(Lead lead, String phone, String skipReason) {
    }

    @Transactional(readOnly = true)
    public CampaignViews.Preview preview(TenantUser user, CampaignFilter filter) {
        var checked = select(user, filter);
        var skipped = checked.stream().filter(c -> c.skipReason() != null).toList();
        return new CampaignViews.Preview(checked.size(), checked.size() - skipped.size(),
                skipped.stream().limit(PREVIEW_SKIPPED).map(c -> new CampaignViews.Skipped(c.lead().getId(), name(c.lead()), c.skipReason())).toList());
    }

    @Transactional
    public CampaignViews.Campaign create(TenantUser user, CampaignViews.CreateRequest request) {
        var name = request.name() == null ? "" : request.name().strip();
        if (name.isEmpty() || name.length() > 150) {
            throw new IllegalArgumentException("Give the campaign a name of up to 150 characters");
        }
        int concurrency = between(request.maxConcurrentCalls(), 2, 1, 10, "Calls at the same time");
        int attempts = between(request.maxAttempts(), 2, 1, 5, "Attempts per lead");
        int retry = between(request.retryAfterMinutes(), 120, 15, 1440, "Minutes between attempts");
        if (request.providerConfigId() != null
                && providers.findByIdAndTenantId(request.providerConfigId(), user.getTenantId()).isEmpty()) {
            throw new VoiceResourceNotFoundException("Voice provider configuration", request.providerConfigId());
        }
        var checked = select(user, request.filter());
        if (checked.isEmpty()) {
            throw new IllegalArgumentException("No leads match; change the filter or select leads first");
        }
        if (checked.size() > MAX_LEADS) {
            throw new IllegalArgumentException("A campaign can have at most " + MAX_LEADS + " leads; " + checked.size() + " match");
        }
        var description = request.description() == null || request.description().isBlank() ? null : request.description().strip();
        var campaign = campaigns.save(VoiceCampaign.builder()
                .tenantId(user.getTenantId())
                .name(name)
                .description(description != null && description.length() > 1000 ? description.substring(0, 1000) : description)
                .providerConfigId(request.providerConfigId())
                .status(CampaignStatus.DRAFT)
                .maxConcurrentCalls(concurrency)
                .maxAttempts(attempts)
                .retryAfterMinutes(retry)
                .scheduledStartAt(request.scheduledStartAt())
                .createdBy(user.getUserId())
                .build());
        campaignLeads.saveAll(checked.stream().map(c -> VoiceCampaignLead.builder()
                .tenantId(user.getTenantId())
                .campaignId(campaign.getId())
                .leadId(c.lead().getId())
                .phoneE164(c.phone())
                .status(c.skipReason() == null ? CampaignLeadStatus.PENDING : CampaignLeadStatus.SKIPPED)
                .skipReason(c.skipReason())
                .build()).toList());
        audit.record(user.getTenantId(), "CAMPAIGN_CREATED", "AI campaign '" + name + "' with " + checked.size() + " leads");
        log.info("Campaign {} created in tenant {} with {} leads", campaign.getId(), user.getTenantId(), checked.size());
        return view(campaign);
    }

    @Transactional(readOnly = true)
    public List<CampaignViews.Campaign> list(TenantUser user) {
        return campaigns.findAllByTenantIdOrderByCreatedAtDesc(user.getTenantId()).stream().map(this::view).toList();
    }

    @Transactional(readOnly = true)
    public CampaignViews.Campaign get(TenantUser user, UUID id) {
        return view(find(user, id));
    }

    @Transactional(readOnly = true)
    public List<CampaignViews.Lead> leads(TenantUser user, UUID id) {
        var campaign = find(user, id);
        var entries = campaignLeads.findAllByCampaignIdOrderByCreatedAtAsc(campaign.getId());
        Map<UUID, Lead> byId = leads.findAllById(entries.stream().map(VoiceCampaignLead::getLeadId).toList()).stream()
                .filter(l -> l.getTenantId().equals(user.getTenantId()))
                .collect(Collectors.toMap(Lead::getId, Function.identity()));
        return entries.stream().map(e -> new CampaignViews.Lead(e.getLeadId(),
                Optional.ofNullable(byId.get(e.getLeadId())).map(CampaignService::name).orElse("Deleted lead"),
                e.getPhoneE164() == null ? null : PhoneNumbers.mask(e.getPhoneE164()), e.getStatus(), e.getAttempts(),
                e.getNextAttemptAt(), e.getLastCallId(), e.getLastOutcome(), e.getSkipReason())).toList();
    }

    /** Starts a draft or resumes a paused campaign. */
    @Transactional
    public CampaignViews.Campaign start(TenantUser user, UUID id) {
        var campaign = find(user, id);
        if (campaign.getStatus() != CampaignStatus.DRAFT && campaign.getStatus() != CampaignStatus.PAUSED) {
            throw new VoiceCallConflictException("Only a draft or paused campaign can be started");
        }
        planGuard.requireFeature(user.getTenantId(), PlanGuard.AI_CALLING, "AI calling");
        if (campaignLeads.countByCampaignIdAndStatusIn(campaign.getId(),
                List.of(CampaignLeadStatus.PENDING, CampaignLeadStatus.CALLING)) == 0) {
            throw new VoiceCallConflictException("No lead in this campaign is left to call");
        }
        var resumed = campaign.getStatus() == CampaignStatus.PAUSED;
        campaign.setStatus(CampaignStatus.RUNNING);
        campaign.setPausedReason(null);
        if (campaign.getStartedAt() == null) {
            campaign.setStartedAt(clock.instant());
        }
        campaigns.save(campaign);
        audit.record(user.getTenantId(), resumed ? "CAMPAIGN_RESUMED" : "CAMPAIGN_STARTED", "AI campaign '" + campaign.getName() + "'");
        log.info("Campaign {} {} by {}", id, resumed ? "resumed" : "started", user.getUserId());
        return view(campaign);
    }

    @Transactional
    public CampaignViews.Campaign pause(TenantUser user, UUID id) {
        var campaign = find(user, id);
        if (campaign.getStatus() != CampaignStatus.RUNNING) {
            throw new VoiceCallConflictException("Only a running campaign can be paused");
        }
        campaign.setStatus(CampaignStatus.PAUSED);
        campaign.setPausedReason("Paused by a colleague. Calls already under way finish normally.");
        campaigns.save(campaign);
        audit.record(user.getTenantId(), "CAMPAIGN_PAUSED", "AI campaign '" + campaign.getName() + "'");
        log.info("Campaign {} paused by {}", id, user.getUserId());
        return view(campaign);
    }

    /** Stops for good: no further calls. Calls already under way finish normally. */
    @Transactional
    public CampaignViews.Campaign stop(TenantUser user, UUID id) {
        var campaign = find(user, id);
        if (campaign.getStatus().finished()) {
            throw new VoiceCallConflictException("This campaign has already ended");
        }
        campaign.setStatus(CampaignStatus.STOPPED);
        campaign.setFinishedAt(clock.instant());
        campaigns.save(campaign);
        audit.record(user.getTenantId(), "CAMPAIGN_STOPPED", "AI campaign '" + campaign.getName() + "'");
        log.info("Campaign {} stopped by {}", id, user.getUserId());
        return view(campaign);
    }

    private List<Checked> select(TenantUser user, CampaignFilter filter) {
        var f = filter == null ? new CampaignFilter(null, null, null, null, null, null) : filter;
        var visible = access.visibleAssignees(user);
        var pool = visible.map(ids -> leads.findAllByTenantIdAndAssignedAgentIdIn(user.getTenantId(), ids))
                .orElseGet(() -> leads.findAllByTenantId(user.getTenantId()));
        var ids = f.leadIds() == null || f.leadIds().isEmpty() ? null : new HashSet<>(f.leadIds());
        var interest = f.interestLevels() == null || f.interestLevels().isEmpty() ? null
                : f.interestLevels().stream().map(s -> s.toUpperCase(Locale.ROOT)).collect(Collectors.toSet());
        var source = f.source() == null || f.source().isBlank() ? null : f.source().strip();
        var result = new ArrayList<Checked>();
        for (var lead : pool) {
            if (ids != null && !ids.contains(lead.getId())) continue;
            if (f.statuses() != null && !f.statuses().isEmpty() && !f.statuses().contains(lead.getStatus())) continue;
            if (source != null && (lead.getSource() == null || !lead.getSource().strip().equalsIgnoreCase(source))) continue;
            if (interest != null && (lead.getInterestLevel() == null || !interest.contains(lead.getInterestLevel()))) continue;
            if (f.assignedAgentId() != null && !f.assignedAgentId().equals(lead.getAssignedAgentId())) continue;
            if (Boolean.TRUE.equals(f.neverCalled()) && lead.getAiCallCount() > 0) continue;
            result.add(check(user.getTenantId(), lead));
        }
        return result;
    }

    private Checked check(UUID tenantId, Lead lead) {
        var phone = phones.toE164(lead.getPhone()).orElse(null);
        String reason = null;
        if (phone == null) reason = "No valid phone number";
        else if (lead.isDoNotCall()) reason = "Marked do not call";
        else if (suppressed.existsByTenantIdAndPhoneE164(tenantId, phone)) reason = "On the do-not-call list";
        return new Checked(lead, phone, reason);
    }

    private VoiceCampaign find(TenantUser user, UUID id) {
        return campaigns.findByIdAndTenantId(id, user.getTenantId())
                .orElseThrow(() -> new VoiceResourceNotFoundException("Campaign", id));
    }

    private CampaignViews.Campaign view(VoiceCampaign c) {
        var id = c.getId();
        var counts = new CampaignViews.Counts(
                campaignLeads.countByCampaignIdAndStatusIn(id, List.of(CampaignLeadStatus.values())),
                campaignLeads.countByCampaignIdAndStatus(id, CampaignLeadStatus.PENDING),
                campaignLeads.countByCampaignIdAndStatus(id, CampaignLeadStatus.CALLING),
                campaignLeads.countByCampaignIdAndStatus(id, CampaignLeadStatus.DONE),
                campaignLeads.countByCampaignIdAndStatus(id, CampaignLeadStatus.SKIPPED),
                campaignLeads.countByCampaignIdAndStatus(id, CampaignLeadStatus.EXHAUSTED));
        return new CampaignViews.Campaign(id, c.getName(), c.getDescription(), c.getProviderConfigId(), c.getStatus(),
                c.getMaxConcurrentCalls(), c.getMaxAttempts(), c.getRetryAfterMinutes(), c.getScheduledStartAt(),
                c.getStartedAt(), c.getFinishedAt(), c.getPausedReason(), counts, c.getCreatedAt());
    }

    private static int between(Integer value, int fallback, int min, int max, String what) {
        int v = value == null ? fallback : value;
        if (v < min || v > max) {
            throw new IllegalArgumentException(what + " must be between " + min + " and " + max);
        }
        return v;
    }

    static String name(Lead lead) {
        return Objects.toString(lead.getFirstName(), "") + (lead.getLastName() == null || lead.getLastName().isBlank()
                ? "" : " " + lead.getLastName());
    }
}
