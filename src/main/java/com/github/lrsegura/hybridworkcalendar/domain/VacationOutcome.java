package com.github.lrsegura.hybridworkcalendar.domain;

import java.util.Objects;

/** What {@link VacationCalculator} makes of a request: a {@link VacationResult}, or why there is none. */
public sealed interface VacationOutcome permits VacationResult, VacationOutcome.Invalid {

    /** Why a request has no result. The request itself is never adjusted to give one. */
    enum Problem {
        /** The start is past, and the vacation is a new one; see {@link VacationCalculator#calculateNew}. */
        START_IN_PAST,
        /** The start is a Saturday or Sunday, registered as a holiday or not. */
        START_ON_WEEKEND,
        /** The start is a registered holiday from Monday to Friday, also a company day off or not. */
        START_ON_HOLIDAY,
        /** The start is only a company day off, from Monday to Friday. */
        START_ON_COMPANY_DAY,
        /** The end, the return to work or the days off around it fall outside the supported years. */
        OUTSIDE_SUPPORTED_DATES
    }

    /** A request without a result. */
    record Invalid(VacationRequest request, Problem problem) implements VacationOutcome {

        public Invalid {
            Objects.requireNonNull(request, "Request must not be null.");
            Objects.requireNonNull(problem, "Problem must not be null.");
        }
    }

    VacationRequest request();
}
