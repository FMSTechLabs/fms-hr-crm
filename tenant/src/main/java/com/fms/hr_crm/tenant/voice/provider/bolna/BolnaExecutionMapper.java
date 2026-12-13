package com.fms.hr_crm.tenant.voice.provider.bolna;

import com.fasterxml.jackson.databind.JsonNode;
import com.fms.hr_crm.tenant.voice.provider.model.CallUsage;
import com.fms.hr_crm.tenant.voice.provider.model.NormalizedCallStatus;
import com.fms.hr_crm.tenant.voice.provider.model.ProviderCallSnapshot;
import com.fms.hr_crm.tenant.voice.provider.model.TranscriptSegment;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Turns a Bolna execution (GET /executions/{id}, and the identical webhook payload) into a
 * {@link ProviderCallSnapshot}. Field names follow https://www.bolna.ai/docs/api-reference/executions/get_execution.
 */
final class BolnaExecutionMapper {

    /** Settings that tell us how to read Bolna's total_cost (unit/currency are not stated clearly in the docs). */
    static final String COST_UNIT_SETTING = "reported_cost_unit";
    static final String COST_CURRENCY_SETTING = "reported_cost_currency";

    private BolnaExecutionMapper() {
    }

    static ProviderCallSnapshot toSnapshot(JsonNode execution, Map<String, String> settings) {
        var id = text(execution, "id");
        var rawStatus = text(execution, "status");
        var terminationReason = text(execution, "termination_reason");
        var status = mapStatus(rawStatus, terminationReason);
        var telephony = execution.path("telephony_data");

        var startedAt = parseTime(text(execution, "created_at"));
        var updatedAt = parseTime(text(execution, "updated_at"));
        var endedAt = status.isTerminal() ? updatedAt : null;
        Integer talkSeconds = seconds(execution.get("conversation_duration"));
        Integer telephonySeconds = seconds(telephony.get("duration"));
        Instant answeredAt = null;
        if (status == NormalizedCallStatus.COMPLETED && endedAt != null && talkSeconds != null && talkSeconds > 0) {
            answeredAt = endedAt.minusSeconds(talkSeconds);
        }

        var usage = new CallUsage(talkSeconds, telephonySeconds, providerCost(execution, settings),
                providerCost(execution, settings) == null ? null : settings.get(COST_CURRENCY_SETTING));

        boolean unsuccessful = status.isTerminal() && status != NormalizedCallStatus.COMPLETED;
        return new ProviderCallSnapshot(
                id,
                status,
                startedAt,
                answeredAt,
                endedAt,
                usage,
                text(telephony, "recording_url"),
                parseTranscript(text(execution, "transcript")),
                text(execution, "summary"),
                analysis(execution, terminationReason, telephony),
                unsuccessful ? terminationReason : null,
                unsuccessful ? maskDigits(text(execution, "error_message")) : null);
    }

    /** Bolna status → normalized status. "call-disconnected" is not final: post-call processing follows. */
    static NormalizedCallStatus mapStatus(String status, String terminationReason) {
        if ("invalid_number".equalsIgnoreCase(terminationReason)) {
            return NormalizedCallStatus.INVALID_NUMBER;
        }
        if (status == null) {
            return NormalizedCallStatus.UNKNOWN;
        }
        return switch (status.toLowerCase(Locale.ROOT)) {
            case "scheduled", "queued", "rescheduled", "prepared" -> NormalizedCallStatus.QUEUED;
            case "initiated", "ringing" -> NormalizedCallStatus.RINGING;
            case "in-progress", "call-disconnected" -> NormalizedCallStatus.IN_PROGRESS;
            case "completed" -> NormalizedCallStatus.COMPLETED;
            case "busy" -> NormalizedCallStatus.BUSY;
            case "no-answer" -> NormalizedCallStatus.NO_ANSWER;
            case "canceled", "cancelled", "stopped" -> NormalizedCallStatus.CANCELLED;
            case "failed", "error", "balance-low" -> NormalizedCallStatus.FAILED;
            default -> NormalizedCallStatus.UNKNOWN;
        };
    }

