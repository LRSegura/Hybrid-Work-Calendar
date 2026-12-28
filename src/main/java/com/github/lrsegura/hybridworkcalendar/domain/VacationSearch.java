package com.github.lrsegura.hybridworkcalendar.domain;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.ToIntFunction;

import com.github.lrsegura.hybridworkcalendar.domain.VacationResult.WorkModeDays;

/**
 * A search for the best dates of a vacation (RF-17): every working day of an inclusive range is
 * tried once as its start, with {@link VacationCalculator}, the calculation of the manual planner.
 * The range is about the start only: a vacation may end after it.
 *
 * <p>The results are ordered by the objective, then by the other measures, all from more to fewer,
 * and the earliest start decides what is left, so the same search always gives the same order. A
 * past date is never a start (RF-25). The on-site days are unknown for a vacation with a day the
 * cycle does not cover: it is no candidate when they are the objective, and goes after those whose
 * on-site days are known, none included, where they only break a tie.
 *
 * @param first     the first possible start
 * @param last      the last possible start, at most {@link #MAX_RANGE_DAYS} days from the first
 * @param days      the vacation days to spend
 * @param objective what to look for first
 */
public record VacationSearch(LocalDate first, LocalDate last, int days, VacationObjective objective) {

    /** The longest range, both ends included: a leap year. It bounds the work of a search. */
    public static final int MAX_RANGE_DAYS = 366;

    /** Why two dates are not a range to search. */
    public enum RangeProblem {
        UNSUPPORTED_DATE, REVERSED, TOO_LONG,
        /** The range starts before the current date; see {@link #rangeProblem(LocalDate, LocalDate, PlanningHorizon)}. */
        STARTS_IN_PAST
    }

    public VacationSearch {
        Objects.requireNonNull(objective, "Objective must not be null.");
        rangeProblem(first, last).ifPresent(problem -> {
            throw new IllegalArgumentException("Not a range to search: " + first + " to " + last + ", " + problem + ".");
        });
        if (!VacationRequest.isValidDayCount(days)) {
            throw new IllegalArgumentException("Not a valid number of vacation days: " + days + ".");
        }
    }

    /** Returns what is wrong with a range of starts, or empty if it can be searched. */
    public static Optional<RangeProblem> rangeProblem(LocalDate first, LocalDate last) {
        if (!PlannerDates.isSupported(first) || !PlannerDates.isSupported(last)) {
            return Optional.of(RangeProblem.UNSUPPORTED_DATE);
        }
        if (last.isBefore(first)) {
            return Optional.of(RangeProblem.REVERSED);
        }
        return ChronoUnit.DAYS.between(first, last) >= MAX_RANGE_DAYS ? Optional.of(RangeProblem.TOO_LONG)
                : Optional.empty();
    }

    /** Returns what is wrong with a range the user asks for, which cannot start on a past date either. */
    public static Optional<RangeProblem> rangeProblem(LocalDate first, LocalDate last, PlanningHorizon horizon) {
        return rangeProblem(first, last)
                .or(() -> horizon.includes(first) ? Optional.empty() : Optional.of(RangeProblem.STARTS_IN_PAST));
    }

    /**
     * Returns every possible vacation, the best first. A start on a non-working day is not
     * moved to another date, and is no candidate, and neither is a past date.
     *
     * @param holidays the registered holidays and company days off
     * @param schedule the active schedule, or null
     * @param horizon  the current date, the same for the whole search
     * @throws IllegalArgumentException if the objective is on-site days and there is no hybrid
     *                                  schedule, without which they distinguish no start
     */
    public List<VacationResult> run(HolidayCalendar holidays, WorkSchedule schedule, PlanningHorizon horizon) {
        if (objective == VacationObjective.ON_SITE_DAYS && WorkSchedule.hybridCycleOf(schedule) == null) {
            throw new IllegalArgumentException("On-site days need an active hybrid schedule.");
        }
        List<VacationResult> candidates = new ArrayList<>();
        // Counted, not compared with the last date, whose next day may not be supported.
        long starts = ChronoUnit.DAYS.between(first, last) + 1;
        for (long offset = 0; offset < starts; offset++) {
            if (VacationCalculator.calculateNew(new VacationRequest(first.plusDays(offset), days), holidays, schedule,
                    horizon) instanceof VacationResult result
                    && (objective != VacationObjective.ON_SITE_DAYS || result.workModeDays().isPresent())) {
                candidates.add(result);
            }
        }
        candidates.sort(order());
        return List.copyOf(candidates);
    }

    private Comparator<VacationResult> order() {
        Comparator<VacationResult> daysOff = descending(VacationResult::continuousDaysOff);
        Comparator<VacationResult> holidays = descending(VacationResult::weekdayHolidays);
        // Unknown goes after every known count, zero too, and ties with unknown: without a hybrid
        // schedule it is the same for every candidate and decides nothing.
        Comparator<VacationResult> onSite = descending(result -> result.workModeDays().map(WorkModeDays::onSite).orElse(-1));
        Comparator<VacationResult> measures = switch (objective) {
            case CONTINUOUS_DAYS_OFF -> daysOff.thenComparing(onSite).thenComparing(holidays);
            case WEEKDAY_HOLIDAYS -> holidays.thenComparing(daysOff).thenComparing(onSite);
            case ON_SITE_DAYS -> onSite.thenComparing(daysOff).thenComparing(holidays);
        };
        return measures.thenComparing(VacationResult::start);
    }

    private static Comparator<VacationResult> descending(ToIntFunction<VacationResult> measure) {
        return Comparator.comparingInt(measure).reversed();
    }
}
