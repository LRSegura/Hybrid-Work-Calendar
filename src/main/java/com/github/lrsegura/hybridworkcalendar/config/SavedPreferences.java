package com.github.lrsegura.hybridworkcalendar.config;

import com.github.lrsegura.hybridworkcalendar.i18n.ApplicationLanguage;
import java.util.Objects;

/**
 * The preferences a configuration file holds after a cycle save, as they take effect: a cycle
 * save keeps the stored ones, so the window can tell whether the file still holds its own.
 *
 * @param theme    the theme of the file; {@link ThemePreference#DEFAULT} when it holds none or an invalid one
 * @param language the language of the file; {@link ApplicationLanguage#DEFAULT} when it holds none or an invalid one
 */
public record SavedPreferences(ThemePreference theme, ApplicationLanguage language) {

    public SavedPreferences {
        Objects.requireNonNull(theme, "Theme must not be null.");
        Objects.requireNonNull(language, "Language must not be null.");
    }
}
