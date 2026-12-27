package com.github.lrsegura.hybridworkcalendar.domain;

import java.time.LocalDate;

/**
 * A date the user registered as not a working day (RF-17, RF-22): one concrete date, which never
 * repeats by itself, its {@link DayCategory category} and an optional name in the user's own
 * words. Within a category the date identifies it.
 */
public sealed interface RegisteredDay permits Holiday, CompanyDayOff {

    LocalDate date();

    /** The name without surrounding whitespace, or an empty text for none. */
    String name();

    DayCategory category();

    /**
     * Creates a day of a category, trimming its name.
     *
     * @throws IllegalArgumentException if the date is not supported or the name is not valid
     */
    static RegisteredDay of(DayCategory category, LocalDate date, String name) {
        return switch (category) {
            case PUBLIC_HOLIDAY -> new Holiday(date, name);
            case COMPANY_DAY_OFF -> new CompanyDayOff(date, name);
        };
    }
}
