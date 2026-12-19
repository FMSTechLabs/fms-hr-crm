package com.fms.hr_crm.tenant.voice.model.dto.response;

import com.fms.hr_crm.tenant.voice.provider.model.TranscriptSegment;

import java.util.List;

/** Everything about one call: summary row, timeline, transcript, recording, AI summary and error detail. */
public record VoiceCallDetailResponse(
        VoiceCallResponse call,
        Integer billableSec,
        String recordingUrl,
        String summary,
        String errorDetail,
        String language,
        List<VoiceCallEventResponse> events,
        List<TranscriptSegment> transcript,
        /** The provider's analysis (classification, budget, location, ...); empty when there is none. */
        java.util.Map<String, String> analysis,
        /** False when the person may see the call but not its transcript and recording (AI_TRANSCRIPTS_VIEW). */
        boolean transcriptAllowed
) {}
