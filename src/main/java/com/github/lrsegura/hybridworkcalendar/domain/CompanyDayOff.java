package com.github.lrsegura.hybridworkcalendar.domain;

import java.time.LocalDate;
import java.util.Objects;

/**
 * A full day the company gives off for its own reasons (RF-22), such as an event or an extra day
 * at the end of the year. It is not a public holiday, even on the date of one, and it is not a
 * vacation day either: nobody spends one on it.
 *
 * @param date the date, in the years {@linkplain PlannerDates 0001 to 9999}; weekends are allowed
 * @param name the reason, as {@linkplain Holiday#isValidName valid} as the name of a holiday, or an
 *             empty text for none
 */
public record CompanyDayOff(LocalDate date, String name) implements RegisteredDay {

    /**
     * Creates a company day off, trimming its name.
     *
     * @throws NullPointerException     if an argument is null
     * @throws IllegalArgumentException if the date is not supported or the name is not valid
     */
    public CompanyDayOff {
        PlannerDates.requireSupported(date, "Company day off date");
        name = Objects.requireNonNull(name, "Company day off name must not be null.").strip();
        if (!Holiday.isValidName(name)) {
            // The name itself is the user's: it is left out, since messages may reach a log.
            throw new IllegalArgumentException("Company day off name must have at most " + Holiday.MAX_NAME_LENGTH
                    + " characters and no line breaks or control characters.");
        }
    }

    @Override
    public DayCategory category() {
        return DayCategory.COMPANY_DAY_OFF;
    }
}
