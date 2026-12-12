package com.github.lrsegura.hybridworkcalendar.ui;

import java.lang.reflect.InvocationTargetException;
import java.time.Clock;
import java.time.Duration;
import java.util.concurrent.Executor;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

import javax.swing.SwingUtilities;

import com.github.lrsegura.hybridworkcalendar.config.ApplicationConfigStore;
import com.github.lrsegura.hybridworkcalendar.config.ConfigLoadResult;

/**
 * Runs test code on the Event Dispatch Thread, as Swing requires, and rethrows its failures.
 */
final class SwingTestSupport {

    private static final Duration WAIT_TIMEOUT = Duration.ofSeconds(10);

    private SwingTestSupport() {
    }

    /**
     * Opens the window content as the application does: the configuration is read first, on the
     * calling thread rather than the EDT, then the panel is created on the EDT with the result.
     */
    static MainPanel startPanel(Clock clock, ApplicationConfigStore store, Executor ioExecutor) {
        ConfigLoadResult loaded = store.load();
        return onEdt(() -> new MainPanel(clock, store, loaded, ioExecutor));
    }

    static <T> T onEdt(Supplier<T> action) {
        AtomicReference<T> result = new AtomicReference<>();
        onEdt(() -> result.set(action.get()));
        return result.get();
    }

    static void onEdt(Runnable action) {
        try {
            SwingUtilities.invokeAndWait(action);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted while waiting for the EDT.", exception);
        } catch (InvocationTargetException exception) {
            if (exception.getCause() instanceof RuntimeException runtimeException) {
                throw runtimeException;
            }
            if (exception.getCause() instanceof Error error) {
                throw error;
            }
            throw new IllegalStateException(exception.getCause());
        }
    }

    /** Waits, checking on the EDT, until the condition holds; fails after a generous timeout. */
    static void waitOnEdtUntil(BooleanSupplier condition, String description) {
        long deadline = System.nanoTime() + WAIT_TIMEOUT.toNanos();
        while (!onEdt(condition::getAsBoolean)) {
            if (System.nanoTime() > deadline) {
                throw new AssertionError("Timed out waiting until " + description);
            }
            try {
                Thread.sleep(5);
            } catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
                throw new IllegalStateException("Interrupted while waiting until " + description, exception);
            }
        }
    }
}
