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
import javax.swing.JMenuBar;
import javax.swing.JOptionPane;
import javax.swing.WindowConstants;

import com.formdev.flatlaf.util.UIScale;

import com.github.lrsegura.hybridworkcalendar.config.ScheduleConfigStore;
import com.github.lrsegura.hybridworkcalendar.ui.Appearance.ThemeChangeException;

/**
 * Main window of the application: the menu bar and, as content, {@link MainPanel}, which
 * coordinates the pending, active and persisted cycle.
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
        MainPanel content = new MainPanel(clock, configStore, ioExecutor);
        setContentPane(content);
        MainMenuBar menuBar = new MainMenuBar(theme -> changeTheme(theme, content));
        setJMenuBar(menuBar);
        setMinimumSize(fitToScreen(minimumSize(menuBar)));
        setSize(fitToScreen(UIScale.scale(INITIAL_SIZE)));
        setLocationRelativeTo(null);
    }

    /**
     * Changes the theme of the running application. The window keeps its size, position and
     * content; a failure is reported and leaves the previous theme active.
     */
    private void changeTheme(ApplicationTheme theme, MainPanel content) {
        try {
            Appearance.changeTheme(theme, content::refreshTheme);
        } catch (ThemeChangeException failure) {
            String outcome = failure.getRestored()
                    .map(restored -> "The " + restored.getDisplayName() + " theme is still active.")
                    .orElse("The previous theme could not be restored either, so the appearance may be "
                            + "inconsistent. Restart the application to restore it.");
            JOptionPane.showMessageDialog(this, failure.getMessage() + "\n" + outcome, TITLE,
                    JOptionPane.ERROR_MESSAGE);
        }
    }

    /**
     * Scaled minimum window size. The menu bar is added to the height, so that the content keeps
     * the room it had without a menu bar and the six calendar weeks still show their work mode.
     */
    static Dimension minimumSize(JMenuBar menuBar) {
        Dimension minimum = UIScale.scale(MINIMUM_SIZE);
        minimum.height += menuBar.getPreferredSize().height;
        return minimum;
    }

    /**
     * Keeps a scaled window size (FlatLaf scaling does nothing when Java already scales the whole
     * display) within the usable screen area, so a large scale factor on a small screen does not
     * produce a window larger than the screen.
     */
    private static Dimension fitToScreen(Dimension scaled) {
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
