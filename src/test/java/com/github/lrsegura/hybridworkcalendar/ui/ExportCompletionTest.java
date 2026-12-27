package com.github.lrsegura.hybridworkcalendar.ui;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static com.github.lrsegura.hybridworkcalendar.ui.SwingTestSupport.onEdt;
import static com.github.lrsegura.hybridworkcalendar.ui.SwingTestSupport.waitOnEdtUntil;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AccessDeniedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.Executor;
import java.util.concurrent.RejectedExecutionException;

import javax.swing.SwingUtilities;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;

import com.github.lrsegura.hybridworkcalendar.config.ApplicationConfigStore;
import com.github.lrsegura.hybridworkcalendar.config.ConfigLoadResult;
import com.github.lrsegura.hybridworkcalendar.export.EventCategory;
import com.github.lrsegura.hybridworkcalendar.export.ExportFiles;
import com.github.lrsegura.hybridworkcalendar.export.ExportScope;
import com.github.lrsegura.hybridworkcalendar.export.ICalendarExporter;
import com.github.lrsegura.hybridworkcalendar.export.PdfCalendarExporter;
import com.github.lrsegura.hybridworkcalendar.export.WorkdayFilter;
import com.github.lrsegura.hybridworkcalendar.i18n.ApplicationLanguage;
import com.github.lrsegura.hybridworkcalendar.i18n.LocalizedMessage;
import com.github.lrsegura.hybridworkcalendar.i18n.Messages;

/**
 * The end of an export in the window (RF-23), with the real panel, actions and writers: the names
 * suggested for each planning mode, and one confirmation for each file that is published, and for
 * nothing else. The confirmations are recorded instead of shown.
 */
@ExtendWith(FlatLafExtension.class)
class ExportCompletionTest {

    private static final Clock CLOCK = Clock.fixed(Instant.parse("2027-01-13T12:00:00Z"), ZoneOffset.UTC);
    private static final String WEEKLY = "schemaVersion=3\nscheduleType=WEEKLY\nremoteWeeks=3\nonSiteWeeks=1\n"
            + "referenceWeekStart=2027-01-03\ntheme=LIGHT\nlanguage=ENGLISH\n";
    private static final String SINGLE_DAY = "schemaVersion=3\nscheduleType=SINGLE_DAY_EVERY_FOUR_WEEKS\n"
            + "referenceWeekStart=2027-01-03\nonSiteDay=WEDNESDAY\ntheme=LIGHT\nlanguage=ENGLISH\n";
    private static final String REMOTE = "schemaVersion=3\nscheduleType=FULLY_REMOTE\ntheme=LIGHT\nlanguage=ENGLISH\n";
    private static final String NO_CYCLE = "schemaVersion=3\nscheduleType=WEEKLY\nremoteWeeks=3\nonSiteWeeks=1\n"
            + "referenceWeekStart=\ntheme=LIGHT\nlanguage=ENGLISH\n";
    private static final String HOLIDAY = "holiday.2027-01-20=Sample\n";
    private static final String VACATION = "vacation.start=2027-01-11\nvacation.days=5\n";

    @TempDir
    Path temporary;

    private final ManualExecutor executor = new ManualExecutor();
    private final ScriptedExportDialogs pdfDialogs = new ScriptedExportDialogs();
    private final ScriptedICalendarDialogs icsDialogs = new ScriptedICalendarDialogs();
    private final RecordingHost host = new RecordingHost();
    private MainPanel panel;
    private PdfExportAction pdf;
    private ICalendarExportAction ics;
    /** Thrown by the next export instead of writing. */
    private RuntimeException writerBug;

    /** The window, as the confirmations see it. */
    private static final class RecordingHost implements ExportConfirmations.Host {

        private final List<ExportCompletion> shown = new ArrayList<>();
        private boolean closed;
        /** Another dialog of the window is open, and what to run once it closes. */
        private boolean busy;
        private final List<Runnable> onceClosed = new ArrayList<>();
        private boolean onEdt = true;
        /** What happens while a confirmation is shown. */
        private Runnable whileShown = () -> { };

        @Override
        public boolean isClosed() {
            return closed;
        }

        @Override
        public boolean isBusy(Runnable action) {
            if (busy) {
                onceClosed.add(action);
            }
            return busy;
        }

        @Override
        public void show(ExportCompletion completion) {
            onEdt &= SwingUtilities.isEventDispatchThread();
            shown.add(completion);
            whileShown.run();
        }

        private void closeDialog() {
            busy = false;
            List.copyOf(onceClosed).forEach(Runnable::run);
            onceClosed.clear();
        }
    }

