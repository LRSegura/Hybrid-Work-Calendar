package com.github.lrsegura.hybridworkcalendar.ui;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static com.github.lrsegura.hybridworkcalendar.ui.SwingTestSupport.onEdt;
import static com.github.lrsegura.hybridworkcalendar.ui.SwingTestSupport.waitOnEdtUntil;

import java.awt.event.ActionEvent;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.io.IOException;
import java.nio.file.AccessDeniedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.Executor;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import javax.swing.Action;
import javax.swing.KeyStroke;
import javax.swing.SwingUtilities;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.github.lrsegura.hybridworkcalendar.domain.Horizons;
import com.github.lrsegura.hybridworkcalendar.domain.WorkSchedule;
import com.github.lrsegura.hybridworkcalendar.export.CalendarExportRequest;
import com.github.lrsegura.hybridworkcalendar.export.ExportFiles;
import com.github.lrsegura.hybridworkcalendar.export.ExportScope;
import com.github.lrsegura.hybridworkcalendar.export.ICalendarExportRequest;
import com.github.lrsegura.hybridworkcalendar.export.WorkdayFilter;
import com.github.lrsegura.hybridworkcalendar.i18n.ApplicationLanguage;
import com.github.lrsegura.hybridworkcalendar.i18n.LocalizedMessage;
import com.github.lrsegura.hybridworkcalendar.i18n.Messages;

/**
 * The File → Export to iCalendar... action on its own: when it is enabled, the options it offers,
 * the options and save dialog loops, the export guard it shares with the PDF export, and the
 * outcome reported on the EDT. Dialogs are scripted and the export runs when the test decides.
 */
class ICalendarExportActionTest {

    /** The status messages are compared in English. */
    private static String english(LocalizedMessage message) {
        return Messages.english().render(message);
    }

    private static final WorkSchedule WEEKLY_3X1 = new WorkSchedule(LocalDate.of(2027, 1, 3), 3, 1);
    private static final ICalendarExportAction.Snapshot JANUARY_MONTHLY =
            new ICalendarExportAction.Snapshot(WEEKLY_3X1, YearMonth.of(2027, 1), CalendarView.MONTHLY, ApplicationLanguage.ENGLISH, Horizons.EVERYTHING);
    private static final ICalendarExportAction.Options MONTH_ON_SITE =
            new ICalendarExportAction.Options(ExportScope.MONTH, WorkdayFilter.ON_SITE_ONLY);

    @TempDir
    Path folder;

    private final AtomicReference<Optional<ICalendarExportAction.Snapshot>> current =
            new AtomicReference<>(Optional.of(JANUARY_MONTHLY));
    private final ScriptedICalendarDialogs dialogs = new ScriptedICalendarDialogs();
    private final ManualExecutor executor = new ManualExecutor();
    private final ExportGuard guard = onEdt(ExportGuard::new);
    private final List<Export> exports = new ArrayList<>();
    private final List<String> successes = new ArrayList<>();
    private final List<String> failures = new ArrayList<>();
    private Throwable nextFailure;
    private ExportFiles.CleanupFailure nextCleanupFailure;

    private record Export(ICalendarExportRequest request, Path file, boolean replaceExisting, boolean onEdt) {
    }

    private ICalendarExportAction createAction() {
        return createAction(executor);
    }

    private ICalendarExportAction createAction(Executor runner) {
        return onEdt(() -> new ICalendarExportAction(current::get, dialogs, (request, file, replace) -> {
            exports.add(new Export(request, file, replace, SwingUtilities.isEventDispatchThread()));
            if (nextFailure instanceof IOException failure) {
                nextFailure = null;
                throw failure;
            }
            if (nextFailure instanceof RuntimeException failure) {
                nextFailure = null;
                throw failure;
            }
            ExportFiles.CleanupFailure cleanupFailure = nextCleanupFailure;
            nextCleanupFailure = null;
            return new ExportFiles.Publication(file, Optional.ofNullable(cleanupFailure));
        }, runner, guard, completion -> successes.add(english(completion.status())), message -> failures.add(english(message))));
    }

    private static ICalendarExportRequest request(ICalendarExportAction.Snapshot snapshot, ExportScope scope,
            WorkdayFilter filter) {
        return ICalendarExportRequest.of(snapshot.period(scope), filter);
    }

