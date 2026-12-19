package com.fms.hr_crm.ai.api;

import com.fms.hr_crm.ai.leads.LeadScoringService;
import com.fms.hr_crm.common.api.ai.LeadFacts;
import com.fms.hr_crm.common.api.ai.LeadInsight;
import com.fms.hr_crm.common.api.ai.LeadInsightApi;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/** The ai module's side of {@link LeadInsightApi}. */
@Component
@RequiredArgsConstructor
public class LeadInsightAdapter implements LeadInsightApi {

    private final LeadScoringService scoring;

    @Override
    public boolean enabled() {
        return scoring.available();
    }

    @Override
    public LeadInsight score(LeadFacts facts) {
        return scoring.score(facts);
    }
}