    enum Format {
        PDF, ICS;

        String extension() {
            return this == PDF ? ".pdf" : ".ics";
        }
    }

    private Path configFile() {
        return temporary.resolve("config.properties");
    }

    private void open(String content) throws IOException {
        open(content, executor);
    }

    /** Assembles the window's content as MainFrame does, with recorded dialogs. */
    private void open(String content, Executor fileExecutor) throws IOException {
        Files.writeString(configFile(), content, StandardCharsets.ISO_8859_1);
        ApplicationConfigStore store = new ApplicationConfigStore(configFile());
        ConfigLoadResult loaded = store.load();
        PdfCalendarExporter pdfExporter = new PdfCalendarExporter();
        ICalendarExporter icsExporter = new ICalendarExporter(CLOCK);
        onEdt(() -> {
            panel = new MainPanel(CLOCK, store, loaded, fileExecutor, Messages.english());
            ExportGuard guard = new ExportGuard();
            ExportConfirmations confirmations = new ExportConfirmations(host);
            pdf = new PdfExportAction(panel::exportRequest, pdfDialogs, (request, file, replace) -> {
                failIfAsked();
                return pdfExporter.export(request, file, replace);
            }, fileExecutor, guard, completion -> MainFrame.reportExport(completion, panel, confirmations),
                    panel::showExportFailed);
            ics = new ICalendarExportAction(panel::exportSnapshot, icsDialogs, (request, file, replace) -> {
                failIfAsked();
                return icsExporter.export(request, file, replace);
            }, fileExecutor, guard, completion -> MainFrame.reportExport(completion, panel, confirmations),
                    panel::showExportFailed);
            panel.setExportableListener(guard::refresh);
        });
    }

    private void failIfAsked() {
        if (writerBug != null) {
            RuntimeException bug = writerBug;
            writerBug = null;
            throw bug;
        }
    }

    private ScriptedExportDialogs files(Format format) {
        return format == Format.PDF ? pdfDialogs : icsDialogs.files();
    }

    private void start(Format format) {
        if (format == Format.ICS) {
            icsDialogs.confirmOptions();
        }
        onEdt(format == Format.PDF ? pdf::start : ics::start);
    }

    /** Lets the queued export finish and everything that follows it on the EDT happen. */
    private void finish() {
        executor.runAll();
        waitOnEdtUntil(() -> !pdf.isBusy(), "the export finishes");
        onEdt(() -> { });
        onEdt(() -> { });
    }

    private void mode(PlanningMode mode) {
        onEdt(() -> panel.getModeButton(mode).doClick(0));
    }

    /** What the save dialogs of both formats suggest now, each cancelled. */
    private List<String> suggestions() {
        pdfDialogs.suggestions().clear();
        icsDialogs.files().suggestions().clear();
        pdfDialogs.cancel();
        icsDialogs.files().cancel();
        start(Format.PDF);
        start(Format.ICS);
        return List.of(pdfDialogs.suggestions().getFirst().toString(), icsDialogs.files().suggestions().getFirst().toString());
    }

    // ---- Suggested names -------------------------------------------------------------------

    @Test
    @DisplayName("Work Schedule suggests a work calendar, also with a saved vacation, holidays only or without a cycle")
    void fromWorkSchedule() throws IOException {
        for (String content : List.of(WEEKLY, SINGLE_DAY, WEEKLY + VACATION, WEEKLY + HOLIDAY, NO_CYCLE + VACATION,
                NO_CYCLE + HOLIDAY)) {
            open(content);
            assertEquals(List.of("work-calendar-2027-01.pdf", "work-calendar-2027-01.ics"), suggestions(), content);
        }
    }

    @Test
    @DisplayName("The planner suggests a vacation calendar for a saved, unsaved or missing vacation, with any schedule or none")
    void fromPlanner() throws IOException {
        List<String> expected = List.of("vacation-calendar-2027-01.pdf", "vacation-calendar-2027-01.ics");
        for (String content : List.of(WEEKLY, SINGLE_DAY + VACATION, WEEKLY + HOLIDAY, REMOTE + VACATION, REMOTE + HOLIDAY,
                NO_CYCLE + HOLIDAY, NO_CYCLE + VACATION)) {
            open(content);
            mode(PlanningMode.VACATION_PLANNER);
            assertEquals(expected, suggestions(), content);
            onEdt(() -> panel.getPlanner().chooseDate(LocalDate.of(2027, 1, 5)));
            assertEquals(expected, suggestions(), content + "with a simulation");
        }
    }

