package com.fms.hr_crm.tenant.voice.service.calls;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;

class PhoneNumberNormalizerTest {

    private final PhoneNumberNormalizer normalizer = new PhoneNumberNormalizer();

    @ParameterizedTest
    @CsvSource({
            "9876543210,+919876543210", "09876543210,+919876543210", "919876543210,+919876543210",
            "+91 98765 43210,+919876543210", "+91-98765-43210,+919876543210", "0044 20 7946 0958,+442079460958",
            "+14155550123,+14155550123"})
    void normalizes(String raw, String expected) {
        assertThat(normalizer.toE164(raw)).contains(expected);
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"12345", "5876543210", "abc", "+0123456789"})
    void rejects(String raw) {
        assertThat(normalizer.toE164(raw)).isEmpty();
    }
}
