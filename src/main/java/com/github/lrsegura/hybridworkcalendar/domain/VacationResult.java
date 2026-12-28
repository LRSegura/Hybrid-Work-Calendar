package com.github.lrsegura.hybridworkcalendar.domain;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * A calculated vacation, as {@link VacationCalculator} derives it from a request. Every interval
 * is inclusive at both ends.
 *
 * @param request         the start and the number of days asked for
 * @param end             the last vacation day spent
 * @param returnToWork    the first working day after the end
 * @param restStart       first of the consecutive days off, which include the non-working days
 *                        immediately before the vacation
 * @param restEnd         last of the consecutive days off, the day before the return to work
 * @param chargedDates    the working days spent, in order: exactly as many as asked for
 * @param weekdayHolidays registered holidays from Monday to Friday between the start and the end
 * @param weekdayCompanyDays company days off from Monday to Friday between the start and the end
 *                        that are not holidays too, so that no date is in both counts
 * @param workModeDays    the spent days by work mode, or empty unless a hybrid schedule assigns one to
 *                        every spent day: unknown or not applicable, which is not the same as none
 */
public record VacationResult(VacationRequest request, LocalDate end, LocalDate returnToWork, LocalDate restStart,
        LocalDate restEnd, List<LocalDate> chargedDates, int weekdayHolidays, int weekdayCompanyDays,
        Optional<WorkModeDays> workModeDays) implements VacationOutcome {

    public VacationResult {
        Objects.requireNonNull(request, "Request must not be null.");
        Objects.requireNonNull(end, "End must not be null.");
        Objects.requireNonNull(returnToWork, "Return to work must not be null.");
        Objects.requireNonNull(restStart, "Rest start must not be null.");
        Objects.requireNonNull(restEnd, "Rest end must not be null.");
        chargedDates = List.copyOf(chargedDates);
        Objects.requireNonNull(workModeDays, "Work mode days must not be null.");
    }

    /**
     * The vacation days spent by the mode they were scheduled in. Weekends, holidays and company
     * days off are never spent, so they are in neither count.
     *
     * @param onSite on-site days avoided
     * @param remote remote days covered
     */
    public record WorkModeDays(int onSite, int remote) {
    }

    public LocalDate start() {
        return request.start();
    }

    /** Days from the start to the end, the non-working days between them included. */
    public int calendarDays() {
        return daysBetween(start(), end);
    }

    /** Consecutive days off, the non-working days next to the vacation included. */
    public int continuousDaysOff() {
        return daysBetween(restStart, restEnd);
    }

    /** Tells whether a vacation day is spent on a date; never true for a non-working day. */
    public boolean isCharged(LocalDate date) {
        return Collections.binarySearch(chargedDates, date) >= 0;
    }

    /** Tells whether a date is one of the consecutive days off, spent or not. */
    public boolean isDayOff(LocalDate date) {
        return !date.isBefore(restStart) && !date.isAfter(restEnd);
    }

    /** Whether the user is back at work, or was, on a date: nothing of the vacation is left to plan. */
    public boolean isCompleted(PlanningHorizon horizon) {
        return !returnToWork.isAfter(horizon.asOf());
    }

    /** Whether the vacation has started and is not completed. */
    public boolean isInProgress(PlanningHorizon horizon) {
        return !start().isAfter(horizon.asOf()) && !isCompleted(horizon);
    }

    private static int daysBetween(LocalDate first, LocalDate last) {
        return Math.toIntExact(ChronoUnit.DAYS.between(first, last) + 1);
    }
}
