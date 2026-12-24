package com.github.lrsegura.hybridworkcalendar.ui;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * The export in progress, shared by the PDF and iCalendar exports: at most one export at a time,
 * from the moment its first dialog opens until it is cancelled or its file is written. While it
 * is held, neither format opens a dialog or queues a file. Every change is told to the export
 * actions, which then enable or disable themselves; so is a change of the active schedule.
 *
 * <p>It is used on the Event Dispatch Thread only.
 */
final class ExportGuard {

    private final List<Runnable> listeners = new ArrayList<>();
    private boolean busy;

    /** True while an export of either format is under way. */
    boolean isBusy() {
        return busy;
    }

    /**
     * Starts an export.
     *
     * @return false, changing nothing, if another export is under way
     */
    boolean acquire() {
        if (busy) {
            return false;
        }
        busy = true;
        refresh();
        return true;
    }

    /** Ends the export under way: cancelled, refused, finished or failed. */
    void release() {
        busy = false;
        refresh();
    }

    /** Adds what to run when an export starts or ends, such as an action's enabled state. */
    void addListener(Runnable listener) {
        listeners.add(Objects.requireNonNull(listener, "Listener must not be null."));
    }

    /** Tells every listener to check its state again, for example after the active schedule changed. */
    void refresh() {
        for (Runnable listener : List.copyOf(listeners)) {
            listener.run();
        }
    }
}
