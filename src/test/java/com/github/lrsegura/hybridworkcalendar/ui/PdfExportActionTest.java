package com.github.lrsegura.hybridworkcalendar.ui;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static com.github.lrsegura.hybridworkcalendar.ui.SwingTestSupport.onEdt;
import static com.github.lrsegura.hybridworkcalendar.ui.SwingTestSupport.waitOnEdtUntil;
import java.awt.event.ActionEvent;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AccessDeniedException;
import java.nio.file.FileSystemException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.Year;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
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
import com.github.lrsegura.hybridworkcalendar.i18n.LocalizedMessage;
import com.github.lrsegura.hybridworkcalendar.i18n.Messages;

/**
 * The File → Export to PDF... action on its own: when it is enabled, the save dialog loop with its
 * file name checks, the single export at a time, and the outcome reported on the EDT. Dialogs are
 * scripted and the export runs when the test decides.
 */
class PdfExportActionTest {

    /** The status messages are compared in English. */
    private static String english(LocalizedMessage message) {
        return Messages.english().render(message);
    }

    private static final WorkSchedule WEEKLY_3X1 = new WorkSchedule(LocalDate.of(2027, 1, 3), 3, 1);
    private static final CalendarExportRequest JANUARY = CalendarExportRequest.forMonth(YearMonth.of(2027, 1), WEEKLY_3X1, Horizons.EVERYTHING);

    @TempDir
    Path folder;

    private final AtomicReference<Optional<CalendarExportRequest>> current = new AtomicReference<>(Optional.of(JANUARY));
    private final ScriptedExportDialogs dialogs = new ScriptedExportDialogs();
    private final ManualExecutor executor = new ManualExecutor();
    private final List<Export> exports = new ArrayList<>();
    private final List<String> successes = new ArrayList<>();
    private final List<String> failures = new ArrayList<>();
    private IOException nextFailure;
    private ExportFiles.CleanupFailure nextCleanupFailure;

    private record Export(CalendarExportRequest request, Path file, boolean replaceExisting, boolean onEdt) {
    }

    private PdfExportAction createAction() {
        return onEdt(() -> new PdfExportAction(current::get, dialogs, (request, file, replace) -> {
            exports.add(new Export(request, file, replace, SwingUtilities.isEventDispatchThread()));
            if (nextFailure != null) {
                IOException failure = nextFailure;
                nextFailure = null;
                throw failure;
            }
            ExportFiles.CleanupFailure cleanupFailure = nextCleanupFailure;
            nextCleanupFailure = null;
            return new ExportFiles.Publication(file, Optional.ofNullable(cleanupFailure));
        }, executor, completion -> successes.add(english(completion.status())), message -> failures.add(english(message))));
    }

    @Test
    @DisplayName("Enabled only with an active schedule; Ctrl+E, mnemonic and description are set")
    void enabledWithActiveSchedule() {
        PdfExportAction action = createAction();
        assertTrue(onEdt(action::isEnabled));
        current.set(Optional.empty());
        onEdt(action::refreshEnabled);
        assertAll(
                () -> assertFalse(onEdt(action::isEnabled)),
                () -> assertEquals("Export to PDF...", action.getValue(Action.NAME)),
                () -> assertEquals(KeyEvent.VK_E, action.getValue(Action.MNEMONIC_KEY)),
                () -> assertEquals(KeyStroke.getKeyStroke(KeyEvent.VK_E, InputEvent.CTRL_DOWN_MASK),
                        action.getValue(Action.ACCELERATOR_KEY)),
                () -> assertEquals(PdfExportAction.DESCRIPTION, action.getValue(Action.LONG_DESCRIPTION)));
    }

    @Test
    @DisplayName("Without an active schedule, running the action anyway opens no dialog and exports nothing")
    void checksEligibilityItself() {
        current.set(Optional.empty());
        PdfExportAction action = createAction();
        onEdt(() -> action.actionPerformed(new ActionEvent(this, ActionEvent.ACTION_PERFORMED, "")));
        assertAll(
                () -> assertEquals(List.of(), dialogs.suggestions()),
                () -> assertEquals(0, executor.pendingCount()),
                () -> assertFalse(onEdt(action::isEnabled)));
    }

