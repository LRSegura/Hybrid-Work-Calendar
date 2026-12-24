package com.github.lrsegura.hybridworkcalendar.ui;

import java.awt.event.ActionEvent;
import java.awt.event.KeyEvent;
import java.io.IOException;
import java.lang.System.Logger;
import java.lang.System.Logger.Level;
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
 * <p>The action is enabled only while a schedule is active and no export of either format is under
 * way (the {@link ExportGuard} it shares with the iCalendar export); it checks both again when it
 * runs, whatever started it. It captures the {@link CalendarExportRequest} on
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

    /** Held from the moment the action runs until its dialog is closed or its document written. */
    private final ExportGuard guard;

    /**
     * The dialogs of a PDF export, on the Event Dispatch Thread: the file dialogs every export
     * uses. Tests answer them without windows.
     */
    interface Dialogs extends ExportFileDialogs {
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
     * Creates the action with an export guard of its own, as when it is the only export.
     *
     * @see #PdfExportAction(Supplier, Dialogs, Exporter, Executor, ExportGuard, Consumer, Consumer)
     */
    PdfExportAction(Supplier<Optional<CalendarExportRequest>> requests, Dialogs dialogs, Exporter exporter,
            Executor executor, Consumer<String> onSuccess, Consumer<String> onFailure) {
        this(requests, dialogs, exporter, executor, new ExportGuard(), onSuccess, onFailure);
    }

    /**
     * Creates the action, disabled until {@link #refreshEnabled()} finds an active schedule.
     *
     * @param requests  what to export now: the period shown and the active schedule, or empty
     *                  without an active schedule
     * @param executor  runs file operations one at a time, off the Event Dispatch Thread
     * @param guard     the export under way, shared with the other export actions
     * @param onSuccess receives a sentence that tells which document was saved where, and, if
     *                  its temporary file could not be removed, which file the user can delete
     * @param onFailure receives a sentence that tells why no document was saved
     */
    PdfExportAction(Supplier<Optional<CalendarExportRequest>> requests, Dialogs dialogs, Exporter exporter,
            Executor executor, ExportGuard guard, Consumer<String> onSuccess, Consumer<String> onFailure) {
        super(NAME_TEXT);
        this.requests = Objects.requireNonNull(requests, "Request source must not be null.");
        this.dialogs = Objects.requireNonNull(dialogs, "Dialogs must not be null.");
        this.exporter = Objects.requireNonNull(exporter, "Exporter must not be null.");
        this.executor = Objects.requireNonNull(executor, "Executor must not be null.");
        this.onSuccess = Objects.requireNonNull(onSuccess, "Success handler must not be null.");
        this.onFailure = Objects.requireNonNull(onFailure, "Failure handler must not be null.");
        this.guard = Objects.requireNonNull(guard, "Export guard must not be null.");
        putValue(MNEMONIC_KEY, KeyEvent.VK_E);
        putValue(ACCELERATOR_KEY, KeyStroke.getKeyStroke(KeyEvent.VK_E, ExportDestinations.menuShortcutModifier()));
        putValue(LONG_DESCRIPTION, DESCRIPTION);
        guard.addListener(this::refreshEnabled);
        refreshEnabled();
    }

    /**
     * Enables the action when a schedule is active and no export is under way. It is called when
     * the active schedule changes and when an export of either format starts or ends.
     */
    void refreshEnabled() {
        setEnabled(!guard.isBusy() && requests.get().isPresent());
    }

    /** True while an export of either format is under way. */
    boolean isBusy() {
        return guard.isBusy();
    }

    @Override
    public void actionPerformed(ActionEvent event) {
        start();
    }

    /** Captures the request, asks for the destination and queues the export. */
    void start() {
        if (guard.isBusy()) {
            return;
        }
        Optional<CalendarExportRequest> captured = requests.get();
        if (captured.isEmpty()) {
            // A stale menu item or shortcut: nothing to export without an active schedule.
            refreshEnabled();
            return;
        }
        CalendarExportRequest request = captured.get();
        if (!guard.acquire()) {
            return;
        }
        boolean queued = false;
        try {
            ExportDestinations.Destination destination = ExportDestinations.choose(dialogs,
                    Path.of(request.getDefaultFileName()), ExportFiles::withPdfExtension, "PDF document");
            if (destination != null) {
                queue(request, destination);
                queued = true;
            }
        } finally {
            if (!queued) {
                guard.release();
            }
        }
    }

    private void queue(CalendarExportRequest request, ExportDestinations.Destination destination) {
        SwingWorker<ExportFiles.Publication, Void> worker = new SwingWorker<>() {
            @Override
            protected ExportFiles.Publication doInBackground() throws IOException {
                return exporter.export(request, destination.file(), destination.replaceExisting());
            }

            @Override
            protected void done() {
                guard.release();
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
        return "Exported " + request.getPeriodTitle() + " to " + file + "." + ExportDestinations.cleanupNote(publication);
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

}
