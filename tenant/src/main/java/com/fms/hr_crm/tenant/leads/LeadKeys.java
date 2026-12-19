package com.fms.hr_crm.tenant.leads;

import com.fms.hr_crm.tenant.model.entity.Lead;

import java.util.Locale;

/**
 * How two leads are recognised as the same person: the same email (ignoring case and spaces) or the same phone number
 * (digits only, compared on the last 10 so +91 98765 43210 matches 9876543210).
 */
public final class LeadKeys {

    static final int PHONE_DIGITS = 10;

    private LeadKeys() {
    }

    public static String email(String email) {
        if (email == null || email.isBlank()) {
            return null;
        }
        return email.strip().toLowerCase(Locale.ROOT);
    }

    public static String phone(String phone) {
        if (phone == null) {
            return null;
        }
        var digits = phone.replaceAll("\\D", "");
        if (digits.length() < 6) {
            return null; // too short to compare safely
        }
        return digits.length() > PHONE_DIGITS ? digits.substring(digits.length() - PHONE_DIGITS) : digits;
    }

    public static String email(Lead lead) {
        return email(lead.getEmail());
    }

    public static String phone(Lead lead) {
        return phone(lead.getPhone());
    }
}
