package com.github.lrsegura.hybridworkcalendar.export;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.FileSystemException;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermission;
import java.nio.file.attribute.PosixFilePermissions;
import java.time.Clock;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.Year;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Stream;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import com.github.lrsegura.hybridworkcalendar.domain.Horizons;
import com.github.lrsegura.hybridworkcalendar.domain.WorkMode;
import com.github.lrsegura.hybridworkcalendar.domain.WorkSchedule;

/**
 * The iCalendar file (RF-15) as written: its octets, its one calendar and its events, their
 * identifiers and dates, and its safe writing to a file. The files are read with
 * {@link ICalendarReader}, not with the writer that produced them.
 */
class ICalendarExporterTest {

    /** 22:00:00.987 UTC on December 23, 2026, in a zone far from UTC: the stamp is still UTC. */
    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-12-23T22:00:00.987Z"), ZoneId.of("Pacific/Kiritimati"));
    private static final WorkSchedule WEEKLY_3X1 = new WorkSchedule(LocalDate.of(2027, 1, 3), 3, 1);
    private static final WorkSchedule WEDNESDAYS =
            WorkSchedule.singleDayEveryFourWeeks(LocalDate.of(2026, 11, 29), DayOfWeek.WEDNESDAY);
    private static final Set<String> EVENT_PROPERTIES =
            Set.of("UID", "DTSTAMP", "DTSTART;VALUE=DATE", "DTEND;VALUE=DATE", "SUMMARY", "TRANSP");

    private final ICalendarExporter exporter = new ICalendarExporter(CLOCK);

    @TempDir
    Path folder;

    private static ICalendarExportRequest month(int year, int month, WorkSchedule schedule, WorkdayFilter filter) {
        return ICalendarExportRequest.of(CalendarExportRequest.forMonth(YearMonth.of(year, month), schedule, Horizons.EVERYTHING), filter);
    }

    private static ICalendarExportRequest year(int year, WorkSchedule schedule, WorkdayFilter filter) {
        return ICalendarExportRequest.of(CalendarExportRequest.forYear(Year.of(year), schedule, Horizons.EVERYTHING), filter);
    }

    private byte[] bytes(ICalendarExportRequest request) throws IOException {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        exporter.writeTo(request, output);
        return output.toByteArray();
    }

    // ---- ICS-04 / ICS-05: structure and octets ----------------------------------------------

