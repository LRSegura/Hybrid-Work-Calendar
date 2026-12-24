package com.github.lrsegura.hybridworkcalendar.export;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Objects;

/**
 * Writes iCalendar content lines (RFC 5545, section 3.1) to a stream: UTF-8 without a byte order
 * mark, each line ended by CRLF, lines longer than 75 octets folded, and TEXT values escaped. It
 * knows only what {@link ICalendarExporter} writes; it is not a general iCalendar library.
 */
final class ICalendarContentWriter {

    /** The longest content line, in octets, without its CRLF; a continuation's space counts. */
    static final int MAX_LINE_OCTETS = 75;

    private static final byte[] LINE_BREAK = {'\r', '\n'};
    private static final byte[] FOLD = {'\r', '\n', ' '};

    private final OutputStream output;

    ICalendarContentWriter(OutputStream output) {
        this.output = Objects.requireNonNull(output, "Output must not be null.");
    }

    /**
     * Writes a property whose value needs no escaping, such as a date, a version or a fixed word.
     *
     * @param name  the property name, with its parameters: {@code DTSTART;VALUE=DATE}
     * @param value the value, without line breaks
     */
    void property(String name, String value) throws IOException {
        Objects.requireNonNull(name, "Name must not be null.");
        Objects.requireNonNull(value, "Value must not be null.");
        if (containsLineBreak(name) || containsLineBreak(value)) {
            throw new IllegalArgumentException("A property name or value must not contain a line break.");
        }
        line(name + ":" + value);
    }

    /** Writes a TEXT property, escaping its value: {@code SUMMARY:On-site Work}. */
    void textProperty(String name, String text) throws IOException {
        property(name, escapeText(text));
    }

    /** Writes one content line, folded and ended by CRLF. */
    void line(String content) throws IOException {
        output.write(fold(content));
    }

    /**
     * Escapes a TEXT value (RFC 5545, section 3.3.11): a backslash, semicolon and comma are preceded
     * by a backslash, and a line break (CRLF, CR or LF) becomes {@code \n}, so a value can never
     * start a new property.
     */
    static String escapeText(String text) {
        Objects.requireNonNull(text, "Text must not be null.");
        StringBuilder escaped = new StringBuilder(text.length());
        for (int index = 0; index < text.length(); index++) {
            char character = text.charAt(index);
            switch (character) {
                case '\\' -> escaped.append("\\\\");
                case ';' -> escaped.append("\\;");
                case ',' -> escaped.append("\\,");
                case '\r' -> {
                    escaped.append("\\n");
                    if (index + 1 < text.length() && text.charAt(index + 1) == '\n') {
                        index++;
                    }
                }
                case '\n' -> escaped.append("\\n");
                default -> escaped.append(character);
            }
        }
        return escaped.toString();
    }

    /**
     * The UTF-8 octets of one content line, folded and ended by CRLF. A line longer than 75 octets
     * continues on lines that start with one space, which counts toward their 75 octets; a fold
     * never splits the octets of one character, so unfolding gives back the original line.
     */
    static byte[] fold(String content) {
        Objects.requireNonNull(content, "Content must not be null.");
        ByteArrayOutputStream folded = new ByteArrayOutputStream(content.length() + 8);
        int lineOctets = 0;
        for (int index = 0; index < content.length(); ) {
            int codePoint = content.codePointAt(index);
            int length = Character.charCount(codePoint);
            byte[] octets = content.substring(index, index + length).getBytes(StandardCharsets.UTF_8);
            if (lineOctets + octets.length > MAX_LINE_OCTETS) {
                folded.writeBytes(FOLD);
                lineOctets = 1;
            }
            folded.writeBytes(octets);
            lineOctets += octets.length;
            index += length;
        }
        folded.writeBytes(LINE_BREAK);
        return folded.toByteArray();
    }

    private static boolean containsLineBreak(String text) {
        return text.indexOf('\r') >= 0 || text.indexOf('\n') >= 0;
    }
}
