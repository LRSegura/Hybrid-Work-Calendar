package com.github.lrsegura.hybridworkcalendar.imports;

import java.time.LocalDate;
import java.util.List;
import java.util.Objects;

/**
 * What a calendar offers to import in a range of years (RF-21): concrete dates, and what was left
 * out and why. Nothing in it says whether a date is a public holiday or a company day off, which no
 * calendar tells reliably: the user does.
 *
 * @param candidates    the dates with their names, by date and then in the order of the calendar;
 *                      one date may have several names, but the same name only once
 * @param eventCount    the events read, those left out included
 * @param repeatedDates how many times a date came again with the same name
 * @param datesOutside  the dates outside the years, of the events that do not repeat
 * @param limitedSeries the repeating events, whose dates were looked for in the years only
 * @param skipped       the events that offer no date, in the order of the calendar
 */
public record ImportAnalysis(List<Candidate> candidates, int eventCount, int repeatedDates, long datesOutside,
        int limitedSeries, List<SkippedEvent> skipped) {

    /**
     * A date a calendar offers.
     *
     * @param name the name of the event as the calendar has it, without surrounding whitespace, or
     *             empty; it may not be valid as the name of a registered day
     */
    public record Candidate(LocalDate date, String name) {

        public Candidate {
            Objects.requireNonNull(date, "Date must not be null.");
            Objects.requireNonNull(name, "Name must not be null.");
        }
    }

    /**
     * An event that offers no date.
     *
     * @param line the line of the calendar where it begins, counted from 1
     * @param name its name, or empty
     */
    public record SkippedEvent(int line, String name, SkipReason reason) {

        public SkippedEvent {
            Objects.requireNonNull(name, "Name must not be null.");
            Objects.requireNonNull(reason, "Reason must not be null.");
        }
    }

    public ImportAnalysis {
        candidates = List.copyOf(candidates);
        skipped = List.copyOf(skipped);
    }

    /** Only the numbers: the dates and names are the user's and do not belong in a log. */
    @Override
    public String toString() {
        return "ImportAnalysis[" + candidates.size() + " candidates, " + eventCount + " events, " + skipped.size()
                + " skipped]";
    }
}
