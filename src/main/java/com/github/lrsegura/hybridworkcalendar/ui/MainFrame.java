package com.github.lrsegura.hybridworkcalendar.ui;

import java.awt.Dimension;
import java.awt.GraphicsConfiguration;
import java.awt.GraphicsEnvironment;
import java.awt.Insets;
import java.awt.Rectangle;
import java.awt.Toolkit;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.time.Clock;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import javax.swing.JFrame;
import javax.swing.WindowConstants;

import com.formdev.flatlaf.util.UIScale;

import com.github.lrsegura.hybridworkcalendar.config.ScheduleConfigStore;

/**
 * Main window of the application. Its content, including the coordination of the pending, active
 * and persisted cycle, lives in {@link MainPanel}.
 */
public final class MainFrame extends JFrame {

    private static final String TITLE = "Hybrid Work Calendar";
    /** Sizes in unscaled pixels: they grow with the FlatLaf scale factor, like the content. */
    private static final Dimension INITIAL_SIZE = new Dimension(1000, 760);
    private static final Dimension MINIMUM_SIZE = new Dimension(720, 560);

    /** Creates the window with the system clock and {@code ~/.hybrid-work-calendar/config.properties}. */
    public MainFrame() {
        this(Clock.systemDefaultZone(), new ScheduleConfigStore(ScheduleConfigStore.defaultConfigFile()));
    }

    /**
     * Creates the window.
     *
     * @param clock       source of the current date
     * @param configStore where the applied cycle is saved
     */
    MainFrame(Clock clock, ScheduleConfigStore configStore) {
        super(TITLE);
        // A single thread runs every file operation in order. It is not a daemon thread, and it is
        // shut down when the window closes, so a save in progress completes before the JVM exits.
        ExecutorService ioExecutor = Executors.newSingleThreadExecutor(
                runnable -> new Thread(runnable, "configuration-io"));
        addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosed(WindowEvent event) {
                ioExecutor.shutdown();
            }
        });

        setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE);
        setContentPane(new MainPanel(clock, configStore, ioExecutor));
        setMinimumSize(fitToScreen(MINIMUM_SIZE));
        setSize(fitToScreen(INITIAL_SIZE));
        setLocationRelativeTo(null);
    }

    /**
     * Scales a window size with FlatLaf (which does nothing when Java already scales the whole
     * display) and keeps it within the usable screen area, so a large scale factor on a small
     * screen does not produce a window larger than the screen.
     */
    private static Dimension fitToScreen(Dimension size) {
        Dimension scaled = UIScale.scale(size);
        if (GraphicsEnvironment.isHeadless()) {
            return scaled;
        }
        GraphicsConfiguration configuration = GraphicsEnvironment.getLocalGraphicsEnvironment()
                .getDefaultScreenDevice().getDefaultConfiguration();
        Rectangle screen = configuration.getBounds();
        Insets reserved = Toolkit.getDefaultToolkit().getScreenInsets(configuration);
        int usableWidth = screen.width - reserved.left - reserved.right;
        int usableHeight = screen.height - reserved.top - reserved.bottom;
        return new Dimension(Math.min(scaled.width, usableWidth), Math.min(scaled.height, usableHeight));
    }
}
