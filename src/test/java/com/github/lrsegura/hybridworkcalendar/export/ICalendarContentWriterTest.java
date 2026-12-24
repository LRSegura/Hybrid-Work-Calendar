package com.github.lrsegura.hybridworkcalendar.export;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * The content lines of an iCalendar file, at the level of octets: UTF-8, CRLF, folding at 75
 * octets without splitting a character, and escaped TEXT values that cannot start a property.
 * {@link ICalendarReader} unfolds them on its own.
 */
class ICalendarContentWriterTest {

    private static byte[] written(String... contentLines) throws IOException {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        ICalendarContentWriter writer = new ICalendarContentWriter(output);
        writer.line("BEGIN:VCALENDAR");
        for (String line : contentLines) {
            writer.line(line);
        }
        writer.line("END:VCALENDAR");
        return output.toByteArray();
    }

    @Test
    @DisplayName("TEXT escaping: backslash, semicolon, comma, and CRLF, CR or LF line breaks")
    void escaping() {
        assertAll(
                () -> assertEquals("a\\\\b\\;c\\,d", ICalendarContentWriter.escapeText("a\\b;c,d")),
                () -> assertEquals("one\\ntwo\\nthree\\nfour", ICalendarContentWriter.escapeText("one\r\ntwo\nthree\rfour")),
                () -> assertEquals("\\n\\n", ICalendarContentWriter.escapeText("\n\r\n")),
                () -> assertEquals("\\\\n", ICalendarContentWriter.escapeText("\\n"), "a written backslash-n stays text"),
                () -> assertEquals("On-site Work", ICalendarContentWriter.escapeText("On-site Work")),
                () -> assertEquals("caf\u00e9: 10:00", ICalendarContentWriter.escapeText("caf\u00e9: 10:00"), "colons need no escape"));
    }

    @Test
    @DisplayName("A TEXT value with line breaks cannot add a property: it stays one escaped line")
    void noInjection() throws IOException {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        ICalendarContentWriter writer = new ICalendarContentWriter(output);
        writer.line("BEGIN:VCALENDAR");
        writer.line("BEGIN:VEVENT");
        writer.textProperty("SUMMARY", "Work\r\nATTENDEE:mailto:someone@example.com\nEND:VEVENT");
        writer.line("END:VEVENT");
        writer.line("END:VCALENDAR");
        ICalendarReader read = ICalendarReader.read(output.toByteArray());
        assertAll(
                () -> assertEquals(1, read.events().size()),
                () -> assertEquals(List.of("SUMMARY"), List.copyOf(read.events().getFirst().keySet())),
                () -> assertEquals("Work\\nATTENDEE:mailto:someone@example.com\\nEND:VEVENT",
                        ICalendarReader.value(read.events().getFirst(), "SUMMARY")));
    }

    @Test
    @DisplayName("A raw property name or value with a line break is refused")
    void rawLineBreaksRefused() {
        ICalendarContentWriter writer = new ICalendarContentWriter(new ByteArrayOutputStream());
        assertAll(
                () -> assertThrows(IllegalArgumentException.class, () -> writer.property("DTSTART;VALUE=DATE", "20270104\r\nRRULE:FREQ=DAILY")),
                () -> assertThrows(IllegalArgumentException.class, () -> writer.property("X\nY", "1")),
                () -> assertThrows(NullPointerException.class, () -> writer.property("UID", null)));
    }

    @Test
    @DisplayName("Short lines: UTF-8 octets with CRLF, nothing else, no byte order mark")
    void shortLine() throws IOException {
        assertArrayEquals("BEGIN:VCALENDAR\r\nVERSION:2.0\r\nEND:VCALENDAR\r\n".getBytes(StandardCharsets.US_ASCII),
                written("VERSION:2.0"));
    }

    @Test
    @DisplayName("75 octets fit on one line; the 76th starts a continuation with one space")
    void foldAt75() {
        String exactly75 = "X".repeat(75);
        String exactly76 = "X".repeat(76);
        assertAll(
                () -> assertArrayEquals((exactly75 + "\r\n").getBytes(StandardCharsets.US_ASCII),
                        ICalendarContentWriter.fold(exactly75)),
                () -> assertArrayEquals((exactly75 + "\r\n X\r\n").getBytes(StandardCharsets.US_ASCII),
                        ICalendarContentWriter.fold(exactly76)));
    }

    @Test
    @DisplayName("A long line: every physical line has at most 75 octets, the continuation space counted")
    void longLine() throws IOException {
        String line = "DESCRIPTION:" + "abcdefghij".repeat(30);
        byte[] folded = ICalendarContentWriter.fold(line);
        String text = new String(folded, StandardCharsets.US_ASCII);
        String[] physical = text.substring(0, text.length() - 2).split("\r\n", -1);
        assertAll(
                () -> assertEquals(75, physical[0].length()),
                () -> assertTrue(java.util.Arrays.stream(physical).skip(1).allMatch(part -> part.startsWith(" ") && part.length() <= 75)),
                () -> assertEquals(75, physical[1].length(), "a full continuation: one space and 74 octets"),
                () -> assertEquals(List.of(line), ICalendarReader.read(written(line)).lines().subList(1, 2)));
    }

    @ParameterizedTest
    @ValueSource(strings = {"\u00e9", "\u20ac", "\ud83d\ude00", "a\u00e9\u20ac\ud83d\ude00"})
    @DisplayName("Multibyte characters, a supplementary one included, are never split; unfolding gives back the line")
    void multibyteNeverSplit(String characters) throws IOException {
        for (int prefix = 60; prefix <= 76; prefix++) {
            String line = "SUMMARY:" + "x".repeat(prefix - 8) + characters.repeat(40);
            byte[] folded = ICalendarContentWriter.fold(line);
            String decoded = new String(folded, StandardCharsets.UTF_8);
            assertAll("prefix " + prefix,
                    () -> assertTrue(!decoded.contains("\ufffd"), "no broken character"),
                    () -> assertEquals(List.of(line), ICalendarReader.read(written(line)).lines().subList(1, 2)),
                    () -> assertArrayEquals(line.getBytes(StandardCharsets.UTF_8),
                            new String(folded, StandardCharsets.UTF_8).replace("\r\n ", "").replace("\r\n", "")
                                    .getBytes(StandardCharsets.UTF_8)));
        }
    }
}
