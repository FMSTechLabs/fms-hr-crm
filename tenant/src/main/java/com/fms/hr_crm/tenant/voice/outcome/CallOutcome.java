package com.fms.hr_crm.tenant.voice.outcome;

import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** Reads a provider's analysis map in one place: classification, opt-out, callback time, appointment wish. */
public record CallOutcome(String classification, boolean optedOut, boolean appointmentRequested, String callbackFor,
                          String reasoning) {

    /** Classifications that say how interested the person is; they are copied to the lead. */
    public static final Set<String> INTEREST = Set.of("HOT", "WARM", "COLD", "NOT_INTERESTED");

    public static CallOutcome of(String outcome, Map<String, String> analysis) {
        var classification = upper(outcome != null ? outcome : analysis.get("classification"));
        return new CallOutcome(classification,
                yes(analysis.get("opted_out")) || yes(analysis.get("do_not_call")),
                yes(analysis.get("appointment_requested")),
                blankToNull(analysis.get("callback_requested_for")),
                blankToNull(analysis.get("reasoning")));
    }

    public boolean known() {
        return classification != null;
    }

    public boolean interest() {
        return classification != null && INTEREST.contains(classification);
    }

    /** "Hot lead", "Callback requested", ... for titles. */
    public String label() {
        if (classification == null) {
            return "Call finished";
        }
        return switch (classification) {
            case "HOT" -> "Hot lead";
            case "WARM" -> "Warm lead";
            case "COLD" -> "Cold lead";
            case "NOT_INTERESTED" -> "Not interested";
            case "CALLBACK_REQUESTED" -> "Callback requested";
            case "UNREACHABLE" -> "Could not reach";
            case "INVALID_NUMBER" -> "Invalid number";
            default -> classification.charAt(0) + classification.substring(1).toLowerCase(Locale.ROOT).replace('_', ' ');
        };
    }

    private static boolean yes(String value) {
        return value != null && (value.equalsIgnoreCase("true") || value.equalsIgnoreCase("yes") || value.equals("1"));
    }

    private static String upper(String value) {
        var v = blankToNull(value);
        return v == null ? null : v.toUpperCase(Locale.ROOT).replace(' ', '_');
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }
}
