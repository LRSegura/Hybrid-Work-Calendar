package com.github.lrsegura.hybridworkcalendar.imports;

import java.io.IOException;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.NavigableSet;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.BooleanSupplier;

import com.github.lrsegura.hybridworkcalendar.domain.PlannerDates;
import com.github.lrsegura.hybridworkcalendar.i18n.LocalizedIOException;
import com.github.lrsegura.hybridworkcalendar.i18n.LocalizedMessage;
import com.github.lrsegura.hybridworkcalendar.imports.ImportAnalysis.Candidate;
import com.github.lrsegura.hybridworkcalendar.imports.ImportAnalysis.SkippedEvent;

/**
 * Reads the whole-day events of an iCalendar text as concrete dates of a range of years (RF-21).
 *
 * <p>It is a reader for that purpose and not a general one: it understands the events that last
 * whole days and repeat by a {@link YearlyRule}, with their added, excluded, cancelled and moved
 * occurrences, and refuses the rest. What it does not understand it never guesses: an event whose
 * dates are not certain is {@linkplain SkipReason skipped with its reason}, as a whole, and the
 * events that do not depend on it are read.
 *
 * <p>The size of the text, the events, the years and the work are bounded, and beyond a limit the
 * whole text is refused. It reads nothing but its source: no address in a calendar is followed. It
 * is stateless, and blocks, so it is not for the Event Dispatch Thread.
 */
public final class CalendarImporter {

    /** The largest text, in bytes: 2 MiB. */
    public static final int MAX_BYTES = 2 * 1024 * 1024;
    public static final int MAX_EVENTS = 10_000;
    /** The longest range of years, both ends included. */
    public static final int MAX_YEARS = 10;
    /** The most dates offered, with their names. */
    public static final int MAX_CANDIDATES = 20_000;
    /** The most dates considered; a calendar of ordinary holidays needs some thousands. */
    static final long MAX_STEPS = 5_000_000;

    /** The properties of an event that decide its dates and its name, each of which it can have only once. */
    private static final Set<String> SINGLE_PROPERTIES = Set.of("UID", "DTSTART", "DTEND", "DURATION", "SUMMARY",
            "STATUS", "RECURRENCE-ID", "RRULE");

    /** What is wrong with a range of years. */
    public enum RangeProblem {
        UNSUPPORTED_YEAR, REVERSED, TOO_LONG
    }

    /**
     * An event as read, without its line, so that two copies of one event are equal.
     *
     * @param recurrenceId the occurrence it changes, or null for an event of its own
     * @param days         how many days it lasts
     * @param rule         the text of its rule, or null
     * @param problem      why it cannot be used, or null
     */
    private record Event(String uid, LocalDate recurrenceId, ImportedName name, LocalDate start, long days, String rule,
            Set<LocalDate> added, Set<LocalDate> excluded, SkipReason problem) {

        boolean repeats() {
            return rule != null || !added.isEmpty();
        }
    }

    private record NumberedEvent(int line, Event event) {
    }

    /** Returns what is wrong with a range of years, or empty if it can be used. */
    public static Optional<RangeProblem> rangeProblem(int firstYear, int lastYear) {
        if (firstYear < PlannerDates.FIRST.getYear() || firstYear > PlannerDates.LAST.getYear()
                || lastYear < PlannerDates.FIRST.getYear() || lastYear > PlannerDates.LAST.getYear()) {
            return Optional.of(RangeProblem.UNSUPPORTED_YEAR);
        }
        return lastYear < firstYear ? Optional.of(RangeProblem.REVERSED)
                : lastYear - firstYear >= MAX_YEARS ? Optional.of(RangeProblem.TOO_LONG) : Optional.empty();
    }

