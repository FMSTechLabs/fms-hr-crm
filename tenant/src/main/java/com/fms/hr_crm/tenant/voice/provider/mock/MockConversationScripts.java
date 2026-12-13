package com.fms.hr_crm.tenant.voice.provider.mock;

import com.fms.hr_crm.tenant.voice.provider.model.TranscriptSegment;
import com.fms.hr_crm.tenant.voice.provider.model.TranscriptSegment.Speaker;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Canned sandbox conversations and analysis per scenario. Clearly fake data, for testing only. */
final class MockConversationScripts {

    private MockConversationScripts() {}

    static List<TranscriptSegment> transcript(MockScenario scenario) {
        var intro = seg(Speaker.AGENT, 0.0,
                "Namaste, main property enquiry ke liye AI assistant bol rahi hoon. Kya abhi baat karna theek rahega?");
        return switch (scenario) {
            case HOT -> List.of(intro,
                    seg(Speaker.CUSTOMER, 6.0, "Haan ji, boliye. Mujhe 3BHK chahiye Whitefield mein."),
                    seg(Speaker.AGENT, 11.0, "Bilkul. Aapka budget roughly kitna hai, aur kya yeh apne rehne ke liye hai?"),
                    seg(Speaker.CUSTOMER, 18.0, "Self use ke liye, around 1.2 crore. Home loan lunga."),
                    seg(Speaker.AGENT, 26.0, "Kya aap is weekend ek property consultant se site visit plan karna chahenge?"),
                    seg(Speaker.CUSTOMER, 33.0, "Yes, Saturday morning works."));
            case WARM -> List.of(intro,
                    seg(Speaker.CUSTOMER, 6.0, "I am looking, but maybe in 3 to 4 months."),
                    seg(Speaker.AGENT, 12.0, "Understood. Which area and size are you considering?"),
                    seg(Speaker.CUSTOMER, 18.0, "2BHK near Electronic City, under 80 lakh. Please send details first."));
            case COLD -> List.of(intro,
                    seg(Speaker.CUSTOMER, 6.0, "Abhi koi plan nahi hai, shayad next year."));
            case NOT_INTERESTED -> List.of(intro,
                    seg(Speaker.CUSTOMER, 5.0, "Not interested. Please don't call again."),
                    seg(Speaker.AGENT, 9.0, "Samajh gayi, hum aapko dobara call nahi karenge. Dhanyavaad."));
            case CALLBACK_REQUESTED -> List.of(intro,
                    seg(Speaker.CUSTOMER, 5.0, "Main meeting mein hoon, kal shaam 6 baje call kijiye."),
                    seg(Speaker.AGENT, 10.0, "Theek hai, kal shaam 6 baje call karenge."));
            default -> List.of();
        };
    }

    static Map<String, String> analysis(MockScenario scenario) {
        var a = new LinkedHashMap<String, String>();
        switch (scenario) {
            case HOT -> {
                a.put("classification", "HOT");
                a.put("reasoning", "Customer has a clear requirement, budget and agreed to a site visit this weekend.");
                a.put("purpose", "SELF_USE");
                a.put("preferred_location", "Whitefield");
                a.put("property_type", "APARTMENT");
                a.put("bedrooms", "3");
                a.put("budget", "12000000");
                a.put("financing", "HOME_LOAN");
                a.put("timeline", "IMMEDIATE");
                a.put("appointment_requested", "true");
            }
            case WARM -> {
                a.put("classification", "WARM");
                a.put("reasoning", "Interested but buying in 3-4 months and wants details first.");
                a.put("preferred_location", "Electronic City");
                a.put("bedrooms", "2");
                a.put("budget", "8000000");
                a.put("timeline", "3_TO_6_MONTHS");
            }
            case COLD -> {
                a.put("classification", "COLD");
                a.put("reasoning", "No buying plan in the near term.");
                a.put("timeline", "MORE_THAN_12_MONTHS");
            }
            case NOT_INTERESTED -> {
                a.put("classification", "NOT_INTERESTED");
                a.put("reasoning", "Customer declined and asked not to be called again.");
                a.put("opted_out", "true");
            }
            case CALLBACK_REQUESTED -> {
                a.put("classification", "CALLBACK_REQUESTED");
                a.put("reasoning", "Customer was busy and asked for a call tomorrow at 6 PM.");
                a.put("callback_requested_for", "tomorrow 18:00");
            }
            case NO_ANSWER, BUSY -> a.put("classification", "UNREACHABLE");
            case INVALID_NUMBER -> a.put("classification", "INVALID_NUMBER");
            default -> { }
        }
        return a;
    }

    static String summary(MockScenario scenario) {
        return analysis(scenario).getOrDefault("reasoning", null);
    }

    private static TranscriptSegment seg(Speaker speaker, double at, String text) {
        return new TranscriptSegment(speaker, text, at);
    }
}