    @Test
    @DisplayName("A one-event file, octet for octet apart from its random UID: CRLF everywhere, UTF-8, no BOM")
    void exactFile() throws IOException {
        // Wednesdays every four weeks from November 29, 2026: January 2027 has one, January 27.
        ICalendarExportRequest request = ICalendarExportRequest.of(
                CalendarExportRequest.forMonth(YearMonth.of(2027, 1), WEDNESDAYS, Horizons.EVERYTHING), WorkdayFilter.ON_SITE_ONLY);
        byte[] written = bytes(request);
        String text = new String(written, StandardCharsets.UTF_8);
        String uid = text.substring(text.indexOf("UID:") + 4, text.indexOf("\r\n", text.indexOf("UID:")));
        String expected = "BEGIN:VCALENDAR\r\n"
                + "VERSION:2.0\r\n"
                + "PRODID:-//Hybrid Work Calendar//EN\r\n"
                + "BEGIN:VEVENT\r\n"
                + "UID:" + uid + "\r\n"
                + "DTSTAMP:20261223T220000Z\r\n"
                + "DTSTART;VALUE=DATE:20270127\r\n"
                + "DTEND;VALUE=DATE:20270128\r\n"
                + "SUMMARY:On-site Work\r\n"
                + "TRANSP:TRANSPARENT\r\n"
                + "END:VEVENT\r\n"
                + "END:VCALENDAR\r\n";
        assertAll(
                () -> assertArrayEquals(expected.getBytes(StandardCharsets.UTF_8), written),
                () -> assertEquals(uid, UUID.fromString(uid).toString()),
                () -> assertNotEquals((byte) 0xEF, written[0], "no byte order mark"));
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource({"ON_SITE_ONLY", "REMOTE_ONLY", "ON_SITE_AND_REMOTE"})
    @DisplayName("One calendar; one event per workday in date order, each with exactly the six properties")
    void structure(WorkdayFilter filter) throws IOException {
        for (WorkSchedule schedule : List.of(WEEKLY_3X1, WEDNESDAYS)) {
            ICalendarExportRequest request = year(2027, schedule, filter);
            ICalendarReader read = ICalendarReader.read(bytes(request));
            List<String> calendarLines = read.lines().stream()
                    .filter(line -> line.startsWith("VERSION:") || line.startsWith("PRODID:")).toList();
            assertAll(
                    () -> assertEquals(List.of("VERSION:2.0", "PRODID:-//Hybrid Work Calendar//EN"), calendarLines),
                    () -> assertEquals(1, read.lines().stream().filter("BEGIN:VCALENDAR"::equals).count()),
                    () -> assertEquals(request.getWorkdays().size(), read.events().size()),
                    () -> assertEquals(request.getWorkdays().stream().map(ICalendarExportRequest.Workday::date).toList(),
                            read.startDates()),
                    () -> assertTrue(read.events().stream().allMatch(event -> event.keySet().equals(EVENT_PROPERTIES)
                            && event.values().stream().allMatch(values -> values.size() == 1)), "six properties, once each"));
        }
    }

    @Test
    @DisplayName("Summaries follow the work mode, every event is transparent, and its end is the next day")
    void eventProperties() throws IOException {
        ICalendarExportRequest request = year(2027, WEEKLY_3X1, WorkdayFilter.ON_SITE_AND_REMOTE);
        ICalendarReader read = ICalendarReader.read(bytes(request));
        List<ICalendarExportRequest.Workday> workdays = request.getWorkdays();
        for (int index = 0; index < workdays.size(); index++) {
            Map<String, List<String>> event = read.events().get(index);
            ICalendarExportRequest.Workday workday = workdays.get(index);
            LocalDate start = ICalendarReader.date(ICalendarReader.value(event, "DTSTART;VALUE=DATE"));
            LocalDate end = ICalendarReader.date(ICalendarReader.value(event, "DTEND;VALUE=DATE"));
            assertAll(workday.toString(),
                    () -> assertEquals(workday.date(), start),
                    () -> assertEquals(start.plusDays(1), end),
                    () -> assertEquals(WEEKLY_3X1.getWorkMode(start) == WorkMode.ON_SITE ? "On-site Work" : "Remote Work",
                            ICalendarReader.value(event, "SUMMARY")),
                    () -> assertEquals("TRANSPARENT", ICalendarReader.value(event, "TRANSP")),
                    () -> assertEquals("20261223T220000Z", ICalendarReader.value(event, "DTSTAMP")));
        }
        Map<String, List<String>> lastOfYear = read.events().getLast();
        assertAll("December 31, 2027 is a Friday",
                () -> assertEquals("20271231", ICalendarReader.value(lastOfYear, "DTSTART;VALUE=DATE")),
                () -> assertEquals("20280101", ICalendarReader.value(lastOfYear, "DTEND;VALUE=DATE")));
    }

    @Test
    @DisplayName("No recurrence, time zone, alarm, method, organizer, attendee, location or other component")
    void nothingElse() throws IOException {
        String text = new String(bytes(year(2027, WEEKLY_3X1, WorkdayFilter.ON_SITE_AND_REMOTE)), StandardCharsets.UTF_8);
        for (String forbidden : List.of("RRULE", "RDATE", "EXDATE", "TZID", "VTIMEZONE", "VALARM", "METHOD", "ORGANIZER",
                "ATTENDEE", "LOCATION", "X-", "CATEGORIES", "DESCRIPTION", "URL")) {
            assertFalse(text.contains(forbidden), forbidden);
        }
        assertEquals(Set.of("BEGIN:VCALENDAR", "BEGIN:VEVENT", "END:VEVENT", "END:VCALENDAR"),
                Stream.of(text.split("\r\n")).filter(line -> line.startsWith("BEGIN:") || line.startsWith("END:"))
                        .collect(java.util.stream.Collectors.toSet()));
    }

    @Test
    @DisplayName("The far edges of the supported years write four-digit dates: 00010101 and 99991130 to 99991201")
    void edgeYears() throws IOException {
        ICalendarReader first = ICalendarReader.read(bytes(month(1, 1, new WorkSchedule(LocalDate.of(0, 12, 31), 3, 1), WorkdayFilter.ON_SITE_AND_REMOTE)));
        ICalendarReader last = ICalendarReader.read(bytes(month(9999, 11, WEEKLY_3X1, WorkdayFilter.ON_SITE_AND_REMOTE)));
        assertAll(
                () -> assertEquals("00010101", ICalendarReader.value(first.events().getFirst(), "DTSTART;VALUE=DATE")),
                () -> assertEquals("99991130", ICalendarReader.value(last.events().getLast(), "DTSTART;VALUE=DATE")),
                () -> assertEquals("99991201", ICalendarReader.value(last.events().getLast(), "DTEND;VALUE=DATE")));
    }

    // ---- ICS-06: identity ------------------------------------------------------------------

    @Test
    @DisplayName("Every event has its own random UUID, in a file and across exports, and nothing personal")
    void identifiers() throws IOException {
        ICalendarExportRequest request = year(2027, WEEKLY_3X1, WorkdayFilter.ON_SITE_AND_REMOTE);
        byte[] firstFile = bytes(request);
        byte[] secondFile = bytes(request);
        List<String> uids = new ArrayList<>();
        for (byte[] file : List.of(firstFile, secondFile)) {
            for (Map<String, List<String>> event : ICalendarReader.read(file).events()) {
                uids.add(ICalendarReader.value(event, "UID"));
            }
        }
        String text = new String(firstFile, StandardCharsets.UTF_8);
        assertAll(
                () -> assertEquals(uids.size(), new HashSet<>(uids).size(), "no UID twice"),
                () -> assertTrue(uids.stream().allMatch(uid -> UUID.fromString(uid).version() == 4
                        && UUID.fromString(uid).toString().equals(uid)), "random UUIDs"),
                () -> assertFalse(text.contains(System.getProperty("user.name"))),
                () -> assertFalse(text.contains(System.getProperty("user.home"))),
                () -> assertFalse(text.contains("@"), "no address or host name"));
    }

    // ---- ICS-07: empty result --------------------------------------------------------------

    @Test
    @DisplayName("A request without workdays is refused before anything is written or published")
    void emptyRefused() throws IOException {
        ICalendarExportRequest empty = ICalendarExportRequest.of(CalendarExportRequest.forMonth(YearMonth.of(2027, 3),
                new WorkSchedule(LocalDate.of(2027, 1, 3), 52, 1), Horizons.EVERYTHING), WorkdayFilter.ON_SITE_ONLY);
        assertEquals(List.of(), empty.getWorkdays());
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        Path existing = Files.writeString(folder.resolve("existing.ics"), "previous");
        Path newFile = folder.resolve("new.ics");
        assertAll(
                () -> assertThrows(IllegalArgumentException.class, () -> exporter.writeTo(empty, output)),
                () -> assertEquals(0, output.size()),
                () -> assertThrows(IllegalArgumentException.class, () -> exporter.export(empty, newFile, false)),
                () -> assertThrows(IllegalArgumentException.class, () -> exporter.export(empty, existing, true)),
                () -> assertEquals("previous", Files.readString(existing)),
                () -> assertEquals(List.of(existing), filesInFolder()));
    }

    // ---- ICS-09 / ICS-10: file safety -------------------------------------------------------

    @Nested
    @DisplayName("Writing to a file through ExportFiles")
    class Writing {

        private final ICalendarExportRequest january = month(2027, 1, WEEKLY_3X1, WorkdayFilter.ON_SITE_AND_REMOTE);

        @Test
        @DisplayName("A new file holds the complete calendar, and nothing else is left in the folder")
        void newFile() throws IOException {
            Path file = folder.resolve("calendar with space é.ics");
            ExportFiles.Publication publication = exporter.export(january, file, false);
            ICalendarReader read = ICalendarReader.read(Files.readAllBytes(file));
            assertAll(
                    () -> assertEquals(file, publication.file()),
                    () -> assertTrue(publication.cleanupFailure().isEmpty()),
                    () -> assertEquals(20, read.events().size()),
                    () -> assertEquals(List.of(file), filesInFolder()));
        }

        @Test
        @DisplayName("A file that appeared meanwhile is never replaced without confirmation")
        void existingNotReplaced() throws IOException {
            Path file = Files.writeString(folder.resolve("calendar.ics"), "kept");
            assertThrows(FileAlreadyExistsException.class, () -> exporter.export(january, file, false));
            assertAll(
                    () -> assertEquals("kept", Files.readString(file)),
                    () -> assertEquals(List.of(file), filesInFolder()));
        }

        @Test
        @DisplayName("A confirmed replacement holds the complete new calendar")
        void confirmedReplacement() throws IOException {
            Path file = Files.writeString(folder.resolve("calendar.ics"), "old");
            exporter.export(january, file, true);
            assertAll(
                    () -> assertEquals(20, ICalendarReader.read(Files.readAllBytes(file)).events().size()),
                    () -> assertEquals(List.of(file), filesInFolder()));
        }

        @Test
        @DisplayName("Failed publication, unsupported hard links and a failed replacement leave no file and keep the old one")
        void publicationFailures() throws IOException {
            Path newFile = folder.resolve("new.ics");
            Path existing = Files.writeString(folder.resolve("existing.ics"), "old");
            ExportFiles.FileOperations noLinks = new Delegating() {
                @Override
                public void createLink(Path link, Path target) throws IOException {
                    throw new UnsupportedOperationException("no hard links here");
                }
            };
            ExportFiles.FileOperations noMove = new Delegating() {
                @Override
                public void replaceAtomically(Path source, Path target) throws IOException {
                    throw new FileSystemException(target.toString(), null, "simulated move failure");
                }
            };
            FileSystemException unsupported = assertThrows(FileSystemException.class,
                    () -> ExportFiles.write(newFile, false, output -> exporter.writeTo(january, output), noLinks));
            assertThrows(FileSystemException.class,
                    () -> ExportFiles.write(existing, true, output -> exporter.writeTo(january, output), noMove));
            assertAll(
                    () -> assertEquals(ExportFiles.CANNOT_PUBLISH_NEW, unsupported.getReason()),
                    () -> assertEquals("old", Files.readString(existing)),
                    () -> assertEquals(List.of(existing), filesInFolder(), "no new file and no temporary file"));
        }

        @Test
        @DisplayName("A failure while writing publishes nothing and keeps the old file")
        void generationFailure() throws IOException {
            Path existing = Files.writeString(folder.resolve("existing.ics"), "old");
            IOException failure = new IOException("simulated write failure");
            IOException thrown = assertThrows(IOException.class, () -> ExportFiles.write(existing, true, output -> {
                exporter.writeTo(january, output);
                throw failure;
            }));
            assertAll(
                    () -> assertSame(failure, thrown),
                    () -> assertEquals("old", Files.readString(existing)),
                    () -> assertEquals(List.of(existing), filesInFolder()));
        }

        @Test
        @DisplayName("A temporary file that cannot be removed after publication: success, with the leftover reported")
        void cleanupFailureAfterPublication() throws IOException {
            Path file = folder.resolve("calendar.ics");
            IOException cleanup = new IOException("simulated cleanup failure");
            ExportFiles.Publication publication = ExportFiles.write(file, false, output -> exporter.writeTo(january, output),
                    new Delegating() {
                        @Override
                        public void deleteIfExists(Path temporary) throws IOException {
                            throw cleanup;
                        }
                    });
            assertAll(
                    () -> assertEquals(20, ICalendarReader.read(Files.readAllBytes(file)).events().size()),
                    () -> assertTrue(publication.cleanupFailure().isPresent()),
                    () -> assertSame(cleanup, publication.cleanupFailure().orElseThrow().cause()),
                    () -> assertTrue(Files.exists(publication.cleanupFailure().orElseThrow().temporaryFile())));
        }

        @Test
        @DisplayName("On POSIX: the temporary file and the new file are owner-only")
        void privateFiles() throws IOException {
            assumePosix();
            Path file = folder.resolve("calendar.ics");
            List<String> checked = new ArrayList<>();
            ExportFiles.write(file, false, output -> {
                exporter.writeTo(january, output);
                assertOwnerOnly(onlyTemporaryFile());
                checked.add("while written");
            });
            assertAll(
                    () -> assertEquals(List.of("while written"), checked),
                    () -> assertOwnerOnly(file));
            Path viaExporter = folder.resolve("second.ics");
            exporter.export(january, viaExporter, false);
            assertOwnerOnly(viaExporter);
        }

        @Test
        @DisplayName("On POSIX: replacing an owner-only file gives the complete new content and no wider access")
        void replacedPrivateFile() throws IOException {
            assumePosix();
            Set<PosixFilePermission> ownerReadWrite = PosixFilePermissions.fromString("rw-------");
            Path file = Files.writeString(folder.resolve("calendar.ics"), "old");
            Files.setPosixFilePermissions(file, ownerReadWrite);
            exporter.export(january, file, true);
            Set<PosixFilePermission> after = Files.getPosixFilePermissions(file);
            assertAll(
                    () -> assertEquals(20, ICalendarReader.read(Files.readAllBytes(file)).events().size()),
                    () -> assertTrue(ownerReadWrite.containsAll(after), PosixFilePermissions.toString(after)));
        }

        private Path onlyTemporaryFile() throws IOException {
            List<Path> temporary = filesInFolder().stream().filter(path -> path.toString().endsWith(".tmp")).toList();
            assertEquals(1, temporary.size(), temporary::toString);
            return temporary.getFirst();
        }
    }

    // ---- Helpers ---------------------------------------------------------------------------

    private static void assumePosix() {
        assumeTrue(FileSystems.getDefault().supportedFileAttributeViews().contains("posix"), "POSIX permissions");
    }

    private static void assertOwnerOnly(Path file) throws IOException {
        Set<PosixFilePermission> shared = EnumSet.complementOf(EnumSet.of(PosixFilePermission.OWNER_READ,
                PosixFilePermission.OWNER_WRITE, PosixFilePermission.OWNER_EXECUTE));
        Set<PosixFilePermission> permissions = Files.getPosixFilePermissions(file);
        shared.retainAll(permissions);
        assertEquals(Set.of(), shared, file.getFileName() + " is " + PosixFilePermissions.toString(permissions));
    }

    private List<Path> filesInFolder() throws IOException {
        try (Stream<Path> files = Files.list(folder)) {
            return files.sorted().toList();
        }
    }

    /** The real file operations; a test overrides the one it makes fail. */
    private static class Delegating implements ExportFiles.FileOperations {

        @Override
        public void createLink(Path link, Path existing) throws IOException {
            ExportFiles.SYSTEM_OPERATIONS.createLink(link, existing);
        }

        @Override
        public void replaceAtomically(Path source, Path target) throws IOException {
            ExportFiles.SYSTEM_OPERATIONS.replaceAtomically(source, target);
        }

        @Override
        public void deleteIfExists(Path file) throws IOException {
            ExportFiles.SYSTEM_OPERATIONS.deleteIfExists(file);
        }
    }
}
