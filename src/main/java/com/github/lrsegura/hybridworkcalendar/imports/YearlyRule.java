package com.github.lrsegura.hybridworkcalendar.imports;

import java.io.IOException;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.NavigableSet;
import java.util.Optional;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * A yearly recurrence rule of whole days (RFC 5545, section 3.3.10): {@code FREQ=YEARLY} with
 * {@code INTERVAL}, {@code COUNT} or {@code UNTIL}, {@code BYMONTH}, {@code BYMONTHDAY},
 * {@code BYDAY} and {@code BYSETPOS}, which is how calendars write a fixed date, "the third Monday
 * of January" or "the last Friday of November". Any other frequency or part is refused rather than
 * ignored, because ignoring one would give wrong dates.
 *
 * <p>The start of the event is the first occurrence and anchors the interval and the count. A date
 * that a year does not have, such as February 29, is no occurrence in that year and is not moved.
 */
final class YearlyRule {

    private static final Pattern NUMBER = Pattern.compile("\\d{1,9}");
    private static final Pattern SIGNED = Pattern.compile("[+-]?\\d{1,3}");
    private static final Pattern WEEKDAY = Pattern.compile("([+-]?\\d{1,2})?(SU|MO|TU|WE|TH|FR|SA)");
    private static final List<String> WEEKDAYS = List.of("MO", "TU", "WE", "TH", "FR", "SA", "SU");
    private static final int DAYS_PER_WEEK = 7;

    /** A weekday, every one of the period (0) or its nth, from the end if negative. */
    private record Weekday(int ordinal, DayOfWeek day) {
    }

    private final LocalDate start;
    private int interval = 1;
    /** The number of occurrences, or 0 for no limit. */
    private int count;
    /** The last possible occurrence, or null for no limit. */
    private LocalDate until;
    private NavigableSet<Integer> months = new TreeSet<>();
    private NavigableSet<Integer> monthDays = new TreeSet<>();
    private NavigableSet<Integer> positions = new TreeSet<>();
    private final List<Weekday> weekdays = new ArrayList<>();

    private YearlyRule(LocalDate start) {
        this.start = start;
    }

    /**
     * Reads a rule.
     *
     * @param text  the value of the {@code RRULE} property
     * @param start the start of the event
     * @return the rule, or empty if it is not valid or not supported
     */
    static Optional<YearlyRule> parse(String text, LocalDate start) {
        Map<String, String> parts = new HashMap<>();
        for (String part : text.toUpperCase(Locale.ROOT).split(";", -1)) {
            int equals = part.indexOf('=');
            if (equals < 0 || parts.put(part.substring(0, equals), part.substring(equals + 1)) != null) {
                return Optional.empty();
            }
        }
        YearlyRule rule = new YearlyRule(start);
        if (!"YEARLY".equals(parts.remove("FREQ"))) {
            return Optional.empty();
        }
        for (Map.Entry<String, String> part : parts.entrySet()) {
            if (!rule.read(part.getKey(), part.getValue())) {
                return Optional.empty();
            }
        }
        return rule.isConsistent() ? Optional.of(rule) : Optional.empty();
    }

    /** Takes a part, or returns false if it is unknown or not valid. */
    private boolean read(String name, String value) {
        return switch (name) {
            case "INTERVAL" -> NUMBER.matcher(value).matches() && (interval = Integer.parseInt(value)) > 0;
            case "COUNT" -> NUMBER.matcher(value).matches() && (count = Integer.parseInt(value)) > 0;
            // A date, as the start of a whole day is; a time would leave the last day open.
            case "UNTIL" -> (until = ICalendarDates.parseDate(value).orElse(null)) != null;
            case "BYMONTH" -> readNumbers(value, months, 12) && months.first() > 0;
            case "BYMONTHDAY" -> readNumbers(value, monthDays, 31);
            case "BYSETPOS" -> readNumbers(value, positions, 366);
            case "BYDAY" -> readWeekdays(value);
            // It decides nothing in a yearly rule without week numbers.
            case "WKST" -> WEEKDAYS.contains(value);
            default -> false;
        };
    }

    private static boolean readNumbers(String value, NavigableSet<Integer> numbers, int maximum) {
        for (String text : value.split(",", -1)) {
            if (!SIGNED.matcher(text).matches()) {
                return false;
            }
            int number = Integer.parseInt(text);
            if (number == 0 || Math.abs(number) > maximum) {
                return false;
            }
            numbers.add(number);
        }
        return true;
    }

    private boolean readWeekdays(String value) {
        for (String text : value.split(",", -1)) {
            Matcher matcher = WEEKDAY.matcher(text);
            if (!matcher.matches()) {
                return false;
            }
            int ordinal = matcher.group(1) == null ? 0 : Integer.parseInt(matcher.group(1));
            if (matcher.group(1) != null && ordinal == 0 || Math.abs(ordinal) > 53) {
                return false;
            }
            Weekday weekday = new Weekday(ordinal, DayOfWeek.of(WEEKDAYS.indexOf(matcher.group(2)) + 1));
            if (!weekdays.contains(weekday)) {
                weekdays.add(weekday);
            }
        }
        return true;
    }

