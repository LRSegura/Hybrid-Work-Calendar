package com.github.lrsegura.hybridworkcalendar.domain;

import java.time.LocalDate;
import java.util.Objects;

/**
 * A public holiday the user registered, by hand or from a calendar: one concrete date, which never
 * repeats by itself, and an optional name in the user's own words.
 *
 * @param date the date, in the years {@linkplain PlannerDates 0001 to 9999}; weekends are allowed
 * @param name the name without surrounding whitespace, or an empty text for none
 */
public record Holiday(LocalDate date, String name) implements RegisteredDay {

    /** Longest name, in Unicode code points. */
    public static final int MAX_NAME_LENGTH = 120;

    /**
     * Creates a holiday, trimming its name.
     *
     * @throws NullPointerException     if an argument is null
     * @throws IllegalArgumentException if the date is not supported or the name is not valid
     */
    public Holiday {
        PlannerDates.requireSupported(date, "Holiday date");
        name = Objects.requireNonNull(name, "Holiday name must not be null.").strip();
        if (!isValidName(name)) {
            // The name itself is the user's: it is left out, since messages may reach a log.
            throw new IllegalArgumentException("Holiday name must have at most " + MAX_NAME_LENGTH
                    + " characters and no line breaks or control characters.");
        }
    }

    @Override
    public DayCategory category() {
        return DayCategory.PUBLIC_HOLIDAY;
    }

    /**
     * Tells whether a name of a registered day is short enough and on one line, once trimmed. An
     * empty name is valid.
     */
    public static boolean isValidName(String name) {
        String trimmed = name.strip();
        // A character is at most two units: a longer text is not read to count them.
        return trimmed.length() <= 2 * MAX_NAME_LENGTH
                && trimmed.codePointCount(0, trimmed.length()) <= MAX_NAME_LENGTH
                && !hasForbiddenCharacters(trimmed);
    }

    /**
     * Tells whether a text has a character that no name can have: a line break, a control character
     * or half of one. Unlike {@link #isValidName}, it looks at the ends of the text too.
     */
    public static boolean hasForbiddenCharacters(String text) {
        return text.codePoints().anyMatch(Holiday::isForbidden);
    }

    /** Tells whether no name can have a character. */
    public static boolean isForbidden(int codePoint) {
        return switch (Character.getType(codePoint)) {
            // An unpaired surrogate cannot be written to a UTF-8 file.
            case Character.CONTROL, Character.LINE_SEPARATOR, Character.PARAGRAPH_SEPARATOR, Character.SURROGATE -> true;
            default -> false;
        };
    }
}