    /**
     * Reads a source.
     *
     * @param firstYear the first year whose dates are wanted
     * @param lastYear  the last one, at most {@link #MAX_YEARS} years in all
     * @param cancelled tells, from any thread, that the result is no longer wanted
     * @throws java.io.InterruptedIOException if it was cancelled
     * @throws IOException                    with a {@linkplain LocalizedIOException reason for the user} if
     *                                        the source cannot be read, is not a whole iCalendar text or
     *                                        exceeds a limit; nothing of it can be imported then
     * @throws IllegalArgumentException       if the years are not a valid range
     */
    public ImportAnalysis analyze(ImportSource source, int firstYear, int lastYear, BooleanSupplier cancelled)
            throws IOException {
        Objects.requireNonNull(source, "Source must not be null.");
        rangeProblem(firstYear, lastYear).ifPresent(problem -> {
            throw new IllegalArgumentException("Not a range of years: " + firstYear + " to " + lastYear + ", " + problem + ".");
        });
        WorkBudget budget = new WorkBudget(MAX_STEPS, cancelled);
        budget.checkCancelled();
        List<ICalendarDocument.Event> events = ICalendarDocument.parse(source.read(MAX_BYTES), MAX_EVENTS, budget).events();
        Analysis analysis = new Analysis(LocalDate.of(firstYear, 1, 1), LocalDate.of(lastYear, 12, 31), budget);
        // The events with one identifier are one event and its changed occurrences.
        Map<String, List<NumberedEvent>> byIdentifier = new LinkedHashMap<>();
        Map<ImportedName, ImportedName> names = new HashMap<>();
        for (ICalendarDocument.Event event : events) {
            Event read = read(event, names, budget);
            // Without an identifier, which the format requires, it is related to no other.
            String key = read.uid().isEmpty() ? " " + event.line() : read.uid();
            byIdentifier.computeIfAbsent(key, uid -> new ArrayList<>()).add(new NumberedEvent(event.line(), read));
        }
        for (List<NumberedEvent> related : byIdentifier.values()) {
            analysis.add(related);
        }
        return analysis.finish(events.size());
    }

    // ---- One event -------------------------------------------------------------------------

    /**
     * Reads one event.
     *
     * @param names the names read so far, each once, so that the dates of all its events share it
     */
    private static Event read(ICalendarDocument.Event source, Map<ImportedName, ImportedName> names, WorkBudget budget)
            throws IOException {
        Map<String, ContentLine> properties = new HashMap<>();
        List<ContentLine> exceptions = new ArrayList<>();
        boolean malformed = false;
        boolean severalRules = false;
        for (ContentLine line : source.lines()) {
            malformed |= !line.isReadable();
            if (SINGLE_PROPERTIES.contains(line.name())) {
                boolean repeated = properties.putIfAbsent(line.name(), line) != null;
                // Two rules were valid once, and are a recurrence that is not supported.
                severalRules |= repeated && line.name().equals("RRULE");
                malformed |= repeated && !line.name().equals("RRULE");
            } else if (Set.of("EXDATE", "RDATE", "EXRULE").contains(line.name())) {
                exceptions.add(line);
            }
        }
        String uid = properties.containsKey("UID") ? properties.get("UID").textValue().strip() : "";
        ImportedName name = names.computeIfAbsent(ImportedName.of(properties.containsKey("SUMMARY")
                ? properties.get("SUMMARY").textValue() : ""), first -> first);
        SkipReason problem = null;
        LocalDate recurrenceId = null;
        ContentLine changed = properties.get("RECURRENCE-ID");
        if (changed != null) {
            // A range would change the later occurrences too.
            recurrenceId = changed.isDate() && !changed.parameters().containsKey("RANGE")
                    ? ICalendarDates.parseDate(changed.value()).orElse(null) : null;
            if (recurrenceId == null) {
                problem = SkipReason.UNSUPPORTED_OVERRIDE;
                // It is still a change of the other event and not one of its own.
                recurrenceId = LocalDate.MIN;
            }
        }
        if (malformed) {
            return unusable(uid, recurrenceId, name, SkipReason.MALFORMED);
        }
        if (problem != null) {
            return unusable(uid, recurrenceId, name, problem);
        }
        ContentLine status = properties.get("STATUS");
        if (source.cancelled() || status != null && status.value().strip().equalsIgnoreCase("CANCELLED")) {
            return unusable(uid, recurrenceId, name, SkipReason.CANCELLED);
        }

        ContentLine startLine = properties.get("DTSTART");
        if (startLine != null && !startLine.isDate()) {
            // Without a declared type it is a date with a time, even if it was written as a date.
            return unusable(uid, recurrenceId, name, SkipReason.TIMED);
        }
        LocalDate start = startLine == null ? null : ICalendarDates.parseDate(startLine.value()).orElse(null);
        if (start == null) {
            return unusable(uid, recurrenceId, name, SkipReason.INVALID_START);
        }
        OptionalLong days = days(start, properties.get("DTEND"), properties.get("DURATION"));
        if (days.isEmpty()) {
            return unusable(uid, recurrenceId, name, SkipReason.INVALID_END);
        }
        Set<LocalDate> added = new HashSet<>();
        Set<LocalDate> excluded = new HashSet<>();
        for (ContentLine line : exceptions) {
            if (line.name().equals("EXRULE")) {
                severalRules = true;
            } else if (!line.isDate() || !readDates(line.value(), line.name().equals("RDATE") ? added : excluded, budget)) {
                return unusable(uid, recurrenceId, name, SkipReason.UNSUPPORTED_EXCEPTION);
            }
        }
        if (severalRules) {
            return unusable(uid, recurrenceId, name, SkipReason.UNSUPPORTED_RECURRENCE);
        }
        String rule = properties.containsKey("RRULE") ? properties.get("RRULE").value().strip() : null;
        return new Event(uid, recurrenceId, name, start, days.getAsLong(), rule, added, excluded, null);
    }

