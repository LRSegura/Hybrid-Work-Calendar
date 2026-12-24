package com.github.lrsegura.hybridworkcalendar.export;

import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Reads the iCalendar files of the tests on its own, without the exporter's writer: it checks the
 * physical lines (UTF-8 without byte order mark, CRLF only, at most 75 octets, continuations that
 * start with one space), unfolds them octet by octet as RFC 5545 section 3.1 describes, and splits
 * the calendar into its events. It is not a general iCalendar parser.
 */
public final class ICalendarReader {

    private final List<String> lines;
    private final List<Map<String, List<String>>> events;

    private ICalendarReader(List<String> lines, List<Map<String, List<String>>> events) {
        this.lines = lines;
        this.events = events;
    }

    /**
     * Reads a file.
     *
     * @throws AssertionError if its bytes break a rule of the format
     */
    public static ICalendarReader read(byte[] bytes) {
        if (bytes.length >= 3 && (bytes[0] & 0xFF) == 0xEF && (bytes[1] & 0xFF) == 0xBB && (bytes[2] & 0xFF) == 0xBF) {
            throw new AssertionError("The file starts with a byte order mark.");
        }
        List<String> logical = new ArrayList<>();
        ByteArrayOutputStream current = null;
        int start = 0;
        for (int index = 0; index < bytes.length; index++) {
            if (bytes[index] == '\n' && (index == 0 || bytes[index - 1] != '\r')) {
                throw new AssertionError("A line feed without carriage return at octet " + index + ".");
            }
            if (bytes[index] == '\r') {
                if (index + 1 >= bytes.length || bytes[index + 1] != '\n') {
                    throw new AssertionError("A carriage return without line feed at octet " + index + ".");
                }
                int length = index - start;
                if (length > 75) {
                    throw new AssertionError("A physical line of " + length + " octets, more than 75.");
                }
                boolean continuation = length > 0 && bytes[start] == ' ';
                if (continuation) {
                    if (current == null) {
                        throw new AssertionError("The first line is a continuation.");
                    }
                    // Unfolding removes the line break and the one space that follows it.
                    current.write(bytes, start + 1, length - 1);
                } else {
                    if (current != null) {
                        logical.add(decode(current.toByteArray()));
                    }
                    current = new ByteArrayOutputStream();
                    current.write(bytes, start, length);
                }
                index++;
                start = index + 1;
            }
        }
        if (start != bytes.length) {
            throw new AssertionError("The last line does not end with CRLF.");
        }
        if (current != null) {
            logical.add(decode(current.toByteArray()));
        }
        return new ICalendarReader(logical, splitEvents(logical));
    }

    /** The logical (unfolded) content lines, in order. */
    public List<String> lines() {
        return lines;
    }

    /** The properties of each event, by name with parameters, such as {@code DTSTART;VALUE=DATE}. */
    public List<Map<String, List<String>>> events() {
        return events;
    }

    /** The only value of a property of an event. */
    public static String value(Map<String, List<String>> event, String name) {
        List<String> values = event.get(name);
        if (values == null || values.size() != 1) {
            throw new AssertionError("Expected exactly one " + name + " in " + event + ".");
        }
        return values.getFirst();
    }

    /** An iCalendar DATE, parsed on its own: exactly eight digits. */
    public static LocalDate date(String value) {
        if (!value.matches("[0-9]{8}")) {
            throw new AssertionError("Not an iCalendar DATE: " + value);
        }
        return LocalDate.of(Integer.parseInt(value.substring(0, 4)), Integer.parseInt(value.substring(4, 6)),
                Integer.parseInt(value.substring(6, 8)));
    }

    /** The start dates of the events, in file order. */
    public List<LocalDate> startDates() {
        return events.stream().map(event -> date(value(event, "DTSTART;VALUE=DATE"))).toList();
    }

    private static String decode(byte[] octets) {
        try {
            return StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(octets)).toString();
        } catch (CharacterCodingException exception) {
            throw new AssertionError("A line is not valid UTF-8.", exception);
        }
    }

    private static List<Map<String, List<String>>> splitEvents(List<String> lines) {
        if (lines.isEmpty() || !lines.getFirst().equals("BEGIN:VCALENDAR") || !lines.getLast().equals("END:VCALENDAR")) {
            throw new AssertionError("The file is not one VCALENDAR: " + lines);
        }
        List<Map<String, List<String>>> events = new ArrayList<>();
        Map<String, List<String>> event = null;
        for (String line : lines.subList(1, lines.size() - 1)) {
            if (line.equals("BEGIN:VEVENT")) {
                if (event != null) {
                    throw new AssertionError("A VEVENT inside a VEVENT.");
                }
                event = new LinkedHashMap<>();
            } else if (line.equals("END:VEVENT")) {
                if (event == null) {
                    throw new AssertionError("END:VEVENT without BEGIN:VEVENT.");
                }
                events.add(event);
                event = null;
            } else if (line.startsWith("BEGIN:") || line.startsWith("END:")) {
                throw new AssertionError("Unexpected component line: " + line);
            } else if (event != null) {
                int colon = line.indexOf(':');
                if (colon <= 0) {
                    throw new AssertionError("Not a property: " + line);
                }
                event.computeIfAbsent(line.substring(0, colon), name -> new ArrayList<>()).add(line.substring(colon + 1));
            }
        }
        if (event != null) {
            throw new AssertionError("A VEVENT is not closed.");
        }
        return events;
    }
}
