package com.github.lrsegura.hybridworkcalendar.imports;

import java.util.Objects;
import java.util.Optional;

import com.github.lrsegura.hybridworkcalendar.domain.Holiday;

/**
 * The name of an event as a calendar has it, checked and prepared once to be shown (RF-21). A name
 * may be as long as the calendar itself and be on thousands of dates, so everything that reads all
 * of it happens here, in the background: what it gives is short, and costs nothing to ask for again.
 *
 * <p>Two names are equal if the calendar has the same text for them, also when only their first
 * characters are shown. The whole text of a name that is not valid is never given, so that it cannot
 * be taken for one that is.
 */
public final class ImportedName {

    /** Why a name cannot be that of a registered day as it is. */
    public enum Problem {
        /** It has line breaks, control characters or half characters, at its ends too. */
        FORBIDDEN_CHARACTERS,
        TOO_LONG
    }

    /** Ends what is shown of a name that is longer. */
    private static final String ELLIPSIS = "…";

    /** Without surrounding spaces, or exactly as it came if it has forbidden characters. */
    private final String text;
    private final Problem problem;
    private final String display;

    private ImportedName(String text, Problem problem) {
        this.text = text;
        this.problem = problem;
        this.display = problem == null ? text : abbreviate(text.strip());
    }

    /**
     * Checks a name.
     *
     * @param summary the whole text in the calendar, without its escapes; empty if it has none
     */
    public static ImportedName of(String summary) {
        // Before trimming, which would remove the line breaks at the ends and hide that it had them.
        if (Holiday.hasForbiddenCharacters(Objects.requireNonNull(summary, "Summary must not be null."))) {
            return new ImportedName(summary, Problem.FORBIDDEN_CHARACTERS);
        }
        String trimmed = summary.strip();
        return new ImportedName(trimmed, Holiday.isValidName(trimmed) ? null : Problem.TOO_LONG);
    }

    /** The name a day would be registered with, maybe empty, or nothing if it is not valid. */
    public Optional<String> value() {
        return problem == null ? Optional.of(text) : Optional.empty();
    }

    /** Why it is not valid, or empty if it is. */
    public Optional<Problem> problem() {
        return Optional.ofNullable(problem);
    }

    /**
     * The name on one line. One that is too long ends in an ellipsis, and is still too long to be
     * valid by itself.
     */
    public String display() {
        return display;
    }

    /** The first characters on one line, each run of forbidden ones as a space. */
    private static String abbreviate(String text) {
        StringBuilder shown = new StringBuilder();
        int length = 0;
        boolean gap = false;
        for (int index = 0; index < text.length();) {
            int codePoint = text.codePointAt(index);
            index += Character.charCount(codePoint);
            if (Holiday.isForbidden(codePoint)) {
                gap = length > 0;
                continue;
            }
            int added = gap ? 2 : 1;
            if (length + added > Holiday.MAX_NAME_LENGTH) {
                // Exactly the longest name and one more, so that this is never a valid name.
                return shown.append(length < Holiday.MAX_NAME_LENGTH ? " " : "").append(ELLIPSIS).toString();
            }
            if (gap) {
                shown.append(' ');
                gap = false;
            }
            shown.appendCodePoint(codePoint);
            length += added;
        }
        return shown.toString();
    }

    @Override
    public boolean equals(Object other) {
        return this == other || other instanceof ImportedName name && text.equals(name.text);
    }

    @Override
    public int hashCode() {
        return text.hashCode();
    }

    /** Not the name, which is the user's and does not belong in a log. */
    @Override
    public String toString() {
        return "ImportedName[" + text.length() + " characters, " + (problem == null ? "valid" : problem) + "]";
    }
}
