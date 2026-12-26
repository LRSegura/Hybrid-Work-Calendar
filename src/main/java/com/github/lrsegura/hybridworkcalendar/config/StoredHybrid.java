package com.github.lrsegura.hybridworkcalendar.config;

import java.util.Objects;
import java.util.Optional;

import com.github.lrsegura.hybridworkcalendar.domain.WorkSchedule;
import com.github.lrsegura.hybridworkcalendar.i18n.LocalizedMessage;

/**
 * The last hybrid cycle, which the configuration file keeps while a schedule that is not hybrid is
 * active (RF-18), so that the user can go back to it. It is never active by itself.
 *
 * @param schedule the cycle, or empty when the file keeps none or an invalid one
 * @param warning  why the entries of the file cannot be used; the active schedule is not affected
 */
public record StoredHybrid(Optional<WorkSchedule> schedule, Optional<LocalizedMessage> warning) {

    /** The file keeps no cycle, which is not an error. */
    static final StoredHybrid EMPTY = new StoredHybrid(Optional.empty(), Optional.empty());

    public StoredHybrid {
        Objects.requireNonNull(schedule, "Schedule must not be null.");
        Objects.requireNonNull(warning, "Warning must not be null.");
        if (schedule.isPresent() && warning.isPresent()) {
            throw new IllegalArgumentException("A cycle with a warning is not a valid cycle.");
        }
        if (schedule.isPresent() && !schedule.get().isHybrid()) {
            throw new IllegalArgumentException("Only a hybrid cycle is kept.");
        }
    }
}
