package com.github.lrsegura.hybridworkcalendar.ui;

import java.io.IOException;
import java.lang.System.Logger;
import java.lang.System.Logger.Level;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Objects;

import com.github.lrsegura.hybridworkcalendar.i18n.FileProblems;
import com.github.lrsegura.hybridworkcalendar.i18n.LocalizedMessage;

/**
 * Hands an exported file, or its folder, to the operating system (RF-23), at the user's request
 * only. It never changes the file, and a failure says nothing about the export, which is complete.
 * A success only means that the system took the request.
 *
 * <p>Every call may block: they run in the background, never on the Event Dispatch Thread or the
 * file executor.
 */
final class ExportedFileLauncher {

    private static final Logger LOGGER = System.getLogger(ExportedFileLauncher.class.getName());

    private final DesktopService desktop;

    ExportedFileLauncher(DesktopService desktop) {
        this.desktop = Objects.requireNonNull(desktop, "Desktop service must not be null.");
    }

    /**
     * What came of a request.
     *
     * @param message     what to tell the user
     * @param failed      true if nothing was handed to the system
     * @param offerFolder true if the file is gone but its folder is there, so that it can be opened
     */
    record Outcome(LocalizedMessage message, boolean failed, boolean offerFolder) {

        private static Outcome done(String key) {
            return new Outcome(LocalizedMessage.of(key), false, false);
        }

        private static Outcome failure(String key, Object... arguments) {
            return new Outcome(LocalizedMessage.of(key, arguments), true, false);
        }
    }

    /** One request to the desktop. */
    @FunctionalInterface
    private interface Request {

        Outcome run() throws IOException;
    }

    /** Opens the file with the application associated with it, and nothing else in its place. */
    Outcome openFile(Path file) {
        return attempt("export.done.open.failed", () -> {
            if (!Files.isRegularFile(file)) {
                return missingFile(file);
            }
            if (!desktop.canOpen()) {
                return Outcome.failure("export.done.open.unsupported");
            }
            desktop.open(file);
            return Outcome.done("export.done.opened");
        });
    }

    /**
     * Shows the file in its folder. Where the system cannot, it opens the folder instead, once,
     * and says so; it does not when showing the file was possible but failed.
     */
    Outcome showInFolder(Path file) {
        return attempt("export.done.folder.failed", () -> {
            if (!Files.isRegularFile(file)) {
                return missingFile(file);
            }
            if (desktop.canReveal()) {
                try {
                    desktop.reveal(file);
                    return Outcome.done("export.done.revealed");
                } catch (UnsupportedOperationException exception) {
                    // Announced, but not available after all: nothing was started.
                    LOGGER.log(Level.DEBUG, "Showing a file in its folder is not supported.", exception);
                }
            }
            return openFolder(file);
        });
    }

    /** Opens the folder the file was saved in, whether the file is still there or not. */
    Outcome openFolder(Path file) {
        return attempt("export.done.folder.failed", () -> {
            Path folder = file.getParent();
            if (folder == null || !Files.isDirectory(folder)) {
                return Outcome.failure("export.done.folderMissing");
            }
            if (!desktop.canOpen()) {
                return Outcome.failure("export.done.folder.unsupported");
            }
            desktop.open(folder);
            return Outcome.done("export.done.folderOpened");
        });
    }

    private Outcome missingFile(Path file) {
        Path folder = file.getParent();
        boolean offerFolder = folder != null && Files.isDirectory(folder) && desktop.canOpen();
        return new Outcome(LocalizedMessage.of(offerFolder ? "export.done.fileMissing.offerFolder"
                : "export.done.fileMissing"), true, offerFolder);
    }

    /** Runs a request; every failure becomes an outcome, so that the confirmation can tell it. */
    private static Outcome attempt(String failureKey, Request request) {
        try {
            return request.run();
        } catch (IOException exception) {
            return Outcome.failure(failureKey, FileProblems.describe(exception));
        } catch (RuntimeException | LinkageError exception) {
            // A security manager's refusal, a file that went meanwhile, or a broken desktop library.
            LOGGER.log(Level.WARNING, "The desktop could not be asked to open an exported file or its folder.", exception);
            return Outcome.failure(failureKey, LocalizedMessage.of("export.unexpectedError"));
        }
    }
}