    @Test
    @DisplayName("The save dialog suggests the period's file name; cancelling does nothing at all")
    void cancel() throws IOException {
        PdfExportAction action = createAction();
        dialogs.cancel();
        onEdt(action::start);
        assertAll(
                () -> assertEquals(List.of(Path.of("work-calendar-2027-01.pdf")), dialogs.suggestions()),
                () -> assertEquals(0, executor.pendingCount()),
                () -> assertEquals(List.of(), successes),
                () -> assertEquals(List.of(), failures),
                () -> assertEquals(List.of(), dialogs.problems()),
                () -> assertFalse(onEdt(action::isBusy)),
                () -> assertTrue(onEdt(action::isEnabled)),
                () -> assertEquals(List.of(), filesInFolder()));
    }

    @Test
    @DisplayName("A chosen file is exported off the EDT, then success is reported and the action enabled again")
    void export() {
        PdfExportAction action = createAction();
        dialogs.choose(folder.resolve("january"));
        onEdt(action::start);
        assertAll(
                () -> assertTrue(onEdt(action::isBusy)),
                () -> assertFalse(onEdt(action::isEnabled), "no second export while one is queued"),
                () -> assertEquals(1, executor.pendingCount()));

        executor.runNext();
        waitOnEdtUntil(() -> !action.isBusy(), "the export finishes");
        assertAll(
                () -> assertEquals(List.of(new Export(JANUARY, folder.resolve("january.pdf"), false, false)), exports),
                () -> assertEquals(List.of("Exported January 2027 to " + folder.resolve("january.pdf") + "."),
                        onEdt(() -> List.copyOf(successes))),
                () -> assertEquals(List.of(), failures),
                () -> assertTrue(onEdt(action::isEnabled)));
    }

    @Test
    @DisplayName("Repeated commands, while the dialog is open or the export queued, start nothing else")
    void oneExportAtATime() {
        PdfExportAction action = createAction();
        AtomicBoolean reentered = new AtomicBoolean();
        dialogs.choose(folder.resolve("january.pdf")).whileChoosing(() -> {
            if (reentered.compareAndSet(false, true)) {
                action.actionPerformed(new ActionEvent(this, ActionEvent.ACTION_PERFORMED, ""));
            }
        });
        onEdt(action::start);
        onEdt(action::start);
        onEdt(() -> action.actionPerformed(new ActionEvent(this, ActionEvent.ACTION_PERFORMED, "")));
        assertAll(
                () -> assertTrue(reentered.get()),
                () -> assertEquals(1, dialogs.suggestions().size(), "one dialog"),
                () -> assertEquals(1, executor.pendingCount(), "one export"));
        executor.runAll();
        waitOnEdtUntil(() -> !action.isBusy(), "the export finishes");
        assertEquals(1, exports.size());
    }

    @Test
    @DisplayName("The request is captured before the dialog: what changes while it is open is not exported")
    void capturedBeforeDialog() {
        PdfExportAction action = createAction();
        CalendarExportRequest otherSchedule = CalendarExportRequest.forYear(Year.of(2028),
                new WorkSchedule(LocalDate.of(2027, 1, 3), 2, 2), Horizons.EVERYTHING);
        dialogs.choose(folder.resolve("january.pdf")).whileChoosing(() -> current.set(Optional.of(otherSchedule)));
        onEdt(action::start);
        executor.runNext();
        waitOnEdtUntil(() -> !action.isBusy(), "the export finishes");
        assertEquals(JANUARY, exports.getFirst().request());
    }