    private void finish(ICalendarExportAction action) {
        executor.runAll();
        waitOnEdtUntil(() -> !action.isBusy(), "the export finishes");
    }

    // ---- Eligibility -----------------------------------------------------------------------

    @Test
    @DisplayName("Enabled only with an active schedule; Ctrl+I, Alt+I and the description are set")
    void enabledWithActiveSchedule() {
        ICalendarExportAction action = createAction();
        assertTrue(onEdt(action::isEnabled));
        current.set(Optional.empty());
        onEdt(action::refreshEnabled);
        assertAll(
                () -> assertFalse(onEdt(action::isEnabled)),
                () -> assertEquals("Export to iCalendar...", action.getValue(Action.NAME)),
                () -> assertEquals(KeyEvent.VK_I, action.getValue(Action.MNEMONIC_KEY)),
                () -> assertEquals(KeyStroke.getKeyStroke(KeyEvent.VK_I, InputEvent.CTRL_DOWN_MASK),
                        action.getValue(Action.ACCELERATOR_KEY)),
                () -> assertEquals("Save a month or year of the active cycle as an iCalendar file",
                        action.getValue(Action.LONG_DESCRIPTION)));
    }

    @Test
    @DisplayName("Without an active schedule, running the action anyway opens no dialog and exports nothing")
    void checksEligibilityItself() {
        current.set(Optional.empty());
        ICalendarExportAction action = createAction();
        onEdt(() -> action.actionPerformed(new ActionEvent(this, ActionEvent.ACTION_PERFORMED, "")));
        assertAll(
                () -> assertEquals(List.of(), dialogs.shownOptions()),
                () -> assertEquals(List.of(), dialogs.files().suggestions()),
                () -> assertEquals(0, executor.pendingCount()),
                () -> assertFalse(onEdt(guard::isBusy)),
                () -> assertFalse(onEdt(action::isEnabled)));
    }

    // ---- Options ---------------------------------------------------------------------------

    @Test
    @DisplayName("Monthly offers the month first, Annual the year; on-site days only by default, again at each opening")
    void defaultOptions() {
        ICalendarExportAction action = createAction();
        ICalendarExportAction.Snapshot annual =
                new ICalendarExportAction.Snapshot(WEEKLY_3X1, YearMonth.of(2028, 6), CalendarView.ANNUAL, ApplicationLanguage.ENGLISH, Horizons.EVERYTHING);
        dialogs.chooseOptions(new ICalendarExportAction.Options(ExportScope.YEAR, WorkdayFilter.REMOTE_ONLY));
        dialogs.files().cancel();
        onEdt(action::start);
        current.set(Optional.of(annual));
        dialogs.cancelOptions();
        onEdt(action::start);
        assertEquals(List.of(new ScriptedICalendarDialogs.Shown(JANUARY_MONTHLY, MONTH_ON_SITE),
                        new ScriptedICalendarDialogs.Shown(annual,
                                new ICalendarExportAction.Options(ExportScope.YEAR, WorkdayFilter.ON_SITE_ONLY))),
                dialogs.shownOptions(), "the choices of the first export are not kept");
    }

    @Test
    @DisplayName("Cancelling the options does nothing at all")
    void cancelOptions() throws IOException {
        ICalendarExportAction action = createAction();
        dialogs.cancelOptions();
        onEdt(action::start);
        assertAll(
                () -> assertEquals(1, dialogs.shownOptions().size()),
                () -> assertEquals(List.of(), dialogs.files().suggestions(), "no save dialog"),
                () -> assertEquals(0, executor.pendingCount()),
                () -> assertEquals(List.of(), successes),
                () -> assertEquals(List.of(), failures),
                () -> assertFalse(onEdt(action::isBusy)),
                () -> assertTrue(onEdt(action::isEnabled)),
                () -> assertEquals(List.of(), filesInFolder()));
    }

    @Test
    @DisplayName("Cancelling the save dialog does nothing either, and releases the export")
    void cancelSaveDialog() {
        ICalendarExportAction action = createAction();
        dialogs.confirmOptions();
        dialogs.files().cancel();
        onEdt(action::start);
        assertAll(
                () -> assertEquals(List.of(Path.of("work-calendar-2027-01.ics")), dialogs.files().suggestions()),
                () -> assertEquals(0, executor.pendingCount()),
                () -> assertFalse(onEdt(action::isBusy)),
                () -> assertTrue(onEdt(action::isEnabled)));
    }