    @Test
    @DisplayName("Annual and Spanish: the year, with the Spanish names of each mode")
    void annualInSpanish() throws IOException {
        open(WEEKLY + VACATION);
        onEdt(() -> {
            panel.applyLanguage(Messages.of(ApplicationLanguage.SPANISH));
            panel.getAnnualViewButton().doClick(0);
        });
        assertEquals(List.of("calendario-laboral-2027.pdf", "calendario-laboral-2027.ics"), suggestions());
        mode(PlanningMode.VACATION_PLANNER);
        assertEquals(List.of("calendario-vacaciones-2027.pdf", "calendario-vacaciones-2027.ics"), suggestions());
    }

    @Test
    @DisplayName("The iCalendar options preview what the save dialog then suggests, for each period and whatever is included")
    void optionsPreview() throws IOException {
        open(WEEKLY + VACATION + HOLIDAY);
        mode(PlanningMode.VACATION_PLANNER);
        for (ExportScope scope : ExportScope.values()) {
            for (EventCategory category : List.of(EventCategory.WORK_SCHEDULE, EventCategory.VACATION, EventCategory.HOLIDAYS)) {
                ICalendarExportAction.Options options = new ICalendarExportAction.Options(scope,
                        WorkdayFilter.ON_SITE_AND_REMOTE, Set.of(category));
                icsDialogs.chooseOptions(options);
                icsDialogs.files().cancel();
                onEdt(ics::start);
                ICalendarExportAction.Snapshot snapshot = icsDialogs.shownOptions().getLast().snapshot();
                ICalendarOptionsPanel preview = onEdt(() -> new ICalendarOptionsPanel(snapshot, snapshot.defaultOptions(),
                        chosen -> { }, () -> { }));
                onEdt(() -> {
                    preview.getPeriodButton(scope).doClick(0);
                    if (!preview.getCategoryButton(category).isSelected()) {
                        preview.getCategoryButton(category).doClick(0);
                    }
                });
                String expected = scope == ExportScope.MONTH ? "vacation-calendar-2027-01.ics" : "vacation-calendar-2027.ics";
                assertAll(
                        () -> assertEquals(expected, onEdt(() -> preview.getFileNameLabel().getText())),
                        () -> assertEquals(Path.of(expected), icsDialogs.files().suggestions().getLast()));
            }
        }
    }

    @ParameterizedTest
    @EnumSource(Format.class)
    @DisplayName("What the window shows after the export starts changes neither its name, its file nor where it is confirmed")
    void captured(Format format) throws IOException {
        open(WEEKLY + VACATION);
        mode(PlanningMode.VACATION_PLANNER);
        Runnable changes = () -> {
            panel.getModeButton(PlanningMode.WORK_SCHEDULE).doClick(0);
            panel.getNextMonthButton().doClick(0);
            panel.getAnnualViewButton().doClick(0);
            panel.applyLanguage(Messages.of(ApplicationLanguage.SPANISH));
        };
        Path file = temporary.resolve("mine" + format.extension());
        // iCalendar: already while its options are open, before its name is suggested.
        icsDialogs.whileChoosingOptions(changes);
        files(format).choose(file);
        start(format);
        if (format == Format.PDF) {
            onEdt(changes);
        }
        finish();
        assertAll(
                () -> assertEquals(List.of(Path.of("vacation-calendar-2027-01" + format.extension())), files(format).suggestions()),
                () -> assertEquals(List.of(file), host.shown.stream().map(ExportCompletion::file).toList()),
                () -> assertTrue(onEdt(panel::getStatusText).startsWith("Se export"), "the status line is in the language shown"),
                () -> assertTrue(onEdt(panel::getStatusText).contains("enero de 2027")));
    }

    // ---- One confirmation for each published file ------------------------------------------

    @ParameterizedTest
    @CsvSource({
            "PDF, Mi calendario ñ 日,     Mi calendario ñ 日.pdf",
            "PDF, UPPER.PDF,              UPPER.PDF",
            "ICS, Mi calendario ñ 日.ics, Mi calendario ñ 日.ics",
            "ICS, upper.Ics,              upper.Ics"
    })
    @DisplayName("The confirmation has the file the user named, in the folder they chose, once, on the EDT")
    void customName(Format format, String typed, String expected) throws IOException {
        open(WEEKLY);
        Path folder = Files.createDirectory(temporary.resolve("Otra carpeta"));
        files(format).choose(folder.resolve(typed));
        start(format);
        assertEquals(List.of(), host.shown, "not before the file is published");
        finish();
        Path file = folder.resolve(expected);
        assertAll(
                () -> assertEquals(1, host.shown.size()),
                () -> assertTrue(host.onEdt),
                () -> assertEquals(file, host.shown.getFirst().file()),
                () -> assertTrue(host.shown.getFirst().file().isAbsolute()),
                () -> assertEquals(Optional.empty(), host.shown.getFirst().cleanupNote()),
                () -> assertEquals(Messages.english().render(host.shown.getFirst().status()), onEdt(panel::getStatusText)),
                () -> assertTrue(onEdt(panel::getStatusText).endsWith(" to " + file + ".")),
                () -> assertEquals(WEEKLY, Files.readString(configFile())),
                () -> {
                    try (var published = Files.list(folder)) {
                        assertEquals(List.of(file), published.toList());
                    }
                });
    }

