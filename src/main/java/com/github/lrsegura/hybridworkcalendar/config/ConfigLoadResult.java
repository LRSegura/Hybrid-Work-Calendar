package com.github.lrsegura.hybridworkcalendar.config;

import java.util.Objects;
import java.util.Optional;

import com.github.lrsegura.hybridworkcalendar.domain.WorkSchedule;

/**
 * Outcome of reading the configuration file at startup. The cycle and the theme are read
 * independently: an invalid cycle does not discard a valid theme, nor the other way round.
 *
 * @param status       what was found for the cycle
 * @param schedule     the restored schedule, weekly or single-day; present only for {@link Status#RESTORED}
 * @param warning      English explanation; present only for {@link Status#INVALID} and {@link Status#UNAVAILABLE}
 * @param theme        the theme the file holds; a file without {@code theme} holds {@link ThemePreference#LIGHT}.
 *                     Empty when the file could not be read or created, has an unknown schema, or holds a
 *                     theme value that is not valid
 * @param themeWarning English explanation of an invalid {@code theme} value; the cycle is not affected
 */
public record ConfigLoadResult(Status status, Optional<WorkSchedule> schedule, Optional<String> warning,
        Optional<ThemePreference> theme, Optional<String> themeWarning) {

    /** What the configuration file contained. */
    public enum Status {
        /** The file did not exist and was created without a cycle (first start). */
        CREATED,
        /** The file is valid and holds no cycle. */
        NO_CYCLE,
        /** The file is valid and holds a schedule of either type. */
        RESTORED,
        /** The file exists but its cycle cannot be used; it was left unchanged. */
        INVALID,
        /** The file could not be read, or could not be created on first start. */
        UNAVAILABLE
    }

    public ConfigLoadResult {
        Objects.requireNonNull(status, "Status must not be null.");
        Objects.requireNonNull(schedule, "Schedule must not be null.");
        Objects.requireNonNull(warning, "Warning must not be null.");
        Objects.requireNonNull(theme, "Theme must not be null.");
        Objects.requireNonNull(themeWarning, "Theme warning must not be null.");
        if (schedule.isPresent() != (status == Status.RESTORED)) {
            throw new IllegalArgumentException("Only a RESTORED result carries a schedule.");
        }
        if (warning.isPresent() != (status == Status.INVALID || status == Status.UNAVAILABLE)) {
            throw new IllegalArgumentException("Only INVALID and UNAVAILABLE results carry a warning.");
        }
        if (theme.isPresent() && themeWarning.isPresent()) {
            throw new IllegalArgumentException("A theme with a warning is not a valid theme.");
        }
        if (status == Status.UNAVAILABLE && (theme.isPresent() || themeWarning.isPresent())) {
            throw new IllegalArgumentException("An unavailable file holds no theme.");
        }
    }

    /** Returns the theme to start with: the saved one, or {@link ThemePreference#DEFAULT}. */
    public ThemePreference startupTheme() {
        return theme.orElse(ThemePreference.DEFAULT);
    }

    static ConfigLoadResult created() {
        return new ConfigLoadResult(Status.CREATED, Optional.empty(), Optional.empty(),
                Optional.of(ThemePreference.DEFAULT), Optional.empty());
    }

    static ConfigLoadResult noCycle(StoredTheme theme) {
        return new ConfigLoadResult(Status.NO_CYCLE, Optional.empty(), Optional.empty(), theme.theme(), theme.warning());
    }

    static ConfigLoadResult restored(WorkSchedule schedule, StoredTheme theme) {
        return new ConfigLoadResult(Status.RESTORED, Optional.of(schedule), Optional.empty(), theme.theme(),
                theme.warning());
    }

    static ConfigLoadResult invalid(String warning, StoredTheme theme) {
        return new ConfigLoadResult(Status.INVALID, Optional.empty(), Optional.of(warning), theme.theme(),
                theme.warning());
    }

    static ConfigLoadResult unavailable(String warning) {
        return new ConfigLoadResult(Status.UNAVAILABLE, Optional.empty(), Optional.of(warning), Optional.empty(),
                Optional.empty());
    }

    /** The {@code theme} entry as read from a file: a valid theme, or a warning, or neither (unknown schema). */
    record StoredTheme(Optional<ThemePreference> theme, Optional<String> warning) {

        static final StoredTheme UNKNOWN = new StoredTheme(Optional.empty(), Optional.empty());

        static StoredTheme of(ThemePreference theme) {
            return new StoredTheme(Optional.of(theme), Optional.empty());
        }

        static StoredTheme invalid(String warning) {
            return new StoredTheme(Optional.empty(), Optional.of(warning));
        }
    }
}
