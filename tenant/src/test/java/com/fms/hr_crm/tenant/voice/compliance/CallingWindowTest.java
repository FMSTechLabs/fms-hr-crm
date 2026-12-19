package com.fms.hr_crm.tenant.voice.compliance;

import org.junit.jupiter.api.Test;

import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.EnumSet;

import static org.assertj.core.api.Assertions.assertThat;

class CallingWindowTest {

    private static final ZoneId IST = ZoneId.of("Asia/Kolkata");

    @Test
    void aDaytimeWindowInTheAgencysZoneOnWeekdays() {
        var window = new CallingWindow(LocalTime.of(9, 0), LocalTime.of(21, 0),
                EnumSet.range(DayOfWeek.MONDAY, DayOfWeek.SATURDAY), IST);
        // Saturday 19 Dec 2026
        assertThat(window.allows(Instant.parse("2026-12-19T03:30:00Z"))).isTrue();  // 9:00 IST
        assertThat(window.allows(Instant.parse("2026-12-19T03:29:00Z"))).isFalse(); // 8:59 IST
        assertThat(window.allows(Instant.parse("2026-12-19T15:30:00Z"))).isFalse(); // 21:00 IST
        assertThat(window.allows(Instant.parse("2026-12-20T05:00:00Z"))).isFalse(); // Sunday
        // Saturday 22:00 IST → next is Monday 9:00 IST
        assertThat(window.nextOpening(Instant.parse("2026-12-19T16:30:00Z"))).contains(Instant.parse("2026-12-21T03:30:00Z"));
        assertThat(window.nextOpening(Instant.parse("2026-12-19T05:00:00Z"))).contains(Instant.parse("2026-12-19T05:00:00Z"));
        assertThat(window.describe()).isEqualTo("between 9:00 AM and 9:00 PM, Mon, Tue, Wed, Thu, Fri, Sat (Asia/Kolkata)");
    }

    @Test
    void windowsPastMidnightAndAllDay() {
        var night = new CallingWindow(LocalTime.of(22, 0), LocalTime.of(2, 0), EnumSet.of(DayOfWeek.FRIDAY), ZoneId.of("UTC"));
        assertThat(night.allows(Instant.parse("2026-12-18T23:00:00Z"))).isTrue();  // Fri 23:00
        assertThat(night.allows(Instant.parse("2026-12-19T01:00:00Z"))).isTrue();  // Sat 01:00, Friday's window
        assertThat(night.allows(Instant.parse("2026-12-19T23:00:00Z"))).isFalse(); // Sat 23:00
        var always = new CallingWindow(LocalTime.MIDNIGHT, LocalTime.MIDNIGHT, null, ZoneId.of("UTC"));
        assertThat(always.allows(Instant.parse("2026-12-19T03:00:00Z"))).isTrue();
        assertThat(always.describe()).startsWith("at any hour, every day");
    }
}
