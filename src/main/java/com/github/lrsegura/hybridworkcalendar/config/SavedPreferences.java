package com.github.lrsegura.hybridworkcalendar.config;

import java.util.Objects;
import java.util.Optional;

import com.github.lrsegura.hybridworkcalendar.domain.WorkSchedule;
import com.github.lrsegura.hybridworkcalendar.i18n.ApplicationLanguage;

/**
 * What a configuration file holds after a cycle save besides the schedule saved. A cycle save keeps
 * the stored preferences, so the window can tell whether the file still holds its own, and decides
 * from the file which hybrid cycle is kept, so the window holds the same one.
 *
 * @param theme    the theme of the file, which a cycle save writes; {@link ThemePreference#DEFAULT}
 *                 when it held none or an invalid one
 * @param language the valid language the file holds: {@link ApplicationLanguage#DEFAULT} when it
 *                 holds none, as files written before the entry existed, and empty when it holds an
 *                 empty or unknown value, which a cycle save keeps as written. English is then the
 *                 language that takes effect, but not one the file holds, so choosing it saves it.
 * @param lastHybrid the last hybrid cycle the file keeps, when the schedule saved is not hybrid;
 *                 empty when there was none, or when its entries are not valid
 */
public record SavedPreferences(ThemePreference theme, Optional<ApplicationLanguage> language,
        Optional<WorkSchedule> lastHybrid) {

    public SavedPreferences {
        Objects.requireNonNull(theme, "Theme must not be null.");
        Objects.requireNonNull(language, "Language must not be null.");
        Objects.requireNonNull(lastHybrid, "Last hybrid cycle must not be null.");
    }

    /** The preferences of a file that keeps no hybrid cycle besides the active schedule. */
    public SavedPreferences(ThemePreference theme, Optional<ApplicationLanguage> language) {
        this(theme, language, Optional.empty());
    }
}