    @Test
    @DisplayName("A Reset while exporting lets the export finish, then leaves the action disabled")
    void resetDuringExport() {
        PdfExportAction action = createAction();
        dialogs.choose(folder.resolve("january.pdf"));
        onEdt(action::start);
        current.set(Optional.empty());
        onEdt(action::refreshEnabled);
        executor.runNext();
        waitOnEdtUntil(() -> !action.isBusy(), "the export finishes");
        assertAll(
                () -> assertEquals(JANUARY, exports.getFirst().request()),
                () -> assertEquals(1, onEdt(() -> successes.size())),
                () -> assertFalse(onEdt(action::isEnabled), "eligibility follows the current schedule"));
    }

    @Test
    @DisplayName("Another extension is explained and the dialog opens again with that name")
    void otherExtension() {
        PdfExportAction action = createAction();
        dialogs.choose(folder.resolve("notes.txt")).choose(folder.resolve("notes"));
        onEdt(action::start);
        assertAll(
                () -> assertEquals(1, dialogs.problems().size()),
                () -> assertTrue(dialogs.problems().getFirst().contains("\"notes.txt\" is not a PDF file name"),
                        dialogs.problems().getFirst()),
                () -> assertEquals(List.of(Path.of("work-calendar-2027-01.pdf"), folder.resolve("notes.txt")),
                        dialogs.suggestions()));
        executor.runNext();
        waitOnEdtUntil(() -> !action.isBusy(), "the export finishes");
        assertEquals(folder.resolve("notes.pdf"), exports.getFirst().file());
    }

    @Test
    @DisplayName("An existing file is replaced only once confirmed, by its full name with the extension")
    void existingFileConfirmation() throws IOException {
        Path existing = Files.writeString(folder.resolve("january.pdf"), "old", StandardCharsets.US_ASCII);
        PdfExportAction action = createAction();
        // Refused: the dialog opens again on the same file; then cancelled.
        dialogs.choose(folder.resolve("january")).answerReplace(false).cancel();
        onEdt(action::start);
        assertAll(
                () -> assertEquals(List.of(existing), dialogs.confirmations()),
                () -> assertEquals(existing, dialogs.suggestions().get(1)),
                () -> assertEquals(0, executor.pendingCount()),
                () -> assertArrayEquals("old".getBytes(StandardCharsets.US_ASCII), Files.readAllBytes(existing)));

        dialogs.choose(existing).answerReplace(true);
        onEdt(action::start);
        executor.runNext();
        waitOnEdtUntil(() -> !action.isBusy(), "the export finishes");
        assertEquals(new Export(JANUARY, existing, true, false), exports.getFirst());
    }

    @Test
    @DisplayName("A missing folder or a folder chosen as the file is explained, and the dialog opens again")
    void unusableDestinations() throws IOException {
        Path directory = Files.createDirectory(folder.resolve("archive.pdf"));
        PdfExportAction action = createAction();
        dialogs.choose(folder.resolve("missing").resolve("january.pdf")).choose(directory).cancel();
        onEdt(action::start);
        assertAll(
                () -> assertEquals(2, dialogs.problems().size()),
                () -> assertTrue(dialogs.problems().get(0).contains("does not exist"), dialogs.problems().get(0)),
                () -> assertTrue(dialogs.problems().get(1).contains("is a folder"), dialogs.problems().get(1)),
                () -> assertEquals(3, dialogs.suggestions().size()),
                () -> assertEquals(0, executor.pendingCount()),
                () -> assertFalse(Files.exists(folder.resolve("missing"))));
    }

    @Test
    @DisplayName("A failed export is reported, never as success, and a retry succeeds")
    void failureThenRetry() {
        PdfExportAction action = createAction();
        nextFailure = new AccessDeniedException(folder.resolve("january.pdf").toString());
        dialogs.choose(folder.resolve("january.pdf"));
        onEdt(action::start);
        executor.runNext();
        waitOnEdtUntil(() -> !action.isBusy(), "the export fails");
        assertAll(
                () -> assertEquals(List.of("Could not export January 2027 (permission denied: "
                        + folder.resolve("january.pdf") + "). No document was saved."), onEdt(() -> List.copyOf(failures))),
                () -> assertEquals(List.of(), successes),
                () -> assertTrue(onEdt(action::isEnabled)));

        dialogs.choose(folder.resolve("january.pdf"));
        onEdt(action::start);
        executor.runNext();
        waitOnEdtUntil(() -> !action.isBusy(), "the retry finishes");
        assertEquals(1, onEdt(() -> successes.size()));
    }