    @ParameterizedTest
    @EnumSource(Format.class)
    @DisplayName("Refusing to replace a file confirms nothing; accepting confirms that file, with its new content")
    void replacement(Format format) throws IOException {
        open(WEEKLY);
        Path existing = Files.writeString(temporary.resolve("old" + format.extension()), "old");
        files(format).choose(existing).answerReplace(false).cancel();
        start(format);
        finish();
        assertAll(() -> assertEquals(List.of(), host.shown), () -> assertEquals("old", Files.readString(existing)));

        files(format).choose(existing).answerReplace(true);
        start(format);
        finish();
        assertAll(
                () -> assertEquals(List.of(existing), host.shown.stream().map(ExportCompletion::file).toList()),
                () -> assertTrue(Files.size(existing) > 3));
    }

    @Test
    @DisplayName("Cancelling anywhere, or an iCalendar choice without events, confirms nothing and says nothing")
    void cancelled() throws IOException {
        open(WEEKLY);
        String before = onEdt(panel::getStatusText);
        pdfDialogs.cancel();
        start(Format.PDF);
        icsDialogs.cancelOptions();
        onEdt(ics::start);
        icsDialogs.files().cancel();
        start(Format.ICS);
        onEdt(() -> panel.getNextMonthButton().doClick(0));
        icsDialogs.chooseOptions(new ICalendarExportAction.Options(ExportScope.MONTH, WorkdayFilter.ON_SITE_ONLY,
                Set.of(EventCategory.HOLIDAYS))).cancelOptions();
        onEdt(ics::start);
        finish();
        assertAll(
                () -> assertEquals(1, icsDialogs.information().size()),
                () -> assertEquals(List.of(), host.shown),
                () -> assertEquals(before, onEdt(panel::getStatusText)),
                () -> assertTrue(onEdt(pdf::isEnabled)));
    }

    @ParameterizedTest
    @EnumSource(Format.class)
    @DisplayName("A failed or unexpected end confirms nothing, keeps its error, and the next export is confirmed")
    void failures(Format format) throws IOException {
        open(WEEKLY);
        Path folder = Files.createDirectory(temporary.resolve("gone"));
        files(format).choose(folder.resolve("a" + format.extension()));
        start(format);
        Files.delete(folder);
        finish();
        assertTrue(onEdt(panel::getStatusText).startsWith("Could not export January 2027 ("), onEdt(panel::getStatusText));

        writerBug = new IllegalStateException("bug");
        files(format).choose(temporary.resolve("b" + format.extension()));
        start(format);
        finish();
        assertAll(
                () -> assertTrue(onEdt(panel::getStatusText).contains("(unexpected error)")),
                () -> assertEquals(List.of(), host.shown));

        files(format).choose(temporary.resolve("b" + format.extension()));
        start(format);
        finish();
        assertEquals(1, host.shown.size());
    }

    @ParameterizedTest
    @EnumSource(Format.class)
    @DisplayName("An executor that is shutting down: told, not confirmed, and the exports are available again")
    void rejected(Format format) throws IOException {
        open(WEEKLY, task -> {
            throw new RejectedExecutionException("shut down");
        });
        files(format).choose(temporary.resolve("a" + format.extension()));
        start(format);
        onEdt(() -> { });
        assertAll(
                () -> assertTrue(onEdt(panel::getStatusText).startsWith(
                        "Could not export January 2027 (the application is closing).")),
                () -> assertEquals(List.of(), host.shown),
                () -> assertFalse(onEdt(pdf::isBusy)),
                () -> assertTrue(onEdt(pdf::isEnabled) && onEdt(ics::isEnabled)));
    }

    // ---- When it is shown ------------------------------------------------------------------

