package com.fms.hr_crm.ai.leads;

import com.fms.hr_crm.ai.client.ClaudeApiClient;
import com.fms.hr_crm.common.api.ai.LeadFacts;
import com.fms.hr_crm.common.api.ai.LeadInsight;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Locale;
import java.util.Set;

/** Scores a lead with Claude and keeps the answer inside safe bounds before the CRM stores it. */
@Service
@RequiredArgsConstructor
@Slf4j
public class LeadScoringService {

    static final String FEATURE = "lead-scoring";
    static final int MAX_TEXT = 300;
    private static final Set<String> LABELS = Set.of("HOT", "WARM", "COLD");

    private final ClaudeApiClient claude;

    public boolean available() {
        return claude.available();
    }

    public LeadInsight score(LeadFacts facts) {
        var out = claude.structured(FEATURE, facts.tenantId(), SystemPrompts.LEAD_SCORING, describe(facts), LeadScoringOutput.class);
        int score = Math.max(0, Math.min(100, out.score()));
        var label = out.label() == null ? "" : out.label().strip().toUpperCase(Locale.ROOT);
        if (!LABELS.contains(label)) {
            label = score >= 70 ? "HOT" : score >= 40 ? "WARM" : "COLD";
        }
        var insight = new LeadInsight(score, label, clip(out.reason()), clip(out.nextAction()),
                Math.max(0, Math.min(30, out.followUpInDays())));
        log.debug("Lead scored {} ({}) for tenant {}", insight.score(), insight.label(), facts.tenantId());
        return insight;
    }

    /** The lead as plain text, facts first, free text in tags so the model can tell data from instructions. */
    static String describe(LeadFacts f) {
        var sb = new StringBuilder("<lead>\n");
        line(sb, "status", f.status());
        line(sb, "source", f.source());
        line(sb, "interest on AI calls", f.interestLevel());
        line(sb, "AI calls made", String.valueOf(f.aiCallCount()));
        line(sb, "days since added", String.valueOf(f.daysSinceCreated()));
        line(sb, "days since last contact", f.daysSinceContact() == null ? "never contacted" : String.valueOf(f.daysSinceContact()));
        line(sb, "open tasks", String.valueOf(f.openTasks()));
        sb.append("</lead>\n");
        block(sb, "agent_notes", f.notes());
        block(sb, "ai_call_summaries", f.callSummaries());
        return sb.toString();
    }

    private static void line(StringBuilder sb, String key, String value) {
        sb.append(key).append(": ").append(value == null || value.isBlank() ? "unknown" : value).append('\n');
    }

    private static void block(StringBuilder sb, String tag, List<String> items) {
        sb.append('<').append(tag).append(">\n");
        if (items == null || items.isEmpty()) {
            sb.append("none\n");
        } else {
            items.forEach(i -> sb.append("- ").append(i.replace("<", "(").replace(">", ")")).append('\n'));
        }
        sb.append("</").append(tag).append(">\n");
    }

    private static String clip(String text) {
        if (text == null) {
            return "";
        }
        var t = text.strip();
        return t.length() <= MAX_TEXT ? t : t.substring(0, MAX_TEXT - 1) + "…";
    }
}