    private static Event unusable(String uid, LocalDate recurrenceId, ImportedName name, SkipReason problem) {
        return new Event(uid, recurrenceId, name, null, 0, null, Set.of(), Set.of(), problem);
    }

    /** How many days an event lasts: until the day before its end, by its duration, or one. */
    private static OptionalLong days(LocalDate start, ContentLine end, ContentLine duration) {
        if (end != null) {
            // It has either an end or a duration.
            Optional<LocalDate> date = duration == null && end.isDate() ? ICalendarDates.parseDate(end.value())
                    : Optional.empty();
            return date.filter(start::isBefore).map(last -> OptionalLong.of(ChronoUnit.DAYS.between(start, last)))
                    .orElse(OptionalLong.empty());
        }
        if (duration == null) {
            return OptionalLong.of(1);
        }
        OptionalLong days = ICalendarDates.parseDays(duration.value());
        return days.isPresent() && days.getAsLong() <= ChronoUnit.DAYS.between(start, PlannerDates.LAST) + 1 ? days
                : OptionalLong.empty();
    }

    private static boolean readDates(String value, Set<LocalDate> dates, WorkBudget budget) throws IOException {
        for (String text : value.split(",", -1)) {
            budget.spend(1);
            Optional<LocalDate> date = ICalendarDates.parseDate(text);
            if (date.isEmpty()) {
                return false;
            }
            dates.add(date.get());
        }
        return true;
    }

    // ---- All of them -----------------------------------------------------------------------

    /** What has been found so far. */
    private static final class Analysis {

        private final LocalDate first;
        private final LocalDate last;
        private final WorkBudget budget;
        private final Set<Candidate> candidates = new LinkedHashSet<>();
        private final List<SkippedEvent> skipped = new ArrayList<>();
        private int repeated;
        private long outside;
        private int limitedSeries;

        Analysis(LocalDate first, LocalDate last, WorkBudget budget) {
            this.first = first;
            this.last = last;
            this.budget = budget;
        }

        /** Adds the events of one identifier: an event of its own and the changes of its occurrences. */
        void add(List<NumberedEvent> related) throws IOException {
            List<NumberedEvent> own = related.stream().filter(event -> event.event().recurrenceId() == null).toList();
            List<NumberedEvent> changes = related.stream().filter(event -> event.event().recurrenceId() != null).toList();
            if (own.isEmpty()) {
                changes.forEach(change -> skip(change, change.event().problem() == null
                        || change.event().problem() == SkipReason.CANCELLED ? SkipReason.MISSING_SERIES
                                : change.event().problem()));
                return;
            }
            Event event = own.getFirst().event();
            if (own.stream().anyMatch(other -> !other.event().equals(event))) {
                // Versions of one event, or an identifier used twice: which one is valid is not known.
                own.forEach(other -> skip(other, other.event().problem() == null ? SkipReason.AMBIGUOUS
                        : other.event().problem()));
                changes.forEach(change -> skip(change, SkipReason.AMBIGUOUS));
                return;
            }
            SkipReason problem = event.problem();
            YearlyRule rule = null;
            if (problem == null && event.rule() != null) {
                rule = YearlyRule.parse(event.rule(), event.start()).orElse(null);
                problem = rule == null ? SkipReason.UNSUPPORTED_RECURRENCE
                        : rule.includesStart(budget) ? null : SkipReason.START_OUTSIDE_RULE;
            }
            if (problem == null && !areSupported(changes, event, rule)) {
                problem = SkipReason.UNSUPPORTED_OVERRIDE;
            }
            if (problem != null) {
                for (NumberedEvent skippedEvent : related) {
                    skip(skippedEvent, problem);
                }
                return;
            }
            addDates(event, rule, changes);
            // The same event again, such as in two copies of one calendar.
            for (int copy = 1; copy < own.size(); copy++) {
                addDates(event, rule, changes);
            }
        }

