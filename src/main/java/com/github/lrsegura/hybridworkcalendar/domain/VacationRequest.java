package com.github.lrsegura.hybridworkcalendar.domain;

import java.time.LocalDate;

/**
 * What the user asks for: the first day of a vacation and how many working days to spend. Only
 * this is ever saved; {@link VacationCalculator} derives everything else. Whether the start is a
 * working day depends on the holidays, so it is the calculator that checks it.
 *
 * @param start the first vacation day, in the years {@linkplain PlannerDates 0001 to 9999}
 * @param days  working days to spend, from {@value #MIN_DAYS} to {@value #MAX_DAYS}
 */
public record VacationRequest(LocalDate start, int days) {

    // Practical limits of one request, not an entitlement.
    public static final int MIN_DAYS = 1;
    public static final int MAX_DAYS = 366;
    public static final int DEFAULT_DAYS = 20;

    /**
     * @throws NullPointerException     if the start is null
     * @throws IllegalArgumentException if the start is not supported or the count is out of range
     */
    public VacationRequest {
        PlannerDates.requireSupported(start, "Vacation start");
        if (!isValidDayCount(days)) {
            throw new IllegalArgumentException("Vacation days must be between " + MIN_DAYS + " and " + MAX_DAYS
                    + ", but was " + days + ".");
        }
    }

    public static boolean isValidDayCount(int days) {
        return days >= MIN_DAYS && days <= MAX_DAYS;
    }
}
