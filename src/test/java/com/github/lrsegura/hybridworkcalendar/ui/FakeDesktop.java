package com.github.lrsegura.hybridworkcalendar.ui;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import javax.swing.SwingUtilities;

/** A desktop that only records what it is asked: nothing is ever started. */
final class FakeDesktop implements DesktopService {

    boolean canOpen = true;
    boolean canReveal = true;
    /** Thrown by the next request instead of taking it: an IOException, RuntimeException or Error. */
    Throwable failure;
    /** What the system took, such as {@code open /folder/file.pdf}. */
    final List<String> requests = new ArrayList<>();
    /** Every call that ran on the EDT, where none belongs. */
    final List<String> onEdt = new ArrayList<>();

    @Override
    public boolean canOpen() {
        checkThread("canOpen");
        return canOpen;
    }

    @Override
    public boolean canReveal() {
        checkThread("canReveal");
        return canReveal;
    }

    @Override
    public void open(Path file) throws IOException {
        take("open", file);
    }

    @Override
    public void reveal(Path file) throws IOException {
        take("reveal", file);
    }

    private void take(String request, Path file) throws IOException {
        checkThread(request);
        Throwable next = failure;
        failure = null;
        switch (next) {
            case null -> requests.add(request + " " + file);
            case IOException exception -> throw exception;
            case RuntimeException exception -> throw exception;
            case Error error -> throw error;
            default -> throw new AssertionError(next);
        }
    }

    private void checkThread(String call) {
        if (SwingUtilities.isEventDispatchThread()) {
            onEdt.add(call);
        }
    }
}