    @Test
    @DisplayName("While a confirmation is open another export may start and finish: its own waits, and none is stacked or lost")
    void oneAtATime() throws IOException {
        open(WEEKLY);
        Path first = temporary.resolve("first.pdf");
        Path second = temporary.resolve("second.pdf");
        List<Integer> shownMeanwhile = new ArrayList<>();
        List<Boolean> busyWhileShown = new ArrayList<>();
        host.whileShown = () -> {
            busyWhileShown.add(pdf.isBusy());
            if (host.shown.size() == 1) {
                pdfDialogs.choose(second);
                pdf.start();
                // Off the EDT, as the file executor does.
                Thread.ofPlatform().start(executor::runAll);
                // The modal dialog's own event loop.
                java.awt.SecondaryLoop loop = java.awt.Toolkit.getDefaultToolkit().getSystemEventQueue().createSecondaryLoop();
                javax.swing.Timer timer = new javax.swing.Timer(200, event -> loop.exit());
                timer.setRepeats(false);
                timer.start();
                loop.enter();
                shownMeanwhile.add(host.shown.size());
            }
        };
        pdfDialogs.choose(first);
        start(Format.PDF);
        finish();
        waitOnEdtUntil(() -> host.shown.size() == 2, "the second confirmation is shown");
        assertAll(
                () -> assertEquals(List.of(false, false), busyWhileShown, "an open confirmation is not an export in progress"),
                () -> assertEquals(List.of(1), shownMeanwhile, "not over the first"),
                () -> assertEquals(List.of(first, second), host.shown.stream().map(ExportCompletion::file).toList()));
    }

    @Test
    @DisplayName("Over another dialog, such as About, only the status line tells it; the confirmation follows once that closes")
    void waitsForOtherDialogs() throws IOException {
        open(WEEKLY);
        host.busy = true;
        pdfDialogs.choose(temporary.resolve("a.pdf"));
        start(Format.PDF);
        finish();
        assertAll(
                () -> assertTrue(onEdt(panel::getStatusText).startsWith("Exported January 2027 to ")),
                () -> assertEquals(List.of(), host.shown));
        onEdt(host::closeDialog);
        onEdt(() -> { });
        assertEquals(1, host.shown.size());
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    @DisplayName("After the window closes the accepted export is still written, and nothing is shown")
    void closedWindow(boolean whileWaiting) throws IOException {
        open(WEEKLY);
        Path file = temporary.resolve("a.pdf");
        pdfDialogs.choose(file);
        start(Format.PDF);
        host.busy = whileWaiting;
        host.closed = !whileWaiting;
        finish();
        onEdt(() -> {
            host.closed = true;
            host.closeDialog();
        });
        onEdt(() -> { });
        assertAll(() -> assertTrue(Files.size(file) > 0), () -> assertEquals(List.of(), host.shown));
    }

    // ---- The completion itself -------------------------------------------------------------

    @Test
    @DisplayName("A temporary file left behind is a note of a success, whose file is the published one")
    void cleanupNote() {
        Path file = temporary.resolve("a.pdf");
        Path leftover = temporary.resolve(".a.pdf.1.tmp");
        ExportCompletion completion = ExportCompletion.of(new ExportFiles.Publication(file, Optional.of(
                new ExportFiles.CleanupFailure(leftover, new AccessDeniedException(leftover.toString())))),
                published -> LocalizedMessage.of("export.pdf.success", "2027", published));
        String note = "Its temporary file " + leftover + " could not be removed (permission denied); you can delete it.";
        assertAll(
                () -> assertEquals(file, completion.file()),
                () -> assertEquals(note, Messages.english().render(completion.cleanupNote().orElseThrow())),
                () -> assertEquals("Exported 2027 to " + file + ". " + note, Messages.english().render(completion.status())));
    }

    @Test
    @DisplayName("The path is shown without .., unless a symbolic link makes that another file")
    void readablePath() throws IOException {
        Path folder = Files.createDirectories(temporary.resolve("real/inner"));
        Files.createFile(temporary.resolve("real/a.pdf"));
        Path plain = folder.resolve("../a.pdf");
        Path link = Files.createSymbolicLink(temporary.resolve("link"), folder);
        Path throughLink = link.resolve("../a.pdf");
        assertAll(
                () -> assertEquals(temporary.resolve("real/a.pdf"), completionOf(plain).file()),
                () -> assertEquals(throughLink, completionOf(throughLink).file(), "not " + temporary.resolve("a.pdf")));
    }

    private static ExportCompletion completionOf(Path file) {
        return ExportCompletion.of(new ExportFiles.Publication(file, Optional.empty()),
                published -> LocalizedMessage.of("export.pdf.success", "2027", published));
    }
}
