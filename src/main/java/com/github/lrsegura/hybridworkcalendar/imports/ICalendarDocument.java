package com.github.lrsegura.hybridworkcalendar.imports;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Locale;

import com.github.lrsegura.hybridworkcalendar.i18n.LocalizedIOException;
import com.github.lrsegura.hybridworkcalendar.i18n.LocalizedMessage;

/**
 * The events of an iCalendar file (RFC 5545), as the lines they are made of. The file may hold
 * several calendars. Its structure must be whole: with a component that is not closed, or a file
 * cut short, nothing is certain and all of it is refused. Other components, such as tasks, time
 * zones and the alarms of an event, are skipped.
 *
 * @param events the events in the order of the file
 */
record ICalendarDocument(List<Event> events) {

    private static final byte[] BYTE_ORDER_MARK = {(byte) 0xEF, (byte) 0xBB, (byte) 0xBF};

    /**
     * An event.
     *
     * @param line      the line where it begins
     * @param lines     its own properties, not those of its alarms
     * @param cancelled whether its calendar is a cancellation as a whole
     */
    record Event(int line, List<ContentLine> lines, boolean cancelled) {
    }

    /**
     * Reads a file.
     *
     * @throws LocalizedIOException if it is not UTF-8, not an iCalendar file or not a whole one, or
     *                              has more events than allowed
     */
    static ICalendarDocument parse(byte[] content, int maximumEvents, WorkBudget budget) throws IOException {
        List<Event> events = new ArrayList<>();
        Deque<String> open = new ArrayDeque<>();
        // The lines of the calendar and of the event being read.
        List<ContentLine> calendarLines = new ArrayList<>();
        List<Event> calendarEvents = new ArrayList<>();
        List<ContentLine> eventLines = null;
        int eventLine = 0;
        int calendars = 0;
        for (ContentLine line : unfold(content, budget)) {
            String component = line.value().strip().toUpperCase(Locale.ROOT);
            if (line.name().equals("BEGIN")) {
                if (open.isEmpty() != component.equals("VCALENDAR")) {
                    throw problem(open.isEmpty() ? "import.problem.notCalendar" : "import.problem.structure", line);
                }
                open.push(component);
                if (open.size() == 1) {
                    calendars++;
                    calendarLines.clear();
                    calendarEvents.clear();
                } else if (open.size() == 2 && component.equals("VEVENT")) {
                    if (events.size() + calendarEvents.size() == maximumEvents) {
                        throw new LocalizedIOException(LocalizedMessage.of("import.problem.tooManyEvents", maximumEvents));
                    }
                    eventLines = new ArrayList<>();
                    eventLine = line.number();
                }
            } else if (line.name().equals("END")) {
                if (!component.equals(open.peek())) {
                    throw problem("import.problem.structure", line);
                }
                open.pop();
                if (open.size() == 1 && eventLines != null) {
                    calendarEvents.add(new Event(eventLine, eventLines, false));
                    eventLines = null;
                } else if (open.isEmpty()) {
                    events.addAll(closeCalendar(calendarLines, calendarEvents));
                }
            } else if (open.isEmpty()) {
                throw problem("import.problem.notCalendar", line);
            } else if (open.size() == 1) {
                calendarLines.add(line);
            } else if (open.size() == 2 && eventLines != null) {
                eventLines.add(line);
            }
        }
        if (calendars == 0) {
            throw new LocalizedIOException(LocalizedMessage.of("import.problem.empty"));
        }
        if (!open.isEmpty()) {
            throw new LocalizedIOException(LocalizedMessage.of("import.problem.truncated"));
        }
        return new ICalendarDocument(events);
    }

    /** Checks what the calendar says about itself, which may come after its events. */
    private static List<Event> closeCalendar(List<ContentLine> lines, List<Event> events) throws LocalizedIOException {
        boolean cancelled = false;
        for (ContentLine line : lines) {
            String value = line.value().strip().toUpperCase(Locale.ROOT);
            if (line.name().equals("VERSION") && !value.equals("2.0")
                    || line.name().equals("CALSCALE") && !value.equals("GREGORIAN")) {
                throw problem("import.problem.version", line);
            }
            cancelled |= line.name().equals("METHOD") && value.equals("CANCEL");
        }
        if (!cancelled) {
            return events;
        }
        return events.stream().map(event -> new Event(event.line(), event.lines(), true)).toList();
    }

    private static LocalizedIOException problem(String key, ContentLine line) {
        return new LocalizedIOException(LocalizedMessage.of(key, line.number()));
    }

    /**
     * Joins the folded lines, whose continuations begin with a space or a tab. It works on the
     * bytes, because a fold may be in the middle of a character. Empty lines are skipped.
     */
    private static List<ContentLine> unfold(byte[] content, WorkBudget budget) throws IOException {
        List<ContentLine> lines = new ArrayList<>();
        ByteArrayOutputStream joined = new ByteArrayOutputStream();
        int position = startsWithByteOrderMark(content) ? BYTE_ORDER_MARK.length : 0;
        int number = 0;
        int firstNumber = 1;
        while (position < content.length) {
            int end = position;
            while (end < content.length && content[end] != '\n') {
                end++;
            }
            number++;
            int length = end - position - (end > position && content[end - 1] == '\r' ? 1 : 0);
            boolean continuation = length > 0 && (content[position] == ' ' || content[position] == '\t') && number > 1;
            if (!continuation) {
                addLine(lines, firstNumber, joined, budget);
                firstNumber = number;
            }
            joined.write(content, position + (continuation ? 1 : 0), length - (continuation ? 1 : 0));
            position = end + 1;
        }
        addLine(lines, firstNumber, joined, budget);
        return lines;
    }

    private static boolean startsWithByteOrderMark(byte[] content) {
        return content.length >= BYTE_ORDER_MARK.length && content[0] == BYTE_ORDER_MARK[0]
                && content[1] == BYTE_ORDER_MARK[1] && content[2] == BYTE_ORDER_MARK[2];
    }

    private static void addLine(List<ContentLine> lines, int number, ByteArrayOutputStream joined, WorkBudget budget)
            throws IOException {
        budget.spend(1);
        String text;
        try {
            text = StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(joined.toByteArray())).toString();
        } catch (CharacterCodingException notUtf8) {
            throw new LocalizedIOException(LocalizedMessage.of("import.problem.encoding", number), notUtf8);
        }
        joined.reset();
        if (!text.isBlank()) {
            lines.add(ContentLine.parse(number, text));
        }
    }
}
