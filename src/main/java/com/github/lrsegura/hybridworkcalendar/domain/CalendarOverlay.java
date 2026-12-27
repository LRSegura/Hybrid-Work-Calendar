package com.github.lrsegura.hybridworkcalendar.domain;

import java.time.LocalDate;
import java.util.Objects;
import java.util.Optional;

/**
 * What the planner adds on top of a calendar: the registered public holidays and company days off,
 * and one valid vacation, if any. It is kept apart from the work modes, which it never changes, and is immutable, so an
 * export can capture it.
 */
public record CalendarOverlay(HolidayCalendar holidays, Optional<VacationResult> vacation) {

    /** Neither holidays nor a vacation. */
    public static final CalendarOverlay NONE = new CalendarOverlay(HolidayCalendar.empty(), Optional.empty());

    /** How a date takes part in the vacation. */
    public enum VacationDay {
        /** The date is not one of the days off. */
        NONE,
        /** A vacation day is spent on it. */
        CHARGED,
        /** A weekend, holiday or company day off within or next to the vacation: a day off that spends nothing. */
        DAY_OFF
    }

    /** What the overlay says about one date, which may be a public holiday and a company day off at once. */
    public record DayStatus(Optional<Holiday> holiday, Optional<CompanyDayOff> companyDay, VacationDay vacation) {

        public static final DayStatus NONE = new DayStatus(Optional.empty(), Optional.empty(), VacationDay.NONE);

        public DayStatus {
            Objects.requireNonNull(holiday, "Holiday must not be null.");
            Objects.requireNonNull(companyDay, "Company day off must not be null.");
            Objects.requireNonNull(vacation, "Vacation day must not be null.");
        }
    }

    public CalendarOverlay {
        Objects.requireNonNull(holidays, "Holidays must not be null.");
        Objects.requireNonNull(vacation, "Vacation must not be null.");
    }

    /**
     * What is marked on a date as of a day: nothing on a past date, whose holidays and vacation days
     * are kept but no longer planned (RF-25).
     */
    public DayStatus statusOf(LocalDate date, PlanningHorizon horizon) {
        return horizon.includes(date) ? statusOf(date) : DayStatus.NONE;
    }

    /** What the overlay has on a date, past or not. */
    DayStatus statusOf(LocalDate date) {
        VacationDay day = vacation.map(result -> result.isCharged(date) ? VacationDay.CHARGED
                : result.isDayOff(date) ? VacationDay.DAY_OFF : VacationDay.NONE).orElse(VacationDay.NONE);
        return new DayStatus(holidays.find(date), holidays.findCompanyDay(date), day);
    }
}
