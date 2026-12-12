package com.github.lrsegura.hybridworkcalendar.ui;

import java.util.ArrayDeque;
import java.util.Queue;
import java.util.concurrent.Executor;

/**
 * Queues tasks until the test runs them, on the test thread rather than the EDT, so that tests
 * decide when a file operation runs without depending on timing.
 */
final class ManualExecutor implements Executor {

    private final Queue<Runnable> tasks = new ArrayDeque<>();

    @Override
    public synchronized void execute(Runnable task) {
        tasks.add(task);
    }

    void runNext() {
        Runnable task;
        synchronized (this) {
            task = tasks.remove();
        }
        task.run();
    }

    void runAll() {
        while (pendingCount() > 0) {
            runNext();
        }
    }

    synchronized int pendingCount() {
        return tasks.size();
    }
}