    /** Bolna sends the transcript as one string: "assistant: ...\nuser: ...". */
    static List<TranscriptSegment> parseTranscript(String transcript) {
        var segments = new ArrayList<TranscriptSegment>();
        if (transcript == null || transcript.isBlank()) {
            return segments;
        }
        TranscriptSegment.Speaker speaker = null;
        StringBuilder text = null;
        for (var line : transcript.split("\\R")) {
            var trimmed = line.strip();
            var lower = trimmed.toLowerCase(Locale.ROOT);
            TranscriptSegment.Speaker next = null;
            String rest = null;
            if (lower.startsWith("assistant:")) {
                next = TranscriptSegment.Speaker.AGENT;
                rest = trimmed.substring("assistant:".length());
            } else if (lower.startsWith("user:")) {
                next = TranscriptSegment.Speaker.CUSTOMER;
                rest = trimmed.substring("user:".length());
            }
            if (next != null) {
                if (speaker != null && !text.toString().isBlank()) {
                    segments.add(new TranscriptSegment(speaker, text.toString().strip(), null));
                }
                speaker = next;
                text = new StringBuilder(rest.strip());
            } else if (speaker != null && !trimmed.isEmpty()) {
                text.append(' ').append(trimmed);
            }
        }
        if (speaker != null && !text.toString().isBlank()) {
            segments.add(new TranscriptSegment(speaker, text.toString().strip(), null));
        }
        return segments;
    }

    static Instant parseTime(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return OffsetDateTime.parse(value).toInstant();
        } catch (DateTimeParseException ignored) {
            // fall through: some payloads carry no offset
        }
        try {
            return LocalDateTime.parse(value).toInstant(ZoneOffset.UTC);
        } catch (DateTimeParseException e) {
            return null;
        }
    }

    private static BigDecimal providerCost(JsonNode execution, Map<String, String> settings) {
        var unit = settings.get(COST_UNIT_SETTING);
        var currency = settings.get(COST_CURRENCY_SETTING);
        var cost = execution.get("total_cost");
        if (unit == null || currency == null || cost == null || !cost.isNumber()) {
            return null; // unit/currency not configured: rely on the CRM's own estimate
        }
        var value = cost.decimalValue();
        return switch (unit.toUpperCase(Locale.ROOT)) {
            case "CENTS" -> value.divide(BigDecimal.valueOf(100), 4, RoundingMode.HALF_UP);
            case "UNITS" -> value.setScale(4, RoundingMode.HALF_UP);
            default -> null;
        };
    }

    private static Map<String, String> analysis(JsonNode execution, String terminationReason, JsonNode telephony) {
        var result = new LinkedHashMap<String, String>();
        var extracted = execution.get("extracted_data");
        if (extracted != null && extracted.isObject()) {
            extracted.fields().forEachRemaining(e -> {
                var value = e.getValue();
                if (value != null && !value.isNull()) {
                    result.put(e.getKey(), value.isValueNode() ? value.asText() : value.toString());
                }
            });
        }
        putIfPresent(result, "termination_reason", terminationReason);
        putIfPresent(result, "hangup_by", text(telephony, "hangup_by"));
        var voicemail = execution.get("answered_by_voice_mail");
        if (voicemail != null && voicemail.isBoolean()) {
            result.put("answered_by_voice_mail", String.valueOf(voicemail.booleanValue()));
        }
        return result;
    }

    private static void putIfPresent(Map<String, String> map, String key, String value) {
        if (value != null && !value.isBlank()) {
            map.put(key, value);
        }
    }

    private static Integer seconds(JsonNode node) {
        if (node == null || node.isNull()) {
            return null;
        }
        if (node.isNumber()) {
            return (int) Math.round(node.doubleValue());
        }
        try {
            return (int) Math.round(Double.parseDouble(node.asText().trim()));
        } catch (NumberFormatException e) {
            return null;
        }
    }

    static String text(JsonNode node, String field) {
        if (node == null) {
            return null;
        }
        var value = node.get(field);
        return value == null || value.isNull() ? null : value.asText();
    }

    /** Removes anything that looks like a phone number from provider messages before they are stored. */
    static String maskDigits(String message) {
        return message == null ? null : message.replaceAll("\\+?\\d[\\d\\s-]{6,}\\d", "****");
    }
}
