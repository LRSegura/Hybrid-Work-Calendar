package com.github.lrsegura.hybridworkcalendar.i18n;

import java.util.Locale;
import java.util.Optional;

/**
 * The languages of the user interface and of exported documents (RF-16). The constant names are
 * the values saved in the configuration file; do not rename them. English is the default whatever
 * the operating system's language: the application never picks a language by itself.
 */
public enum ApplicationLanguage {

    ENGLISH(Locale.ENGLISH, "English"),
    SPANISH(Locale.forLanguageTag("es"), "Espa\u00f1ol");

    /** The language of a first start, and of a file without a valid language. */
    public static final ApplicationLanguage DEFAULT = ENGLISH;

    private final Locale locale;
    private final String autonym;

    ApplicationLanguage(Locale locale, String autonym) {
        this.locale = locale;
        this.autonym = autonym;
    }

    /** The locale of the language's messages and of the Swing components that show them. */
    public Locale getLocale() {
        return locale;
    }

    /**
     * The name of the language in itself, such as {@code Español}, shown unchanged in every
     * language so that a user who chose a language by mistake can find their own again.
     */
    public String getAutonym() {
        return autonym;
    }

    /**
     * Reads a saved value: the exact constant name, such as {@code SPANISH}, so that a typing
     * mistake is reported rather than guessed.
     *
     * @return the language, or empty for any other value
     */
    public static Optional<ApplicationLanguage> parse(String value) {
        for (ApplicationLanguage language : values()) {
            if (language.name().equals(value)) {
                return Optional.of(language);
            }
        }
        return Optional.empty();
    }
}
