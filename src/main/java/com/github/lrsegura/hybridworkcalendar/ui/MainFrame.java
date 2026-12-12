package com.github.lrsegura.hybridworkcalendar.ui;

import java.awt.Dimension;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.time.Clock;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import javax.swing.JFrame;
import javax.swing.WindowConstants;

import com.github.lrsegura.hybridworkcalendar.config.ScheduleConfigStore;

/**
 * Main window of the application. Its content, including the coordination of the pending, active
 * and persisted cycle, lives in {@link MainPanel}.
 */
public final class MainFrame extends JFrame {

    private static final String TITLE = "Hybrid Work Calendar";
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
        setMinimumSize(MINIMUM_SIZE);
        setSize(INITIAL_SIZE);
        setLocationRelativeTo(null);
    }
}
