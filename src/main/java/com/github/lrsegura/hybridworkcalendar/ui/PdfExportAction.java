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
import java.util.concurrent.RejectedExecutionException;
import java.util.function.Consumer;
import java.util.function.Supplier;
import javax.swing.AbstractAction;
import javax.swing.KeyStroke;
import javax.swing.SwingWorker;

import com.github.lrsegura.hybridworkcalendar.export.CalendarExportRequest;
import com.github.lrsegura.hybridworkcalendar.export.ExportFiles;
import com.github.lrsegura.hybridworkcalendar.i18n.FileProblems;
import com.github.lrsegura.hybridworkcalendar.i18n.LocalizedMessage;
import com.github.lrsegura.hybridworkcalendar.i18n.Messages;

/**
 * File → Export to PDF...: saves the month or year being viewed, with the active schedule, the
 * holidays and the vacation shown, as a PDF document (RF-13, RF-17).
 *
 * <p>The action is enabled only while the period shown has any of them and no export of either format is under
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

    /** In English, as the action starts; {@link #applyLanguage} shows it in another language. */
    static final String NAME_TEXT = "Export to PDF...";
    static final String DESCRIPTION = "Save the month or year shown, with the active cycle, as a PDF document";

    private static final Logger LOGGER = System.getLogger(PdfExportAction.class.getName());

    private String nothingText;
    private final Supplier<Optional<CalendarExportRequest>> requests;
    private final Dialogs dialogs;
    private final Exporter exporter;
    private final Executor executor;
    private final Consumer<ExportCompletion> onSuccess;
    private final Consumer<LocalizedMessage> onFailure;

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
            Executor executor, Consumer<ExportCompletion> onSuccess, Consumer<LocalizedMessage> onFailure) {
        this(requests, dialogs, exporter, executor, new ExportGuard(), onSuccess, onFailure);
    }

    /**
     * Creates the action, disabled until {@link #refreshEnabled()} finds something to export.
     *
     * @param requests  what to export now: the period shown and the active schedule, or empty
     *                  for a completely neutral calendar
     * @param executor  runs file operations one at a time, off the Event Dispatch Thread
     * @param guard     the export under way, shared with the other export actions
     * @param onSuccess receives, once and only after the document is published, where it was saved
     *                  and the message that tells it; it is shown in the language of the window
     *                  when it arrives. The next export can start already.
     * @param onFailure receives a message that tells why no document was saved
     */
    PdfExportAction(Supplier<Optional<CalendarExportRequest>> requests, Dialogs dialogs, Exporter exporter,
            Executor executor, ExportGuard guard, Consumer<ExportCompletion> onSuccess,
            Consumer<LocalizedMessage> onFailure) {
        super(NAME_TEXT);
        this.requests = Objects.requireNonNull(requests, "Request source must not be null.");
        this.dialogs = Objects.requireNonNull(dialogs, "Dialogs must not be null.");
        this.exporter = Objects.requireNonNull(exporter, "Exporter must not be null.");
        this.executor = Objects.requireNonNull(executor, "Executor must not be null.");
        this.onSuccess = Objects.requireNonNull(onSuccess, "Success handler must not be null.");
        this.onFailure = Objects.requireNonNull(onFailure, "Failure handler must not be null.");
        this.guard = Objects.requireNonNull(guard, "Export guard must not be null.");
        // The shortcut is the same in every language.
        putValue(ACCELERATOR_KEY, KeyStroke.getKeyStroke(KeyEvent.VK_E, ExportDestinations.menuShortcutModifier()));
        applyLanguage(Messages.english());
        guard.addListener(this::refreshEnabled);
        refreshEnabled();
    }

    /** Shows the name, mnemonic and description of the action in a language. */
    void applyLanguage(Messages messages) {
        putValue(NAME, messages.text("export.pdf.action"));
        putValue(MNEMONIC_KEY, (int) messages.mnemonic("export.pdf.action.mnemonic"));
        putValue(LONG_DESCRIPTION, messages.text("export.pdf.action.description"));
        nothingText = messages.text("export.pdf.nothing");
        refreshEnabled();
    }

    /**
     * Enables the action when there is something to export and no export is under way. It is called
     * when what the calendar shows changes and when an export of either format starts or ends.
     */
    void refreshEnabled() {
        boolean available = requests.get().isPresent();
        setEnabled(!guard.isBusy() && available);
        // The tooltip of its menu item, only to tell why there is nothing to export.
        putValue(SHORT_DESCRIPTION, available ? null : nothingText);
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
            // A stale menu item or shortcut: nothing to export now.
            refreshEnabled();
            return;
        }
        CalendarExportRequest request = captured.get();
        if (!guard.acquire()) {
            return;
        }
        boolean queued = false;
        try {
            dialogs.useLanguage(request.getMessages());
            ExportDestinations.Destination destination = ExportDestinations.choose(dialogs,
                    Path.of(request.getDefaultFileName()), ExportFiles::withPdfExtension, "export.pdf.document",
                    request.getMessages());
            if (destination != null) {
                queued = queue(request, destination);
            }
        } finally {
            if (!queued) {
                guard.release();
            }
        }
    }

    /** Queues the export; false, after reporting it, if the executor no longer accepts work. */
    private boolean queue(CalendarExportRequest request, ExportDestinations.Destination destination) {
        SwingWorker<ExportCompletion, Void> worker = new SwingWorker<>() {
            @Override
            protected ExportCompletion doInBackground() throws IOException {
                // The document is saved whatever happened to its temporary file, so the export is a
                // success; a temporary file left behind is mentioned so that the user can delete it.
                return ExportCompletion.of(exporter.export(request, destination.file(), destination.replaceExisting()),
                        file -> LocalizedMessage.of("export.pdf.success", request.getPeriodName(), file));
            }

            @Override
            protected void done() {
                guard.release();
                ExportCompletion completion;
                try {
                    completion = get();
                } catch (InterruptedException exception) {
                    Thread.currentThread().interrupt();
                    return;
                } catch (ExecutionException exception) {
                    onFailure.accept(failureMessage(request, exception.getCause()));
                    return;
                }
                onSuccess.accept(completion);
            }
        };
        try {
            executor.execute(worker);
        } catch (RejectedExecutionException closing) {
            // Only once the window is closing: nothing was written.
            onFailure.accept(LocalizedMessage.of("export.pdf.failure", request.getPeriodName(),
                    LocalizedMessage.of("export.closing")));
            return false;
        }
        return true;
    }

    private static LocalizedMessage failureMessage(CalendarExportRequest request, Throwable cause) {
        LocalizedMessage reason;
        if (cause instanceof IOException ioException) {
            reason = FileProblems.describe(ioException);
        } else {
            // Not an expected file problem: the details go to the log, not to the window.
            LOGGER.log(Level.ERROR, "The PDF document of " + Messages.english().render(request.getPeriodName())
                    + " could not be created.", cause);
            reason = LocalizedMessage.of("export.unexpectedError");
        }
        return LocalizedMessage.of("export.pdf.failure", request.getPeriodName(), reason);
    }

}
