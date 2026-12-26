package com.github.lrsegura.hybridworkcalendar.config;

import java.util.Objects;
import java.util.Optional;

import com.github.lrsegura.hybridworkcalendar.domain.HolidayCalendar;
import com.github.lrsegura.hybridworkcalendar.domain.VacationRequest;
import com.github.lrsegura.hybridworkcalendar.i18n.LocalizedMessage;

/**
 * The holidays and the saved vacation plan of the configuration file (RF-17). They are read
 * independently of each other and of the cycle and preferences, so one invalid entry discards
 * nothing else. The warnings name entries of the user's file, so they are shown but never logged.
 *
 * @param holidays        the valid holiday entries
 * @param holidayWarning  names the holiday entries that are not valid and were left out
 * @param vacation        the saved request; its start may have become a holiday, which only its
 *                        calculation tells
 * @param vacationWarning why the saved request cannot be read
 */
public record StoredPlanner(HolidayCalendar holidays, Optional<LocalizedMessage> holidayWarning,
        Optional<VacationRequest> vacation, Optional<LocalizedMessage> vacationWarning) {

    /** No holidays and no saved plan, as in a file written before the planner existed. */
    public static final StoredPlanner EMPTY = new StoredPlanner(HolidayCalendar.empty(), Optional.empty(),
            Optional.empty(), Optional.empty());

    public StoredPlanner {
        Objects.requireNonNull(holidays, "Holidays must not be null.");
        Objects.requireNonNull(holidayWarning, "Holiday warning must not be null.");
        Objects.requireNonNull(vacation, "Vacation must not be null.");
        Objects.requireNonNull(vacationWarning, "Vacation warning must not be null.");
        if (vacation.isPresent() && vacationWarning.isPresent()) {
            throw new IllegalArgumentException("A vacation with a warning is not a valid vacation.");
        }
    }
}