    @Test
    @DisplayName("A temporary file left behind after publication is a success with a warning, never a failure")
    void cleanupFailureAfterPublication() {
        PdfExportAction action = createAction();
        Path leftover = folder.resolve(".january.pdf.123.tmp");
        nextCleanupFailure = new ExportFiles.CleanupFailure(leftover, new AccessDeniedException(leftover.toString()));
        dialogs.choose(folder.resolve("january.pdf"));
        onEdt(action::start);
        executor.runNext();
        waitOnEdtUntil(() -> !action.isBusy(), "the export finishes");
        assertAll(
                () -> assertEquals(List.of("Exported January 2027 to " + folder.resolve("january.pdf") + ". Its temporary file "
                        + leftover + " could not be removed (permission denied); you can delete it."),
                        onEdt(() -> List.copyOf(successes))),
                () -> assertEquals(List.of(), failures),
                () -> assertFalse(onEdt(() -> String.join("", successes)).contains("No document was saved")),
                () -> assertTrue(onEdt(action::isEnabled)));
    }

    @Test
    @DisplayName("A file system that cannot publish a new file safely is a failure: nothing was saved")
    void unsupportedPublication() {
        PdfExportAction action = createAction();
        nextFailure = new FileSystemException(folder.resolve("january.pdf").toString(), null,
                "this folder's file system cannot create the file safely, Operation not permitted");
        dialogs.choose(folder.resolve("january.pdf"));
        onEdt(action::start);
        executor.runNext();
        waitOnEdtUntil(() -> !action.isBusy(), "the export fails");
        assertAll(
                () -> assertEquals(List.of("Could not export January 2027 (this folder's file system cannot create "
                        + "the file safely, Operation not permitted: " + folder.resolve("january.pdf")
                        + "). No document was saved."), onEdt(() -> List.copyOf(failures))),
                () -> assertEquals(List.of(), successes));
    }

    @Test
    @DisplayName("An unexpected error is reported briefly, without its details in the window")
    void unexpectedError() {
        PdfExportAction action = onEdt(() -> new PdfExportAction(current::get, dialogs, (request, file, replace) -> {
            throw new IllegalStateException("layout bug");
        }, executor, completion -> successes.add(english(completion.status())), message -> failures.add(english(message))));
        dialogs.choose(folder.resolve("january.pdf"));
        onEdt(action::start);
        executor.runNext();
        waitOnEdtUntil(() -> !action.isBusy(), "the export fails");
        assertAll(
                () -> assertEquals(List.of("Could not export January 2027 (unexpected error). No document was saved."),
                        onEdt(() -> List.copyOf(failures))),
                () -> assertTrue(onEdt(action::isEnabled)));
    }

    @Test
    @DisplayName("With a real executor, the document is written on its thread, never on the EDT")
    void neverOnEdt() {
        ExecutorService realExecutor = Executors.newSingleThreadExecutor();
        try {
            List<Boolean> onEventThread = new ArrayList<>();
            PdfExportAction action = onEdt(() -> new PdfExportAction(current::get, dialogs,
                    (request, file, replace) -> {
                        onEventThread.add(SwingUtilities.isEventDispatchThread());
                        return new ExportFiles.Publication(file, Optional.empty());
                    },
                    realExecutor, completion -> successes.add(english(completion.status())), message -> failures.add(english(message))));
            dialogs.choose(folder.resolve("january.pdf"));
            onEdt(action::start);
            waitOnEdtUntil(() -> !action.isBusy(), "the export finishes");
            assertEquals(List.of(false), onEventThread);
        } finally {
            realExecutor.shutdownNow();
        }
    }

    private List<Path> filesInFolder() throws IOException {
        try (var files = Files.list(folder)) {
            return files.toList();
        }
    }
}
