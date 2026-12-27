package com.github.lrsegura.hybridworkcalendar.imports;

import java.io.IOException;
import java.io.InterruptedIOException;
import java.util.function.BooleanSupplier;

import com.github.lrsegura.hybridworkcalendar.i18n.LocalizedIOException;
import com.github.lrsegura.hybridworkcalendar.i18n.LocalizedMessage;

/**
 * Bounds the work of one analysis, whatever its calendar asks for, and notices that the user no
 * longer waits for it. A step is about one date considered.
 */
final class WorkBudget {

    private static final int CHECK_INTERVAL = 4096;

    private final BooleanSupplier cancelled;
    private long left;
    private long untilCheck;

    WorkBudget(long steps, BooleanSupplier cancelled) {
        this.left = steps;
        this.cancelled = cancelled;
    }

    /**
     * Counts some steps.
     *
     * @throws InterruptedIOException if the analysis was cancelled
     * @throws LocalizedIOException   if there are too many steps
     */
    void spend(long steps) throws IOException {
        left -= steps;
        untilCheck -= steps;
        if (left < 0) {
            throw new LocalizedIOException(LocalizedMessage.of("import.problem.tooMuchWork"));
        }
        if (untilCheck <= 0) {
            untilCheck = CHECK_INTERVAL;
            checkCancelled();
        }
    }

    void checkCancelled() throws InterruptedIOException {
        if (cancelled.getAsBoolean()) {
            throw new InterruptedIOException("The import was cancelled.");
        }
    }
}
