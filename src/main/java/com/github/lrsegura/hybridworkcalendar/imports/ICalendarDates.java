package com.github.lrsegura.hybridworkcalendar.imports;

import java.time.DateTimeException;
import java.time.LocalDate;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.github.lrsegura.hybridworkcalendar.domain.PlannerDates;

/** The value types of whole days in RFC 5545, read strictly: nothing is adjusted to a near date. */
final class ICalendarDates {

    private static final Pattern DATE = Pattern.compile("(\\d{4})(\\d{2})(\\d{2})");
    private static final Pattern WHOLE_DAYS = Pattern.compile("\\+?P(\\d{1,7})([DW])", Pattern.CASE_INSENSITIVE);

    private ICalendarDates() {
    }

    /** Reads a DATE such as {@code 20271224}, or returns empty if it does not exist or is not supported. */
    static Optional<LocalDate> parseDate(String text) {
        Matcher matcher = DATE.matcher(text);
        if (!matcher.matches()) {
            return Optional.empty();
        }
        try {
            return Optional.of(LocalDate.of(Integer.parseInt(matcher.group(1)), Integer.parseInt(matcher.group(2)),
                    Integer.parseInt(matcher.group(3)))).filter(PlannerDates::isSupported);
        } catch (DateTimeException noSuchDate) {
            return Optional.empty();
        }
    }

    /** Reads a DURATION of whole days or weeks longer than zero, as days, or returns empty for any other. */
    static OptionalLong parseDays(String text) {
        Matcher matcher = WHOLE_DAYS.matcher(text);
        if (!matcher.matches()) {
            return OptionalLong.empty();
        }
        long number = Long.parseLong(matcher.group(1));
        long days = matcher.group(2).equalsIgnoreCase("W") ? number * 7 : number;
        return days > 0 ? OptionalLong.of(days) : OptionalLong.empty();
    }
}
