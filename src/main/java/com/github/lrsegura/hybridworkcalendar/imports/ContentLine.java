package com.github.lrsegura.hybridworkcalendar.imports;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * One content line of an iCalendar file, unfolded (RFC 5545, section 3.1).
 *
 * @param number     the line of the file where it begins, counted from 1
 * @param name       the name of the property in upper case, or an empty text if the line cannot be read
 * @param parameters the parameters, names and values in upper case
 * @param value      the value as written, with its escapes
 */
record ContentLine(int number, String name, Map<String, String> parameters, String value) {

    static ContentLine parse(int number, String text) {
        ContentLine unreadable = new ContentLine(number, "", Map.of(), text);
        int position = endOfName(text, 0);
        if (position == 0) {
            return unreadable;
        }
        String name = text.substring(0, position).toUpperCase(Locale.ROOT);
        Map<String, String> parameters = new HashMap<>();
        while (position < text.length() && text.charAt(position) == ';') {
            int equals = endOfName(text, position + 1);
            if (equals == position + 1 || equals == text.length() || text.charAt(equals) != '=') {
                return unreadable;
            }
            int end = endOfParameterValue(text, equals + 1);
            if (end < 0 || parameters.put(text.substring(position + 1, equals).toUpperCase(Locale.ROOT),
                    text.substring(equals + 1, end).replace("\"", "").toUpperCase(Locale.ROOT)) != null) {
                return unreadable;
            }
            position = end;
        }
        if (position == text.length() || text.charAt(position) != ':') {
            return unreadable;
        }
        return new ContentLine(number, name, parameters, text.substring(position + 1));
    }

    private static int endOfName(String text, int start) {
        int end = start;
        while (end < text.length() && isNameCharacter(text.charAt(end))) {
            end++;
        }
        return end;
    }

    private static boolean isNameCharacter(char character) {
        return character >= 'A' && character <= 'Z' || character >= 'a' && character <= 'z'
                || character >= '0' && character <= '9' || character == '-';
    }

    /** Where the value ends, at a semicolon or colon that is not between quotes, or -1 if a quote stays open. */
    private static int endOfParameterValue(String text, int start) {
        boolean quoted = false;
        for (int index = start; index < text.length(); index++) {
            char character = text.charAt(index);
            if (character == '"') {
                quoted = !quoted;
            } else if (!quoted && (character == ';' || character == ':')) {
                return index;
            }
        }
        return quoted ? -1 : text.length();
    }

    boolean isReadable() {
        return !name.isEmpty();
    }

    /** Whether the value is declared as whole days, which no property of an event is by itself. */
    boolean isDate() {
        return "DATE".equals(parameters.get("VALUE"));
    }

    /** The value as TEXT, without its escapes: {@code \n} is a line break, and commas and semicolons are escaped. */
    String textValue() {
        StringBuilder text = new StringBuilder(value.length());
        for (int index = 0; index < value.length(); index++) {
            char character = value.charAt(index);
            if (character != '\\' || index + 1 == value.length()) {
                text.append(character);
                continue;
            }
            char escaped = value.charAt(++index);
            switch (escaped) {
                case 'n', 'N' -> text.append('\n');
                case '\\', ',', ';' -> text.append(escaped);
                // Not an escape of the format: nothing is lost.
                default -> text.append(character).append(escaped);
            }
        }
        return text.toString();
    }
}