    private boolean isConsistent() {
        boolean ordinals = weekdays.stream().anyMatch(weekday -> weekday.ordinal() != 0);
        return (count == 0 || until == null) && (until == null || !until.isBefore(start))
                // With days of the month, a weekday only narrows them; its ordinal has no defined meaning.
                && !(ordinals && !monthDays.isEmpty())
                && (positions.isEmpty() || !months.isEmpty() || !monthDays.isEmpty() || !weekdays.isEmpty());
    }

    /** Whether the start is one of the dates of the rule; otherwise RFC 5545 leaves its dates undefined. */
    boolean includesStart(WorkBudget budget) throws IOException {
        return datesOf(start.getYear(), budget).contains(start);
    }

    /**
     * Returns the occurrences between two dates, both included. Without a count only the years
     * between them are looked at, however long ago the event started.
     */
    NavigableSet<LocalDate> occurrencesBetween(LocalDate from, LocalDate to, WorkBudget budget) throws IOException {
        NavigableSet<LocalDate> occurrences = new TreeSet<>();
        LocalDate last = until != null && until.isBefore(to) ? until : to;
        long year = start.getYear();
        if (count == 0 && from.getYear() > year) {
            // The first year of the interval that is not before the range.
            year += Math.ceilDiv((long) from.getYear() - year, interval) * interval;
        }
        int counted = 0;
        for (; year <= last.getYear(); year += interval) {
            for (LocalDate date : datesOf((int) year, budget)) {
                if (date.isBefore(start)) {
                    continue;
                }
                if (date.isAfter(last) || count > 0 && ++counted > count) {
                    return occurrences;
                }
                if (!date.isBefore(from)) {
                    occurrences.add(date);
                }
            }
        }
        return occurrences;
    }

    /** The dates of the rule in a year, before the start too, without the count and the last date. */
    private NavigableSet<LocalDate> datesOf(int year, WorkBudget budget) throws IOException {
        NavigableSet<LocalDate> dates = new TreeSet<>();
        NavigableSet<Integer> inMonths = months;
        if (monthDays.isEmpty() && weekdays.isEmpty() && months.isEmpty()) {
            budget.spend(1);
            addDay(dates, YearMonth.of(year, start.getMonth()), start.getDayOfMonth());
        } else if (monthDays.isEmpty() && !weekdays.isEmpty() && months.isEmpty()) {
            for (Weekday weekday : weekdays) {
                addWeekday(dates, weekday, LocalDate.of(year, 1, 1), LocalDate.of(year, 12, 31), budget);
            }
        } else {
            if (inMonths.isEmpty()) {
                inMonths = new TreeSet<>(List.of(1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12));
            }
            for (int month : inMonths) {
                addDaysOfMonth(dates, YearMonth.of(year, month), budget);
            }
        }
        return positions.isEmpty() ? dates : atPositions(dates);
    }

    private void addDaysOfMonth(NavigableSet<LocalDate> dates, YearMonth month, WorkBudget budget) throws IOException {
        if (!monthDays.isEmpty()) {
            budget.spend(monthDays.size());
            for (int day : monthDays) {
                addDay(dates, month, day > 0 ? day : month.lengthOfMonth() + 1 + day);
            }
            if (!weekdays.isEmpty()) {
                dates.removeIf(date -> YearMonth.from(date).equals(month)
                        && weekdays.stream().noneMatch(weekday -> weekday.day() == date.getDayOfWeek()));
            }
        } else if (!weekdays.isEmpty()) {
            for (Weekday weekday : weekdays) {
                addWeekday(dates, weekday, month.atDay(1), month.atEndOfMonth(), budget);
            }
        } else {
            budget.spend(1);
            addDay(dates, month, start.getDayOfMonth());
        }
    }

    private static void addDay(NavigableSet<LocalDate> dates, YearMonth month, int day) {
        if (day > 0 && month.isValidDay(day)) {
            dates.add(month.atDay(day));
        }
    }

    /** Adds every date with the weekday in a period, or only the nth from its beginning or its end. */
    private static void addWeekday(NavigableSet<LocalDate> dates, Weekday weekday, LocalDate first, LocalDate last,
            WorkBudget budget) throws IOException {
        budget.spend(weekday.ordinal() == 0 ? last.getDayOfYear() / DAYS_PER_WEEK + 1 : 1);
        if (weekday.ordinal() < 0) {
            LocalDate date = last.with(TemporalAdjusters.previousOrSame(weekday.day()))
                    .minusWeeks(-weekday.ordinal() - 1L);
            if (!date.isBefore(first)) {
                dates.add(date);
            }
            return;
        }
        LocalDate date = first.with(TemporalAdjusters.nextOrSame(weekday.day()));
        if (weekday.ordinal() > 0) {
            date = date.plusWeeks(weekday.ordinal() - 1L);
            if (!date.isAfter(last)) {
                dates.add(date);
            }
            return;
        }
        for (; !date.isAfter(last); date = date.plusWeeks(1)) {
            dates.add(date);
        }
    }

    private NavigableSet<LocalDate> atPositions(NavigableSet<LocalDate> dates) {
        List<LocalDate> ordered = List.copyOf(dates);
        NavigableSet<LocalDate> selected = new TreeSet<>();
        for (int position : positions) {
            int index = position > 0 ? position - 1 : ordered.size() + position;
            if (index >= 0 && index < ordered.size()) {
                selected.add(ordered.get(index));
            }
        }
        return selected;
    }
}