        /** Whether each change is about a different occurrence that the event has, and is a plain one. */
        private boolean areSupported(List<NumberedEvent> changes, Event event, YearlyRule rule) throws IOException {
            Set<LocalDate> changed = new HashSet<>();
            for (NumberedEvent numbered : changes) {
                Event change = numbered.event();
                if (change.problem() != null && change.problem() != SkipReason.CANCELLED || change.repeats()
                        || !change.excluded().isEmpty() || !changed.add(change.recurrenceId())
                        || !starts(event, rule, change.recurrenceId(), change.recurrenceId()).contains(change.recurrenceId())) {
                    return false;
                }
            }
            return true;
        }

        /** The starts of an event between two dates, without the excluded ones. */
        private NavigableSet<LocalDate> starts(Event event, YearlyRule rule, LocalDate from, LocalDate to)
                throws IOException {
            NavigableSet<LocalDate> starts = rule == null ? new TreeSet<>() : rule.occurrencesBetween(from, to, budget);
            budget.spend(event.added().size() + 1L);
            if (isBetween(event.start(), from, to)) {
                starts.add(event.start());
            }
            event.added().stream().filter(date -> isBetween(date, from, to)).forEach(starts::add);
            starts.removeAll(event.excluded());
            return starts;
        }

        private static boolean isBetween(LocalDate date, LocalDate from, LocalDate to) {
            return !date.isBefore(from) && !date.isAfter(to);
        }

        private void addDates(Event event, YearlyRule rule, List<NumberedEvent> changes) throws IOException {
            if (!event.repeats()) {
                // An excluded start leaves nothing of it.
                if (!event.excluded().contains(event.start()) && changes.isEmpty()) {
                    NavigableSet<LocalDate> dates = new TreeSet<>();
                    addOccurrence(dates, event.start(), event.days());
                    outside += event.days() - dates.size();
                    offer(dates, event.name());
                    return;
                }
            } else {
                limitedSeries++;
            }
            // An occurrence that starts before the years may still last into them.
            LocalDate from = first.minusDays(Math.min(event.days() - 1, ChronoUnit.DAYS.between(PlannerDates.FIRST, first)));
            NavigableSet<LocalDate> starts = starts(event, rule, from, last);
            for (NumberedEvent change : changes) {
                starts.remove(change.event().recurrenceId());
            }
            // Occurrences that overlap are not repeated dates of the calendar.
            NavigableSet<LocalDate> dates = new TreeSet<>();
            for (LocalDate start : starts) {
                addOccurrence(dates, start, event.days());
            }
            offer(dates, event.name());
            for (NumberedEvent change : changes) {
                if (change.event().problem() == SkipReason.CANCELLED) {
                    skip(change, SkipReason.CANCELLED);
                    continue;
                }
                NavigableSet<LocalDate> moved = new TreeSet<>();
                addOccurrence(moved, change.event().start(), change.event().days());
                outside += change.event().days() - moved.size();
                offer(moved, change.event().name());
            }
        }

        /** Adds the days of an occurrence that are in the years. */
        private void addOccurrence(Collection<LocalDate> dates, LocalDate start, long days) throws IOException {
            LocalDate from = start.isBefore(first) ? first : start;
            LocalDate end = start.plusDays(days - 1);
            LocalDate to = end.isAfter(last) ? last : end;
            for (LocalDate date = from; !date.isAfter(to); date = date.plusDays(1)) {
                budget.spend(1);
                dates.add(date);
            }
        }

        private void offer(Collection<LocalDate> dates, ImportedName name) throws LocalizedIOException {
            for (LocalDate date : dates) {
                if (!candidates.add(new Candidate(date, name))) {
                    repeated++;
                } else if (candidates.size() > MAX_CANDIDATES) {
                    throw new LocalizedIOException(LocalizedMessage.of("import.problem.tooManyDates", MAX_CANDIDATES));
                }
            }
        }

        private void skip(NumberedEvent event, SkipReason reason) {
            skipped.add(new SkippedEvent(event.line(), event.event().name(), reason));
        }

        ImportAnalysis finish(int eventCount) {
            // Stable: the names of one date stay in the order of the calendar.
            List<Candidate> ordered = candidates.stream().sorted(Comparator.comparing(Candidate::date)).toList();
            skipped.sort(Comparator.comparingInt(SkippedEvent::line));
            return new ImportAnalysis(ordered, eventCount, repeated, outside, limitedSeries, skipped);
        }
    }
}
