package com.fms.hr_crm.tenant.voice.analytics;

import com.fms.hr_crm.tenant.security.TenantUser;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;

/** The AI calling dashboard figures. */
@RestController
@RequiredArgsConstructor
public class VoiceAnalyticsController {

    private final VoiceAnalyticsService analytics;

    @GetMapping("/api/tenant/voice/calls/analytics")
    @PreAuthorize("hasAuthority('AI_CALLS_VIEW')")
    public VoiceAnalytics summary(@AuthenticationPrincipal TenantUser user,
                                  @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                                  @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return analytics.summary(user, from, to);
    }
}
