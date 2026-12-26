package com.github.lrsegura.hybridworkcalendar.config;

import java.util.Objects;
import java.util.Optional;

import com.github.lrsegura.hybridworkcalendar.domain.WorkSchedule;
import com.github.lrsegura.hybridworkcalendar.i18n.ApplicationLanguage;
import com.github.lrsegura.hybridworkcalendar.i18n.LocalizedMessage;

/**
 * Outcome of reading the configuration file at startup. The cycle, the theme and the language are
 * read independently: an invalid cycle does not discard a valid theme or language, nor the other
 * way round. Warnings are messages, put into words in the language the window shows them in.
 *
 * @param status          what was found for the cycle
 * @param schedule        the restored schedule, of any type; present only for {@link Status#RESTORED}
 * @param warning         why the cycle cannot be used; present only for {@link Status#INVALID} and
 *                        {@link Status#UNAVAILABLE}
 * @param theme           the theme the file holds; a file without {@code theme} holds {@link ThemePreference#LIGHT}.
 *                        Empty when the file could not be read or created, has an unknown schema, or holds a
 *                        theme value that is not valid
 * @param themeWarning    explanation of an invalid {@code theme} value; the cycle is not affected
 * @param language        the language the file holds; a file without {@code language} holds
 *                        {@link ApplicationLanguage#ENGLISH}. Empty as for the theme
 * @param languageWarning explanation of an invalid {@code language} value; the cycle and theme are not affected
 * @param planner         the holidays and the saved vacation plan; empty when the file could not be read or has an
 *                        unknown schema
 * @param lastHybrid      the hybrid cycle kept while the restored schedule is not hybrid; empty otherwise
 */
public record ConfigLoadResult(Status status, Optional<WorkSchedule> schedule, Optional<LocalizedMessage> warning,
        Optional<ThemePreference> theme, Optional<LocalizedMessage> themeWarning,
        Optional<ApplicationLanguage> language, Optional<LocalizedMessage> languageWarning,
        StoredPlanner planner, StoredHybrid lastHybrid) {

    /** What the configuration file contained. */
    public enum Status {
        /** The file did not exist and was created without a cycle (first start). */
        CREATED,
        /** The file is valid and holds no cycle. */
        NO_CYCLE,
        /** The file is valid and holds a schedule of any type. */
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
        Objects.requireNonNull(language, "Language must not be null.");
        Objects.requireNonNull(languageWarning, "Language warning must not be null.");
        Objects.requireNonNull(planner, "Planner must not be null.");
        Objects.requireNonNull(lastHybrid, "Last hybrid cycle must not be null.");
        if (schedule.isPresent() != (status == Status.RESTORED)) {
            throw new IllegalArgumentException("Only a RESTORED result carries a schedule.");
        }
        if (warning.isPresent() != (status == Status.INVALID || status == Status.UNAVAILABLE)) {
            throw new IllegalArgumentException("Only INVALID and UNAVAILABLE results carry a warning.");
        }
        if (theme.isPresent() && themeWarning.isPresent()) {
            throw new IllegalArgumentException("A theme with a warning is not a valid theme.");
        }
        if (language.isPresent() && languageWarning.isPresent()) {
            throw new IllegalArgumentException("A language with a warning is not a valid language.");
        }
        if (status == Status.UNAVAILABLE && (theme.isPresent() || themeWarning.isPresent()
                || language.isPresent() || languageWarning.isPresent())) {
            throw new IllegalArgumentException("An unavailable file holds no preferences.");
        }
        if (status == Status.UNAVAILABLE && !planner.equals(StoredPlanner.EMPTY)) {
            throw new IllegalArgumentException("An unavailable file holds no holidays and no plan.");
        }
        if (!lastHybrid.equals(StoredHybrid.EMPTY) && schedule.filter(active -> !active.isHybrid()).isEmpty()) {
            throw new IllegalArgumentException("Only a schedule that is not hybrid keeps the last hybrid cycle.");
        }
    }

    /** A result without holidays, a saved vacation plan or a last hybrid cycle. */
    public ConfigLoadResult(Status status, Optional<WorkSchedule> schedule, Optional<LocalizedMessage> warning,
            Optional<ThemePreference> theme, Optional<LocalizedMessage> themeWarning,
            Optional<ApplicationLanguage> language, Optional<LocalizedMessage> languageWarning) {
        this(status, schedule, warning, theme, themeWarning, language, languageWarning, StoredPlanner.EMPTY,
                StoredHybrid.EMPTY);
    }

    /** The same result with the holidays and the vacation plan read from the file. */
    ConfigLoadResult withPlanner(StoredPlanner planner) {
        return new ConfigLoadResult(status, schedule, warning, theme, themeWarning, language, languageWarning, planner,
                lastHybrid);
    }

    /** The same result with the last hybrid cycle read from the file. */
    ConfigLoadResult withLastHybrid(StoredHybrid lastHybrid) {
        return new ConfigLoadResult(status, schedule, warning, theme, themeWarning, language, languageWarning, planner,
                lastHybrid);
    }

    /** Returns the theme to start with: the saved one, or {@link ThemePreference#DEFAULT}. */
    public ThemePreference startupTheme() {
        return theme.orElse(ThemePreference.DEFAULT);
    }

    /** Returns the language to start with: the saved one, or {@link ApplicationLanguage#DEFAULT}. */
    public ApplicationLanguage startupLanguage() {
        return language.orElse(ApplicationLanguage.DEFAULT);
    }

    static ConfigLoadResult created() {
        return of(Status.CREATED, null, null, StoredPreferences.DEFAULTS);
    }

    static ConfigLoadResult noCycle(StoredPreferences preferences) {
        return of(Status.NO_CYCLE, null, null, preferences);
    }

    static ConfigLoadResult restored(WorkSchedule schedule, StoredPreferences preferences) {
        return of(Status.RESTORED, schedule, null, preferences);
    }

    static ConfigLoadResult invalid(LocalizedMessage warning, StoredPreferences preferences) {
        return of(Status.INVALID, null, warning, preferences);
    }

    static ConfigLoadResult unavailable(LocalizedMessage warning) {
        return of(Status.UNAVAILABLE, null, warning, StoredPreferences.UNKNOWN);
    }

    private static ConfigLoadResult of(Status status, WorkSchedule schedule, LocalizedMessage warning,
            StoredPreferences preferences) {
        return new ConfigLoadResult(status, Optional.ofNullable(schedule), Optional.ofNullable(warning),
                preferences.theme(), preferences.themeWarning(), preferences.language(), preferences.languageWarning());
    }

    /**
     * The {@code theme} and {@code language} entries as read from a file: for each, a valid value,
     * or a warning, or neither (a file whose content cannot be trusted).
     */
    record StoredPreferences(Optional<ThemePreference> theme, Optional<LocalizedMessage> themeWarning,
            Optional<ApplicationLanguage> language, Optional<LocalizedMessage> languageWarning) {

        static final StoredPreferences UNKNOWN = new StoredPreferences(Optional.empty(), Optional.empty(),
                Optional.empty(), Optional.empty());
        static final StoredPreferences DEFAULTS = of(ThemePreference.DEFAULT, ApplicationLanguage.DEFAULT);

        static StoredPreferences of(ThemePreference theme, ApplicationLanguage language) {
            return new StoredPreferences(Optional.of(theme), Optional.empty(), Optional.of(language), Optional.empty());
        }
    }
}
