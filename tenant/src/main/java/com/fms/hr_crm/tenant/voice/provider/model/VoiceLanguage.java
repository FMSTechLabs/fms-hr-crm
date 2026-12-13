package com.fms.hr_crm.tenant.voice.provider.model;

import java.util.Arrays;
import java.util.Optional;

/**
 * Conversation languages. Hindi, English and Hinglish are enabled first; other Indian languages are listed
 * so agents and adapters can opt in without schema changes (stored by {@link #code()}).
 */
public enum VoiceLanguage {
    ENGLISH_INDIA("en-IN", "English (India)", true),
    HINDI("hi-IN", "Hindi", true),
    HINGLISH("hi-en", "Hinglish", true),
    TAMIL("ta-IN", "Tamil", false),
    TELUGU("te-IN", "Telugu", false),
    KANNADA("kn-IN", "Kannada", false),
    MALAYALAM("ml-IN", "Malayalam", false),
    MARATHI("mr-IN", "Marathi", false),
    BENGALI("bn-IN", "Bengali", false),
    GUJARATI("gu-IN", "Gujarati", false),
    PUNJABI("pa-IN", "Punjabi", false),
    ODIA("od-IN", "Odia", false);

    private final String code;
    private final String displayName;
    private final boolean enabledByDefault;

    VoiceLanguage(String code, String displayName, boolean enabledByDefault) {
        this.code = code;
        this.displayName = displayName;
        this.enabledByDefault = enabledByDefault;
    }

    public String code() { return code; }
    public String displayName() { return displayName; }
    public boolean enabledByDefault() { return enabledByDefault; }

    public static Optional<VoiceLanguage> fromCode(String code) {
        return Arrays.stream(values()).filter(l -> l.code.equalsIgnoreCase(code)).findFirst();
    }
}
