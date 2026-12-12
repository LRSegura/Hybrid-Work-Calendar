package com.github.lrsegura.hybridworkcalendar.config;

import java.util.Objects;
import java.util.Optional;

import com.github.lrsegura.hybridworkcalendar.domain.WorkSchedule;

/**
 * Outcome of reading the configuration file at startup.
 *
 * @param status   what was found
 * @param schedule the restored cycle; present only for {@link Status#RESTORED}
 * @param warning  English explanation; present only for {@link Status#INVALID} and {@link Status#UNAVAILABLE}
 */
public record ConfigLoadResult(Status status, Optional<WorkSchedule> schedule, Optional<String> warning) {

    /** What the configuration file contained. */
    public enum Status {
        /** The file did not exist and was created without a cycle (first start). */
        CREATED,
        /** The file is valid and holds no cycle. */
        NO_CYCLE,
        /** The file is valid and holds a cycle. */
        RESTORED,
        /** The file exists but its content cannot be used; it was left unchanged. */
        INVALID,
        /** The file could not be read, or could not be created on first start. */
        UNAVAILABLE
    }

    public ConfigLoadResult {
        Objects.requireNonNull(status, "Status must not be null.");
        Objects.requireNonNull(schedule, "Schedule must not be null.");
        Objects.requireNonNull(warning, "Warning must not be null.");
        if (schedule.isPresent() != (status == Status.RESTORED)) {
            throw new IllegalArgumentException("Only a RESTORED result carries a schedule.");
        }
        if (warning.isPresent() != (status == Status.INVALID || status == Status.UNAVAILABLE)) {
            throw new IllegalArgumentException("Only INVALID and UNAVAILABLE results carry a warning.");
        }
    }

    static ConfigLoadResult created() {
        return new ConfigLoadResult(Status.CREATED, Optional.empty(), Optional.empty());
    }

    static ConfigLoadResult noCycle() {
        return new ConfigLoadResult(Status.NO_CYCLE, Optional.empty(), Optional.empty());
    }

    static ConfigLoadResult restored(WorkSchedule schedule) {
        return new ConfigLoadResult(Status.RESTORED, Optional.of(schedule), Optional.empty());
    }

    static ConfigLoadResult invalid(String warning) {
        return new ConfigLoadResult(Status.INVALID, Optional.empty(), Optional.of(warning));
    }

    static ConfigLoadResult unavailable(String warning) {
        return new ConfigLoadResult(Status.UNAVAILABLE, Optional.empty(), Optional.of(warning));
    }
}
