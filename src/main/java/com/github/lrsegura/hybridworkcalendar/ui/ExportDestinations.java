package com.github.lrsegura.hybridworkcalendar.ui;

import com.github.lrsegura.hybridworkcalendar.config.ApplicationConfigStore;
import com.github.lrsegura.hybridworkcalendar.export.ExportFiles;

import java.awt.GraphicsEnvironment;
import java.awt.Toolkit;
import java.awt.event.InputEvent;
import java.io.IOException;
import java.nio.file.AccessDeniedException;
import java.nio.file.FileSystemException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.function.UnaryOperator;

/**
 * What the PDF and iCalendar exports share on the Event Dispatch Thread: the save dialog loop with
 * its file name checks, the note about a temporary file left behind, and the menu shortcut key.
 */
final class ExportDestinations {

    private ExportDestinations() {
    }

    /** A file that can be written, and whether the user agreed to replace it. */
    record Destination(Path file, boolean replaceExisting) {
    }

    /**
     * Asks for a file until the user cancels or chooses one that can be written: a name of the
     * format, not a folder, in an existing folder, and either new or confirmed to be replaced. A
     * refused replacement asks again.
     *
     * @param suggested     the suggested file name
     * @param withExtension gives the chosen file the format's extension, or throws an
     *                      {@link IllegalArgumentException} with a message for the user
     * @param document      what the file holds, in a sentence: {@code PDF document}
     * @return the file and whether it replaces an existing one, or null if the user cancelled
     */
    static Destination choose(ExportFileDialogs dialogs, Path suggested, UnaryOperator<Path> withExtension,
            String document) {
        Path next = suggested;
        while (true) {
            Path chosen = dialogs.chooseDestination(next);
            if (chosen == null) {
                return null;
            }
            next = chosen;
            Path file;
            try {
                file = withExtension.apply(chosen).toAbsolutePath();
            } catch (IllegalArgumentException exception) {
                // Also an InvalidPathException, for a name the file system does not accept.
                dialogs.showProblem(exception.getMessage());
                continue;
            }
            next = file;
            Path folder = file.getParent();
            if (folder == null || !Files.isDirectory(folder)) {
                dialogs.showProblem("The folder " + folder + " does not exist. Choose an existing folder.");
                continue;
            }
            if (Files.isDirectory(file)) {
                dialogs.showProblem(file + " is a folder. Choose a file name for the " + document + ".");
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

    /**
     * The file is saved whatever happened to its temporary file, so the export is reported as a
     * success; a temporary file left behind is mentioned so that the user can delete it.
     *
     * @return a sentence to add to the success message, with its leading space, or an empty string
     */
    static String cleanupNote(ExportFiles.Publication publication) {
        if (publication.cleanupFailure().isEmpty()) {
            return "";
        }
        ExportFiles.CleanupFailure leftover = publication.cleanupFailure().get();
        return " Its temporary file " + leftover.temporaryFile() + " could not be removed ("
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

    /** Ctrl on Linux and Windows, Command on macOS. Headless, where the toolkit cannot tell, Ctrl. */
    static int menuShortcutModifier() {
        return GraphicsEnvironment.isHeadless() ? InputEvent.CTRL_DOWN_MASK
                : Toolkit.getDefaultToolkit().getMenuShortcutKeyMaskEx();
    }
}
