package com.fms.hr_crm.tenant.voice.service.calls;

import com.fms.hr_crm.tenant.voice.provider.model.PhoneNumbers;
import org.springframework.stereotype.Component;

import java.util.Optional;

/**
 * Turns a lead's stored phone into E.164. Indian numbers are accepted as 10 digits starting 6-9, with a
 * leading 0, or with a 91 / +91 prefix. Anything else must already be in E.164 (+country code ...).
 */
@Component
public class PhoneNumberNormalizer {

    public Optional<String> toE164(String raw) {
        if (raw == null || raw.isBlank()) {
            return Optional.empty();
        }
        var trimmed = raw.strip();
        boolean hasPlus = trimmed.startsWith("+");
        var digits = trimmed.replaceAll("[^0-9]", "");
        if (hasPlus) {
            return valid("+" + digits);
        }
        if (digits.startsWith("00")) {
            return valid("+" + digits.substring(2));
        }
        if (digits.length() == 11 && digits.startsWith("0")) {
            digits = digits.substring(1);
        }
        if (digits.length() == 12 && digits.startsWith("91")) {
            digits = digits.substring(2);
        }
        if (digits.length() == 10 && "6789".indexOf(digits.charAt(0)) >= 0) {
            return valid("+91" + digits);
        }
        return Optional.empty();
    }

    private static Optional<String> valid(String candidate) {
        return PhoneNumbers.isE164(candidate) ? Optional.of(candidate) : Optional.empty();
    }
}
