package com.fms.hr_crm.tenant.voice.provider.model;

public record TranscriptSegment(Speaker speaker, String text, Double startSeconds) {

    public enum Speaker { AGENT, CUSTOMER }
}
