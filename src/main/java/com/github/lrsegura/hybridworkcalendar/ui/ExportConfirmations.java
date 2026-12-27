package com.github.lrsegura.hybridworkcalendar.ui;

import java.util.ArrayDeque;
import java.util.Objects;
import java.util.Queue;

import javax.swing.SwingUtilities;

/**
 * Shows the confirmation of each finished export (RF-23), one at a time and never over another
 * dialog: while one is open, such as About or the non-working days, it waits for it to close. The
 * status line tells the export at once in any case. Once the window is closed nothing is shown.
 *
 * <p>It is used on the Event Dispatch Thread only.
 */
final class ExportConfirmations {

    /** The window that shows the confirmations. Tests answer without one. */
    interface Host {

        /** Whether the window was closed, so that nothing can be shown any more. */
        boolean isClosed();

        /**
         * Whether a modal dialog of the window is open now.
         *
         * @param onceClosed runs after that dialog closes; not used if there is none
         */
        boolean isBusy(Runnable onceClosed);

        /** Shows a confirmation and returns once it is dismissed. */
        void show(ExportCompletion completion);
    }

    private final Host host;
    private final Queue<ExportCompletion> waiting = new ArrayDeque<>();
    private boolean showing;

    ExportConfirmations(Host host) {
        this.host = Objects.requireNonNull(host, "Host must not be null.");
    }

    /**
     * Confirms an export as soon as possible. It returns at once: the confirmation is a modal
     * dialog, and the end of an export is told in an event that other background work, such as a
     * configuration save, may share.
     */
    void add(ExportCompletion completion) {
        waiting.add(Objects.requireNonNull(completion, "Completion must not be null."));
        showLater();
    }

    private void showLater() {
        SwingUtilities.invokeLater(this::showWaiting);
    }

    private void showWaiting() {
        if (showing) {
            // Its modal dialog is open; the loop below goes on once it closes.
            return;
        }
        while (!waiting.isEmpty()) {
            if (host.isClosed()) {
                waiting.clear();
                return;
            }
            if (host.isBusy(this::showLater)) {
                return;
            }
            showing = true;
            try {
                host.show(waiting.remove());
            } finally {
                showing = false;
            }
        }
    }
}