    @Test
    @DisplayName("No matching workday: explained before any save dialog, then the options open again as chosen")
    void noMatches() {
        // 52 remote weeks after one on-site week: March 2027 has no on-site day.
        WorkSchedule longRemote = new WorkSchedule(LocalDate.of(2027, 1, 3), 52, 1);
        ICalendarExportAction.Snapshot march =
                new ICalendarExportAction.Snapshot(longRemote, YearMonth.of(2027, 3), CalendarView.MONTHLY, ApplicationLanguage.ENGLISH, Horizons.EVERYTHING);
        current.set(Optional.of(march));
        ICalendarExportAction action = createAction();
        ICalendarExportAction.Options remote = new ICalendarExportAction.Options(ExportScope.MONTH, WorkdayFilter.REMOTE_ONLY);
        dialogs.confirmOptions().chooseOptions(remote);
        dialogs.files().choose(folder.resolve("march"));
        onEdt(action::start);
        assertAll(
                () -> assertEquals(List.of("No matching workdays in March 2027. Choose another period or workday filter."),
                        dialogs.information()),
                () -> assertEquals(List.of(new ScriptedICalendarDialogs.Shown(march, MONTH_ON_SITE),
                        new ScriptedICalendarDialogs.Shown(march, MONTH_ON_SITE)), dialogs.shownOptions(),
                        "the options open again with the choice kept"),
                () -> assertEquals(1, dialogs.files().suggestions().size(), "a save dialog only for the second choice"),
                () -> assertEquals(1, executor.pendingCount()));
        finish(action);
        assertEquals(request(march, ExportScope.MONTH, WorkdayFilter.REMOTE_ONLY), exports.getFirst().request());
    }

    @Test
    @DisplayName("No matching workday, then Cancel: no file, no save dialog, nothing queued")
    void noMatchesThenCancel() throws IOException {
        WorkSchedule longRemote = new WorkSchedule(LocalDate.of(2027, 1, 3), 52, 1);
        current.set(Optional.of(new ICalendarExportAction.Snapshot(longRemote, YearMonth.of(2027, 3), CalendarView.MONTHLY, ApplicationLanguage.ENGLISH, Horizons.EVERYTHING)));
        ICalendarExportAction action = createAction();
        dialogs.confirmOptions().cancelOptions();
        onEdt(action::start);
        assertAll(
                () -> assertEquals(1, dialogs.information().size()),
                () -> assertEquals(List.of(), dialogs.files().suggestions()),
                () -> assertEquals(0, executor.pendingCount()),
                () -> assertFalse(onEdt(action::isBusy)),
                () -> assertEquals(List.of(), filesInFolder()));
    }

    @Test
    @DisplayName("A period an iCalendar file cannot hold is explained, and another one can be chosen")
    void unsupportedPeriod() {
        current.set(Optional.of(new ICalendarExportAction.Snapshot(WEEKLY_3X1, YearMonth.of(9999, 12), CalendarView.MONTHLY, ApplicationLanguage.ENGLISH, Horizons.EVERYTHING)));
        ICalendarExportAction action = createAction();
        dialogs.confirmOptions().cancelOptions();
        onEdt(action::start);
        assertAll(
                () -> assertEquals(1, dialogs.files().problems().size()),
                () -> assertTrue(dialogs.files().problems().getFirst().startsWith("December 9999 cannot be exported to iCalendar"),
                        dialogs.files().problems().getFirst()),
                () -> assertEquals(2, dialogs.shownOptions().size()),
                () -> assertEquals(0, executor.pendingCount()));
    }

    // ---- Export ----------------------------------------------------------------------------

