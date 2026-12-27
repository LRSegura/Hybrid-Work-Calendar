package com.github.lrsegura.hybridworkcalendar.ui;

import java.io.IOException;
import java.lang.System.Logger;
import java.lang.System.Logger.Level;
import java.nio.file.Path;
import java.util.Objects;

/**
 * Shows an exported file in its folder, with the file selected (RF-23): the way Java has for it,
 * or else, only where Java has none, the file manager of a Linux desktop. A way that was possible
 * and failed is not followed by the other one, which could open a second window.
 */
final class FileRevealer {

    private static final Logger LOGGER = System.getLogger(FileRevealer.class.getName());

    private final NativeWay nativeWay;
    private final LinuxFileManager fileManager;

    FileRevealer(NativeWay nativeWay, LinuxFileManager fileManager) {
        this.nativeWay = Objects.requireNonNull(nativeWay, "Native way must not be null.");
        this.fileManager = Objects.requireNonNull(fileManager, "File manager must not be null.");
    }

    /** What {@link java.awt.Desktop} offers for it, replaced in tests. */
    interface NativeWay {

        boolean isSupported();

        /** @throws UnsupportedOperationException if it was announced only: nothing was started */
        void show(Path file) throws IOException;
    }

    boolean isPossible() {
        return nativeWay.isSupported() || fileManager.isAvailable();
    }

    /**
     * Asks for the file to be shown, once. It may block.
     *
     * @throws UnsupportedOperationException if no way exists after all: nothing was started
     */
    void show(Path file) throws IOException {
        if (nativeWay.isSupported()) {
            try {
                nativeWay.show(file);
                return;
            } catch (UnsupportedOperationException exception) {
                LOGGER.log(Level.DEBUG, "Java announced that it can show a file in its folder, but it cannot.", exception);
            }
        }
        fileManager.show(file);
    }
}
