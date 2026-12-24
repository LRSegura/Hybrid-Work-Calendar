package com.github.lrsegura.hybridworkcalendar.config;

import com.github.lrsegura.hybridworkcalendar.i18n.ApplicationLanguage;
import java.util.Objects;
import java.util.Optional;

/**
 * The preferences a configuration file holds after a cycle save: a cycle save keeps the stored
 * ones, so the window can tell whether the file still holds its own.
 *
 * @param theme    the theme of the file, which a cycle save writes; {@link ThemePreference#DEFAULT}
 *                 when it held none or an invalid one
 * @param language the valid language the file holds: {@link ApplicationLanguage#DEFAULT} when it
 *                 holds none, as files written before the entry existed, and empty when it holds an
 *                 empty or unknown value, which a cycle save keeps as written. English is then the
 *                 language that takes effect, but not one the file holds, so choosing it saves it.
 */
public record SavedPreferences(ThemePreference theme, Optional<ApplicationLanguage> language) {

    public SavedPreferences {
        Objects.requireNonNull(theme, "Theme must not be null.");
        Objects.requireNonNull(language, "Language must not be null.");
    }
}