    @Test
    @DisplayName("The chosen options and file are exported off the EDT; success tells how many workdays")
    void export() {
        ICalendarExportAction action = createAction();
        dialogs.chooseOptions(new ICalendarExportAction.Options(ExportScope.MONTH, WorkdayFilter.REMOTE_ONLY));
        dialogs.files().choose(folder.resolve("january"));
        onEdt(action::start);
        assertAll(
                () -> assertTrue(onEdt(action::isBusy)),
                () -> assertFalse(onEdt(action::isEnabled), "no second export while one is queued"),
                () -> assertEquals(1, executor.pendingCount()));
        finish(action);
        Path file = folder.resolve("january.ics");
        assertAll(
                () -> assertEquals(List.of(new Export(request(JANUARY_MONTHLY, ExportScope.MONTH, WorkdayFilter.REMOTE_ONLY),
                        file, false, false)), exports),
                () -> assertEquals(List.of("Exported 15 workdays for January 2027 to " + file + "."),
                        onEdt(() -> List.copyOf(successes))),
                () -> assertEquals(List.of(), failures),
                () -> assertTrue(onEdt(action::isEnabled)));
    }

    @Test
    @DisplayName("One matching workday is reported in the singular; the year option exports the cursor's year")
    void singularAndYear() {
        WorkSchedule wednesdays = WorkSchedule.singleDayEveryFourWeeks(LocalDate.of(2026, 11, 29), java.time.DayOfWeek.WEDNESDAY);
        ICalendarExportAction.Snapshot snapshot =
                new ICalendarExportAction.Snapshot(wednesdays, YearMonth.of(2027, 1), CalendarView.MONTHLY, ApplicationLanguage.ENGLISH, Horizons.EVERYTHING);
        current.set(Optional.of(snapshot));
        ICalendarExportAction action = createAction();
        dialogs.confirmOptions();
        dialogs.files().choose(folder.resolve("january.ics"));
        onEdt(action::start);
        finish(action);
        dialogs.chooseOptions(new ICalendarExportAction.Options(ExportScope.YEAR, WorkdayFilter.ON_SITE_ONLY));
        dialogs.files().choose(folder.resolve("year.ics"));
        onEdt(action::start);
        finish(action);
        assertAll(
                () -> assertEquals("Exported 1 workday for January 2027 to " + folder.resolve("january.ics") + ".",
                        onEdt(() -> successes.getFirst())),
                () -> assertEquals(CalendarExportRequest.forYear(java.time.Year.of(2027), wednesdays, Horizons.EVERYTHING),
                        exports.get(1).request().getPeriod()),
                () -> assertEquals(Path.of("work-calendar-2027.ics"), dialogs.files().suggestions().get(1)),
                () -> assertEquals("Exported 13 workdays for 2027 to " + folder.resolve("year.ics") + ".",
                        onEdt(() -> successes.get(1))));
    }

    @Test
    @DisplayName("Save dialog rules: other extensions, a missing folder and a folder are explained; replacing needs a yes")
    void saveDialogRules() throws IOException {
        ICalendarExportAction action = createAction();
        Path existing = Files.writeString(folder.resolve("existing.ics"), "kept");
        Path directory = Files.createDirectory(folder.resolve("folder.ics"));
        dialogs.confirmOptions();
        dialogs.files().choose(folder.resolve("january.pdf")).choose(folder.resolve("missing").resolve("january"))
                .choose(directory).choose(existing).answerReplace(false).choose(existing).answerReplace(true);
        onEdt(action::start);
        List<String> problems = dialogs.files().problems();
        assertAll(
                () -> assertEquals(3, problems.size(), problems::toString),
                () -> assertTrue(problems.get(0).contains("\"january.pdf\" is not an iCalendar file name"), problems.get(0)),
                () -> assertTrue(problems.get(1).endsWith("does not exist. Choose an existing folder."), problems.get(1)),
                () -> assertEquals(directory + " is a folder. Choose a file name for the iCalendar file.", problems.get(2)),
                () -> assertEquals(List.of(existing, existing), dialogs.files().confirmations()),
                () -> assertEquals(1, dialogs.shownOptions().size(), "a refused replacement asks for a file, not options"),
                () -> assertEquals(1, executor.pendingCount()),
                () -> assertEquals("kept", Files.readString(existing)),
                () -> assertFalse(Files.exists(folder.resolve("missing")), "no folder is created"));
        finish(action);
        assertAll(
                () -> assertEquals(existing, exports.getFirst().file()),
                () -> assertTrue(exports.getFirst().replaceExisting()));
    }

