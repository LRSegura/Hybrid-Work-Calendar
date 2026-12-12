package com.github.lrsegura.hybridworkcalendar.config;

import java.util.Optional;

/**
 * Theme saved in the configuration file, as the value of the {@code theme} property. The values
 * are stable names, independent of the menu labels and of the look and feel that shows them.
 */
public enum ThemePreference {

    LIGHT,
    DARK;

    /** The theme used when none is saved or the saved one cannot be used. */
    public static final ThemePreference DEFAULT = LIGHT;

    /**
     * Reads a saved value. Only the exact names are accepted, so that a typing mistake is reported
     * instead of being guessed.
     *
     * @param text the property value, already stripped
     * @return the theme, or empty if the value is not one of the names
     */
    static Optional<ThemePreference> parse(String text) {
        for (ThemePreference theme : values()) {
            if (theme.name().equals(text)) {
                return Optional.of(theme);
            }
        }
        return Optional.empty();
    }
}
