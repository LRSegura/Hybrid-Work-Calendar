package com.github.lrsegura.hybridworkcalendar.ui;

import java.awt.GraphicsEnvironment;
import java.awt.Toolkit;
import java.awt.event.ActionEvent;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.io.IOException;
import java.lang.System.Logger;
import java.lang.System.Logger.Level;
import java.nio.file.AccessDeniedException;
import java.nio.file.FileSystemException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executor;
import java.util.function.Consumer;
import java.util.function.Supplier;
import javax.swing.AbstractAction;
import javax.swing.KeyStroke;
import javax.swing.SwingWorker;

import com.github.lrsegura.hybridworkcalendar.config.ApplicationConfigStore;
import com.github.lrsegura.hybridworkcalendar.export.CalendarExportRequest;
import com.github.lrsegura.hybridworkcalendar.export.ExportFiles;

/**
 * File → Export to PDF...: saves the month or year being viewed, with the active schedule, as a
 * PDF document (RF-13).
 *
 * <p>The action is enabled only while a schedule is active and no export is under way; it checks
 * both again when it runs, whatever started it. It captures the {@link CalendarExportRequest} on
 * the Event Dispatch Thread before the save dialog opens, so what happens while the dialog is open
 * or the document is being written (navigation, pending edits, Generate, Reset, a theme change)
 * does not change the document. The dialogs run on the Event Dispatch Thread; the document is
 * created and written on the file executor, the one the configuration uses, whose thread finishes
 * a queued export before the application exits. The outcome is reported on the Event Dispatch
 * Thread. Exporting reads and writes no configuration and changes no state of the window.
 */
final class PdfExportAction extends AbstractAction {

    static final String NAME_TEXT = "Export to PDF...";
    static final String DESCRIPTION = "Save the month or year shown, with the active cycle, as a PDF document";

    private static final Logger LOGGER = System.getLogger(PdfExportAction.class.getName());

    private final Supplier<Optional<CalendarExportRequest>> requests;
    private final Dialogs dialogs;
    private final Exporter exporter;
    private final Executor executor;
    private final Consumer<String> onSuccess;
    private final Consumer<String> onFailure;

    /** True from the moment the action runs until its dialog is closed or its document written. */
    private boolean busy;

    /**
     * The dialogs of an export, on the Event Dispatch Thread. Tests answer them without windows.
     */
    interface Dialogs {

        /**
         * Asks where to save the document.
         *
         * @param suggested a file name, or a file in the folder last used
         * @return the chosen file, or null if the user cancelled
         */
        Path chooseDestination(Path suggested);

        /** Asks whether to replace an existing file; false keeps it. */
        boolean confirmReplace(Path file);

        /** Explains why a chosen file cannot be used; the user then chooses again. */
        void showProblem(String message);
    }

    /**
     * Creates a document and writes it; it runs on the file executor. It returns once the document
     * is published, and throws if nothing was published.
     */
    @FunctionalInterface
    interface Exporter {

        ExportFiles.Publication export(CalendarExportRequest request, Path destination, boolean replaceExisting)
                throws IOException;
    }

    /**
     * Creates the action, disabled until {@link #refreshEnabled()} finds an active schedule.
     *
     * @param requests  what to export now: the period shown and the active schedule, or empty
     *                  without an active schedule
     * @param executor  runs file operations one at a time, off the Event Dispatch Thread
     * @param onSuccess receives a sentence that tells which document was saved where, and, if
     *                  its temporary file could not be removed, which file the user can delete
     * @param onFailure receives a sentence that tells why no document was saved
     */
    PdfExportAction(Supplier<Optional<CalendarExportRequest>> requests, Dialogs dialogs, Exporter exporter,
            Executor executor, Consumer<String> onSuccess, Consumer<String> onFailure) {
        super(NAME_TEXT);
        this.requests = Objects.requireNonNull(requests, "Request source must not be null.");
        this.dialogs = Objects.requireNonNull(dialogs, "Dialogs must not be null.");
        this.exporter = Objects.requireNonNull(exporter, "Exporter must not be null.");
        this.executor = Objects.requireNonNull(executor, "Executor must not be null.");
        this.onSuccess = Objects.requireNonNull(onSuccess, "Success handler must not be null.");
        this.onFailure = Objects.requireNonNull(onFailure, "Failure handler must not be null.");
        putValue(MNEMONIC_KEY, KeyEvent.VK_E);
        putValue(ACCELERATOR_KEY, KeyStroke.getKeyStroke(KeyEvent.VK_E, menuShortcutModifier()));
        putValue(LONG_DESCRIPTION, DESCRIPTION);
        refreshEnabled();
    }

    /**
     * Enables the action when a schedule is active and no export is under way. It is called when
     * the active schedule changes and when an export ends.
     */
    void refreshEnabled() {
        setEnabled(!busy && requests.get().isPresent());
    }

    boolean isBusy() {
        return busy;
    }

    @Override
    public void actionPerformed(ActionEvent event) {
        start();
    }