    @Test
    @DisplayName("The snapshot is captured before the options dialog: what changes while it is open is not exported")
    void capturedBeforeDialog() {
        ICalendarExportAction action = createAction();
        ICalendarExportAction.Snapshot later = new ICalendarExportAction.Snapshot(new WorkSchedule(LocalDate.of(2027, 1, 3), 2, 2),
                YearMonth.of(2030, 5), CalendarView.ANNUAL, ApplicationLanguage.ENGLISH, Horizons.EVERYTHING);
        dialogs.confirmOptions().whileChoosingOptions(() -> current.set(Optional.of(later)));
        dialogs.files().choose(folder.resolve("january.ics"));
        onEdt(action::start);
        finish(action);
        assertEquals(request(JANUARY_MONTHLY, ExportScope.MONTH, WorkdayFilter.ON_SITE_ONLY), exports.getFirst().request());
    }

    // ---- One export at a time --------------------------------------------------------------

    @Test
    @DisplayName("Repeated commands while the options or save dialog is open, or the export queued, start nothing else")
    void oneExportAtATime() {
        ICalendarExportAction action = createAction();
        AtomicBoolean reentered = new AtomicBoolean();
        dialogs.confirmOptions().whileChoosingOptions(() -> {
            if (reentered.compareAndSet(false, true)) {
                action.actionPerformed(new ActionEvent(this, ActionEvent.ACTION_PERFORMED, ""));
            }
        });
        dialogs.files().choose(folder.resolve("january.ics")).whileChoosing(action::start);
        onEdt(action::start);
        onEdt(action::start);
        assertAll(
                () -> assertTrue(reentered.get()),
                () -> assertEquals(1, dialogs.shownOptions().size(), "one options dialog"),
                () -> assertEquals(1, dialogs.files().suggestions().size(), "one save dialog"),
                () -> assertEquals(1, executor.pendingCount(), "one export"));
        finish(action);
        assertEquals(1, exports.size());
    }

    @Test
    @DisplayName("The PDF and iCalendar exports share one guard: while either is under way, neither starts")
    void sharedWithPdf() {
        ICalendarExportAction iCalendar = createAction();
        ScriptedExportDialogs pdfDialogs = new ScriptedExportDialogs();
        CalendarExportRequest january = CalendarExportRequest.forMonth(YearMonth.of(2027, 1), WEEKLY_3X1, Horizons.EVERYTHING);
        List<CalendarExportRequest> pdfExports = new ArrayList<>();
        PdfExportAction pdf = onEdt(() -> new PdfExportAction(() -> Optional.of(january), pdfDialogs, (request, file, replace) -> {
            pdfExports.add(request);
            return new ExportFiles.Publication(file, Optional.empty());
        }, executor, guard, message -> { }, message -> { }));

        // The iCalendar options are open: PDF is disabled and does nothing.
        List<Boolean> pdfEnabledMeanwhile = new ArrayList<>();
        dialogs.confirmOptions().whileChoosingOptions(() -> {
            pdfEnabledMeanwhile.add(pdf.isEnabled());
            pdf.start();
        });
        dialogs.files().choose(folder.resolve("january.ics"));
        onEdt(iCalendar::start);
        assertAll(
                () -> assertEquals(List.of(false), pdfEnabledMeanwhile),
                () -> assertEquals(List.of(), pdfDialogs.suggestions()),
                () -> assertFalse(onEdt(pdf::isEnabled), "the iCalendar export is queued"));
        finish(iCalendar);
        assertTrue(onEdt(pdf::isEnabled));

        // A PDF export is queued: iCalendar is disabled and does nothing.
        pdfDialogs.choose(folder.resolve("january.pdf"));
        onEdt(pdf::start);
        assertFalse(onEdt(iCalendar::isEnabled));
        onEdt(iCalendar::start);
        assertEquals(1, dialogs.shownOptions().size(), "no second options dialog");
        executor.runAll();
        waitOnEdtUntil(() -> !pdf.isBusy(), "the PDF export finishes");
        assertAll(
                () -> assertEquals(List.of(january), pdfExports),
                () -> assertTrue(onEdt(iCalendar::isEnabled)),
                () -> assertTrue(onEdt(pdf::isEnabled)));
    }

