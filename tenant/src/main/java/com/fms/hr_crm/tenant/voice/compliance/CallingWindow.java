package com.fms.hr_crm.tenant.voice.compliance;

import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.TextStyle;
import java.util.EnumSet;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * When calls may be placed: a daily window in a time zone on some days of the week. A window that ends before it
 * starts runs past midnight; equal start and end means all day.
 */
public record CallingWindow(LocalTime start, LocalTime end, Set<DayOfWeek> days, ZoneId zone) {

    public CallingWindow {
        days = days == null || days.isEmpty() ? EnumSet.allOf(DayOfWeek.class) : EnumSet.copyOf(days);
    }

    public boolean allows(Instant at) {
        var local = at.atZone(zone);
        var time = local.toLocalTime();
        if (start.equals(end)) {
            return days.contains(local.getDayOfWeek());
        }
        if (start.isBefore(end)) {
            return days.contains(local.getDayOfWeek()) && !time.isBefore(start) && time.isBefore(end);
        }
        // past midnight: the evening part belongs to today, the early part to yesterday's window
        if (!time.isBefore(start)) {
            return days.contains(local.getDayOfWeek());
        }
        return time.isBefore(end) && days.contains(local.getDayOfWeek().minus(1));
    }

    /** The next moment calls are allowed, at or after {@code from}; empty only if no day is allowed. */
    public Optional<Instant> nextOpening(Instant from) {
        if (allows(from)) {
            return Optional.of(from);
        }
        var local = from.atZone(zone);
        for (int d = 0; d <= 7; d++) {
            ZonedDateTime candidate = local.toLocalDate().plusDays(d).atTime(start).atZone(zone);
            if (!candidate.toInstant().isBefore(from) && allows(candidate.toInstant())) {
                return Optional.of(candidate.toInstant());
            }
        }
        return Optional.empty();
    }

    /** "9:00 AM to 9:00 PM, Mon to Sat" style text for messages. */
    public String describe() {
        var fmt = java.time.format.DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH);
        var hours = start.equals(end) ? "at any hour" : "between " + start.format(fmt) + " and " + end.format(fmt);
        var dayText = days.size() == 7 ? "every day" : days.stream().sorted()
                .map(d -> d.getDisplayName(TextStyle.SHORT, Locale.ENGLISH)).collect(Collectors.joining(", "));
        return hours + ", " + dayText + " (" + zone.getId() + ")";
    }
}
