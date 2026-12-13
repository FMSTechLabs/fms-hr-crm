package com.fms.hr_crm.tenant.voice.provider.model;

import java.util.regex.Pattern;

/** E.164 helpers. */
public final class PhoneNumbers {

    public static final String E164_REGEX = "^\\+[1-9]\\d{7,14}$";
    private static final Pattern E164 = Pattern.compile(E164_REGEX);

    private PhoneNumbers() {}

    public static boolean isE164(String number) {
        return number != null && E164.matcher(number).matches();
    }

    /** +919876543210 → +91******3210 (safe for logs). */
    public static String mask(String number) {
        if (number == null || number.length() < 6) {
            return "****";
        }
        return number.substring(0, 3) + "*".repeat(number.length() - 7) + number.substring(number.length() - 4);
    }
}