    @Test
    @DisplayName("A Reset while exporting lets the export finish, then leaves the action disabled")
    void resetDuringExport() {
        ICalendarExportAction action = createAction();
        dialogs.confirmOptions();
        dialogs.files().choose(folder.resolve("january.ics"));
        onEdt(action::start);
        current.set(Optional.empty());
        onEdt(guard::refresh);
        finish(action);
        assertAll(
                () -> assertEquals(request(JANUARY_MONTHLY, ExportScope.MONTH, WorkdayFilter.ON_SITE_ONLY), exports.getFirst().request()),
                () -> assertEquals(1, onEdt(() -> successes.size())),
                () -> assertFalse(onEdt(action::isEnabled)));
    }

    // ---- Outcomes --------------------------------------------------------------------------

    @Test
    @DisplayName("A failed export is reported, never as success, and a retry succeeds")
    void failureThenRetry() {
        ICalendarExportAction action = createAction();
        nextFailure = new AccessDeniedException(folder.resolve("january.ics").toString());
        dialogs.confirmOptions().confirmOptions();
        dialogs.files().choose(folder.resolve("january.ics")).choose(folder.resolve("january.ics"));
        onEdt(action::start);
        finish(action);
        assertAll(
                () -> assertEquals(List.of("Could not export January 2027 (permission denied: "
                        + folder.resolve("january.ics") + "). No file was saved."), onEdt(() -> List.copyOf(failures))),
                () -> assertEquals(List.of(), successes),
                () -> assertTrue(onEdt(action::isEnabled)));
        onEdt(action::start);
        finish(action);
        assertEquals(1, onEdt(() -> successes.size()));
    }

    @Test
    @DisplayName("A temporary file left after publication is a success with a warning")
    void cleanupFailureAfterPublication() {
        ICalendarExportAction action = createAction();
        Path leftover = folder.resolve(".january.ics.123.tmp");
        nextCleanupFailure = new ExportFiles.CleanupFailure(leftover, new AccessDeniedException(leftover.toString()));
        dialogs.confirmOptions();
        dialogs.files().choose(folder.resolve("january.ics"));
        onEdt(action::start);
        finish(action);
        assertAll(
                () -> assertEquals(List.of("Exported 5 workdays for January 2027 to " + folder.resolve("january.ics")
                        + ". Its temporary file " + leftover + " could not be removed (permission denied); you can delete it."),
                        onEdt(() -> List.copyOf(successes))),
                () -> assertEquals(List.of(), failures));
    }

    @Test
    @DisplayName("An unexpected error is reported briefly, without its details in the window")
    void unexpectedError() {
        ICalendarExportAction action = createAction();
        nextFailure = new IllegalStateException("writer bug");
        dialogs.confirmOptions();
        dialogs.files().choose(folder.resolve("january.ics"));
        onEdt(action::start);
        finish(action);
        assertAll(
                () -> assertEquals(List.of("Could not export January 2027 (unexpected error). No file was saved."),
                        onEdt(() -> List.copyOf(failures))),
                () -> assertTrue(onEdt(action::isEnabled)));
    }

    @Test
    @DisplayName("An executor that refuses the export: reported, nothing exported, and the action available again")
    void rejectedSubmission() {
        ICalendarExportAction action = createAction(task -> {
            throw new RejectedExecutionException("shut down");
        });
        dialogs.confirmOptions();
        dialogs.files().choose(folder.resolve("january.ics"));
        onEdt(action::start);
        assertAll(
                () -> assertEquals(List.of("Could not export January 2027 (the application is closing). No file was saved."),
                        failures),
                () -> assertEquals(List.of(), exports),
                () -> assertFalse(onEdt(action::isBusy)),
                () -> assertTrue(onEdt(action::isEnabled)));
    }

    @Test
    @DisplayName("With a real executor, the file is written on its thread, never on the EDT")
    void neverOnEdt() {
        ExecutorService realExecutor = Executors.newSingleThreadExecutor();
        try {
            ICalendarExportAction action = createAction(realExecutor);
            dialogs.confirmOptions();
            dialogs.files().choose(folder.resolve("january.ics"));
            onEdt(action::start);
            waitOnEdtUntil(() -> !action.isBusy(), "the export finishes");
            assertEquals(List.of(false), exports.stream().map(Export::onEdt).toList());
        } finally {
            realExecutor.shutdownNow();
        }
    }

    private List<Path> filesInFolder() throws IOException {
        try (var files = Files.list(folder)) {
            return files.sorted().toList();
        }
    }
}
