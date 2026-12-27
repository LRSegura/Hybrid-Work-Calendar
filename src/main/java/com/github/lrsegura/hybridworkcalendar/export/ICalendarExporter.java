package com.github.lrsegura.hybridworkcalendar.export;

import com.github.lrsegura.hybridworkcalendar.i18n.Messages;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Path;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.Locale;
import java.util.Objects;
import java.util.UUID;

/**
 * Creates the iCalendar 2.0 file (RFC 5545) of an {@link ICalendarExportRequest} (RF-15): one
 * calendar with one all-day event per exported workday, vacation day, holiday or company day off,
 * in date order.
 *
 * <p>Each event has a new random identifier, the moment of the export in UTC, its date as the
 * start and the next day as its exclusive end, a summary such as {@code On-site Work}, {@code Remote
 * Work}, {@code Vacation}, or {@code Public holiday: } or {@code Company day off: } and the name the
 * user gave it, and is transparent, so it does not mark the user busy. The events are independent:
 * no recurrence rule, time zone, alarm, attendee, organizer or location. The file is UTF-8 without
 * a byte order mark, with CRLF line breaks.
 *
 * <p>It works only with the request and its clock: it reads no window, theme or configuration, so
 * it can run on a background thread, and it holds no personal data but those names.
 */
public final class ICalendarExporter {

    static final String PRODUCT_IDENTIFIER = "-//Hybrid Work Calendar//EN";

    private static final DateTimeFormatter TIMESTAMP =
            DateTimeFormatter.ofPattern("uuuuMMdd'T'HHmmss'Z'", Locale.ROOT).withZone(ZoneOffset.UTC);

    private final Clock clock;

    /** Creates an exporter that stamps events with the current time. */
    public ICalendarExporter() {
        this(Clock.systemUTC());
    }

    /** Creates an exporter that stamps events with the time of a clock, as tests do. */
    public ICalendarExporter(Clock clock) {
        this.clock = Objects.requireNonNull(clock, "Clock must not be null.");
    }

    /**
     * Writes the file to a stream, which is flushed and left open.
     *
     * @throws IllegalArgumentException if the request has no event, since a calendar must hold
     *                                  at least one event; nothing is written then
     * @throws IOException              if the stream cannot be written
     */
    public void writeTo(ICalendarExportRequest request, OutputStream output) throws IOException {
        Objects.requireNonNull(request, "Request must not be null.");
        Objects.requireNonNull(output, "Output must not be null.");
        requireEvents(request);
        // One moment for the whole file: every event has the same time stamp.
        String timestamp = TIMESTAMP.format(clock.instant().truncatedTo(ChronoUnit.SECONDS));
        // The summaries are in the language of the export; the product identifier never changes.
        Messages messages = request.getPeriod().getMessages();
        ICalendarContentWriter writer = new ICalendarContentWriter(output);
        writer.line("BEGIN:VCALENDAR");
        writer.property("VERSION", "2.0");
        writer.property("PRODID", PRODUCT_IDENTIFIER);
        for (ICalendarExportRequest.Event event : request.getEvents()) {
            writer.line("BEGIN:VEVENT");
            writer.property("UID", UUID.randomUUID().toString());
            writer.property("DTSTAMP", timestamp);
            writer.property("DTSTART;VALUE=DATE", date(event.date()));
            // The end of an all-day event is exclusive: the next day, also after a Friday or December 31.
            writer.property("DTEND;VALUE=DATE", date(event.date().plusDays(1)));
            writer.textProperty("SUMMARY", summary(event, messages));
            writer.property("TRANSP", "TRANSPARENT");
            writer.line("END:VEVENT");
        }
        writer.line("END:VCALENDAR");
        output.flush();
    }

    /**
     * Writes the file safely, as {@link ExportFiles#write} describes.
     *
     * @param destination     the iCalendar file to write, in an existing folder
     * @param replaceExisting true if the user agreed to replace an existing file
     * @return the published file, and whether its temporary file was left behind
     * @throws IllegalArgumentException if the request has no event; no file is created then
     * @throws IOException              if the file cannot be written; nothing is published, and an
     *                                  existing file is left unchanged
     */
    public ExportFiles.Publication export(ICalendarExportRequest request, Path destination, boolean replaceExisting)
            throws IOException {
        Objects.requireNonNull(request, "Request must not be null.");
        requireEvents(request);
        return ExportFiles.write(destination, replaceExisting, output -> writeTo(request, output));
    }

    private static String summary(ICalendarExportRequest.Event event, Messages messages) {
        return switch (event.kind()) {
            case ON_SITE, REMOTE, VACATION -> messages.text("ics.summary." + event.kind().name());
            case HOLIDAY, COMPANY_DAY_OFF -> summary(event.kind(), event.name(), messages);
            // One event for the date, which tells both reasons.
            case HOLIDAY_AND_COMPANY_DAY_OFF -> messages.format("ics.summary.both",
                    summary(ICalendarExportRequest.EventKind.HOLIDAY, event.name(), messages),
                    summary(ICalendarExportRequest.EventKind.COMPANY_DAY_OFF, event.companyDayName(), messages));
        };
    }

    private static String summary(ICalendarExportRequest.EventKind kind, String name, Messages messages) {
        String key = "ics.summary." + kind.name();
        return name.isEmpty() ? messages.text(key) : messages.format(key + ".named", name);
    }

    private static void requireEvents(ICalendarExportRequest request) {
        if (request.getEvents().isEmpty()) {
            throw new IllegalArgumentException("No matching days in " + request.getPeriodTitle()
                    + "; an iCalendar file needs at least one event.");
        }
    }

    /** An iCalendar DATE: four-digit year, month and day, which the request keeps in 0001 to 9999. */
    private static String date(LocalDate date) {
        return String.format(Locale.ROOT, "%04d%02d%02d", date.getYear(), date.getMonthValue(), date.getDayOfMonth());
    }
}
