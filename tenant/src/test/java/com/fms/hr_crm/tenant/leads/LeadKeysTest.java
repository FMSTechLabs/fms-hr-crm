package com.fms.hr_crm.tenant.leads;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class LeadKeysTest {

    @Test
    void emailsIgnoreCaseAndSpaces() {
        assertThat(LeadKeys.email("  Asha@Example.COM ")).isEqualTo("asha@example.com");
        assertThat(LeadKeys.email(" ")).isNull();
        assertThat(LeadKeys.email((String) null)).isNull();
    }

    @Test
    void phonesCompareOnTheirLastTenDigits() {
        assertThat(LeadKeys.phone("+91 98765-43210")).isEqualTo("9876543210");
        assertThat(LeadKeys.phone("98765 43210")).isEqualTo("9876543210");
        assertThat(LeadKeys.phone("12345")).isNull();
        assertThat(LeadKeys.phone((String) null)).isNull();
        assertThat(LeadKeys.phone("020 1234")).isEqualTo("0201234");
    }
}
