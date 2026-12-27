package com.github.lrsegura.hybridworkcalendar.domain;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

import com.github.lrsegura.hybridworkcalendar.domain.VacationOutcome.Invalid;
import com.github.lrsegura.hybridworkcalendar.domain.VacationOutcome.Problem;
import com.github.lrsegura.hybridworkcalendar.domain.VacationResult.WorkModeDays;

/**
 * Calculates a vacation from its start and its number of working days. Weekends, registered
 * holidays and company days off are never spent, so they lengthen the vacation by themselves. The schedule changes no
 * date: it only tells, if it is hybrid, how many of the days spent were on-site.
 */
public final class VacationCalculator {

    private VacationCalculator() {
    }

    /**
     * Calculates a vacation that is not saved yet, which cannot start on a past date.
     *
     * @return as {@link #calculate}, or {@link Problem#START_IN_PAST}
     */
    public static VacationOutcome calculateNew(VacationRequest request, HolidayCalendar holidays, WorkSchedule schedule,
            PlanningHorizon horizon) {
        return horizon.includes(request.start()) ? calculate(request, holidays, schedule, horizon)
                : new Invalid(request, Problem.START_IN_PAST);
    }

    /**
     * Calculates a vacation, whole, whether it has started or not: the days already spent are needed
     * for its end.
     *
     * @param request  the start and the number of days
     * @param holidays the registered holidays and company days off
     * @param schedule the active schedule, or null when there is none
     * @param horizon  the current date, before which no work mode is known
     * @return the result, or why the request has none; the request is never adjusted
     * @throws NullPointerException if the request or the holidays are null
     */
    public static VacationOutcome calculate(VacationRequest request, HolidayCalendar holidays, WorkSchedule schedule,
            PlanningHorizon horizon) {
        Objects.requireNonNull(request, "Request must not be null.");
        Objects.requireNonNull(holidays, "Holidays must not be null.");
        LocalDate start = request.start();
        if (CalendarMonth.isWeekend(start)) {
            return new Invalid(request, Problem.START_ON_WEEKEND);
        }
        if (holidays.isHoliday(start)) {
            return new Invalid(request, Problem.START_ON_HOLIDAY);
        }
        if (!holidays.isWorkingDay(start)) {
            return new Invalid(request, Problem.START_ON_COMPANY_DAY);
        }

        List<LocalDate> charged = new ArrayList<>(request.days());
        int weekdayHolidays = 0;
        int weekdayCompanyDays = 0;
        LocalDate date = start;
        while (true) {
            if (holidays.isWorkingDay(date)) {
                charged.add(date);
            } else if (!CalendarMonth.isWeekend(date)) {
                // A date with both reasons is one day, counted as the holiday it is.
                if (holidays.isHoliday(date)) {
                    weekdayHolidays++;
                } else {
                    weekdayCompanyDays++;
                }
            }
            if (charged.size() == request.days()) {
                break;
            }
            if (date.equals(PlannerDates.LAST)) {
                return new Invalid(request, Problem.OUTSIDE_SUPPORTED_DATES);
            }
            date = date.plusDays(1);
        }

        LocalDate end = date;
        LocalDate returnToWork = nextWorkingDay(end, 1, holidays);
        LocalDate workedBefore = nextWorkingDay(start, -1, holidays);
        if (returnToWork == null || workedBefore == null) {
            return new Invalid(request, Problem.OUTSIDE_SUPPORTED_DATES);
        }
        return new VacationResult(request, end, returnToWork, workedBefore.plusDays(1), returnToWork.minusDays(1),
                charged, weekdayHolidays, weekdayCompanyDays,
                // All or nothing: part of the days would look like a count of the whole vacation.
                horizon.assignsAll(charged, schedule) ? Optional.of(countModes(charged, schedule)) : Optional.empty());
    }

    /** The closest working day after (step 1) or before (step -1) a date, or null beyond the supported dates. */
    private static LocalDate nextWorkingDay(LocalDate from, int step, HolidayCalendar holidays) {
        LocalDate date = from;
        do {
            date = date.plusDays(step);
            if (!PlannerDates.isSupported(date)) {
                return null;
            }
        } while (!holidays.isWorkingDay(date));
        return date;
    }

    private static WorkModeDays countModes(List<LocalDate> charged, WorkSchedule schedule) {
        int onSite = Math.toIntExact(
                charged.stream().filter(date -> schedule.getWorkMode(date) == WorkMode.ON_SITE).count());
        return new WorkModeDays(onSite, charged.size() - onSite);
    }
}