    /** Captures the request, asks for the destination and queues the export. */
    void start() {
        if (busy) {
            return;
        }
        Optional<CalendarExportRequest> captured = requests.get();
        if (captured.isEmpty()) {
            // A stale menu item or shortcut: nothing to export without an active schedule.
            refreshEnabled();
            return;
        }
        CalendarExportRequest request = captured.get();
        setBusy(true);
        boolean queued = false;
        try {
            Destination destination = chooseDestination(request);
            if (destination != null) {
                queue(request, destination);
                queued = true;
            }
        } finally {
            if (!queued) {
                setBusy(false);
            }
        }
    }

    /**
     * Asks for a file until the user cancels or chooses one that can be written: a PDF file name,
     * not a folder, in an existing folder, and either new or confirmed to be replaced.
     *
     * @return the file and whether it replaces an existing one, or null if the user cancelled
     */
    private Destination chooseDestination(CalendarExportRequest request) {
        Path suggested = Path.of(request.getDefaultFileName());
        while (true) {
            Path chosen = dialogs.chooseDestination(suggested);
            if (chosen == null) {
                return null;
            }
            suggested = chosen;
            Path file;
            try {
                file = ExportFiles.withPdfExtension(chosen).toAbsolutePath();
            } catch (IllegalArgumentException exception) {
                // Also an InvalidPathException, for a name the file system does not accept.
                dialogs.showProblem(exception.getMessage());
                continue;
            }
            suggested = file;
            Path folder = file.getParent();
            if (folder == null || !Files.isDirectory(folder)) {
                dialogs.showProblem("The folder " + folder + " does not exist. Choose an existing folder.");
                continue;
            }
            if (Files.isDirectory(file)) {
                dialogs.showProblem(file + " is a folder. Choose a file name for the PDF document.");
                continue;
            }
            if (Files.exists(file, LinkOption.NOFOLLOW_LINKS)) {
                if (dialogs.confirmReplace(file)) {
                    return new Destination(file, true);
                }
                continue;
            }
            return new Destination(file, false);
        }
    }

    private void queue(CalendarExportRequest request, Destination destination) {
        SwingWorker<ExportFiles.Publication, Void> worker = new SwingWorker<>() {
            @Override
            protected ExportFiles.Publication doInBackground() throws IOException {
                return exporter.export(request, destination.file(), destination.replaceExisting());
            }

            @Override
            protected void done() {
                setBusy(false);
                ExportFiles.Publication publication;
                try {
                    publication = get();
                } catch (InterruptedException exception) {
                    Thread.currentThread().interrupt();
                    return;
                } catch (ExecutionException exception) {
                    onFailure.accept(failureMessage(request, exception.getCause()));
                    return;
                }
                onSuccess.accept(successMessage(request, destination.file(), publication));
            }
        };
        executor.execute(worker);
    }

    /**
     * The document is saved whatever happened to its temporary file, so the export is reported as
     * a success; a temporary file left behind is mentioned so that the user can delete it.
     */
    private static String successMessage(CalendarExportRequest request, Path file,
            ExportFiles.Publication publication) {
        String exported = "Exported " + request.getPeriodTitle() + " to " + file + ".";
        if (publication.cleanupFailure().isEmpty()) {
            return exported;
        }
        ExportFiles.CleanupFailure leftover = publication.cleanupFailure().get();
        return exported + " Its temporary file " + leftover.temporaryFile() + " could not be removed ("
                + cleanupReason(leftover.cause()) + "); you can delete it.";
    }

    /** Why a file could not be removed, without repeating its name, which the message gives. */
    private static String cleanupReason(IOException cause) {
        if (cause instanceof AccessDeniedException) {
            return "permission denied";
        }
        if (cause instanceof FileSystemException fileSystem && fileSystem.getReason() != null) {
            return fileSystem.getReason();
        }
        return ApplicationConfigStore.describe(cause);
    }

    private static String failureMessage(CalendarExportRequest request, Throwable cause) {
        String reason;
        if (cause instanceof IOException ioException) {
            reason = ApplicationConfigStore.describe(ioException);
        } else {
            // Not an expected file problem: the details go to the log, not to the window.
            LOGGER.log(Level.ERROR, "The PDF document of " + request.getPeriodTitle() + " could not be created.", cause);
            reason = "unexpected error";
        }
        return "Could not export " + request.getPeriodTitle() + " (" + reason + "). No document was saved.";
    }

    private void setBusy(boolean busy) {
        this.busy = busy;
        refreshEnabled();
    }

    /**
     * Ctrl on Linux and Windows, Command on macOS. Headless, where the toolkit cannot tell, Ctrl.
     */
    private static int menuShortcutModifier() {
        return GraphicsEnvironment.isHeadless() ? InputEvent.CTRL_DOWN_MASK
                : Toolkit.getDefaultToolkit().getMenuShortcutKeyMaskEx();
    }

    /** A file that can be written, and whether the user agreed to replace it. */
    private record Destination(Path file, boolean replaceExisting) {
    }
}
