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
import java.util.Objects;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;

import javax.swing.JFrame;
import javax.swing.JMenuBar;
import javax.swing.JOptionPane;
import javax.swing.WindowConstants;

import com.formdev.flatlaf.util.UIScale;

import com.github.lrsegura.hybridworkcalendar.config.ApplicationConfigStore;
import com.github.lrsegura.hybridworkcalendar.config.ConfigLoadResult;
import com.github.lrsegura.hybridworkcalendar.export.ICalendarExporter;
import com.github.lrsegura.hybridworkcalendar.export.PdfCalendarExporter;
import com.github.lrsegura.hybridworkcalendar.info.ApplicationInfo;
import com.github.lrsegura.hybridworkcalendar.ui.Appearance.ThemeChangeException;

/**
 * Main window of the application: the application icon, the menu bar and, as content,
 * {@link MainPanel}, which coordinates the pending, active and persisted cycle and saves the chosen
 * theme. It connects the PDF and iCalendar exports of the File menu to the content, to the file
 * executor and to one shared {@link ExportGuard}, and Help → About to the {@link AboutDialog}.
 */
public final class MainFrame extends JFrame {

    private static final String TITLE = "Hybrid Work Calendar";
    /** Sizes in unscaled pixels: they grow with the FlatLaf scale factor, like the content. */
    private static final Dimension INITIAL_SIZE = new Dimension(1000, 760);
    /**
     * The width keeps the cycle settings of either schedule type (the type selector, then the week
     * counts or the on-site day, and the selected week) on one row next to the actions and the
     * longest active summary, with room for wider fonts such as DejaVu Sans; the height keeps all
     * six weeks legible.
     */
    private static final Dimension MINIMUM_SIZE = new Dimension(1000, 560);

    private final ApplicationInfo applicationInfo;
    /** The About dialog while it is open; null otherwise. */
    private AboutDialog aboutDialog;

    /**
     * Creates the window with the system clock. The theme saved in the configuration must be
     * installed already.
     *
     * @param configStore     where the cycle and the theme are saved
     * @param loaded          the configuration read at startup
     * @param applicationInfo the build information read at startup, for Help → About
     */
    public MainFrame(ApplicationConfigStore configStore, ConfigLoadResult loaded, ApplicationInfo applicationInfo) {
        this(Clock.systemDefaultZone(), configStore, loaded, applicationInfo);
    }

    /**
     * Creates the window.
     *
     * @param clock           source of the current date
     * @param configStore     where the cycle and the theme are saved
     * @param loaded          the configuration read at startup
     * @param applicationInfo the build information read at startup, for Help → About
     */
    MainFrame(Clock clock, ApplicationConfigStore configStore, ConfigLoadResult loaded,
            ApplicationInfo applicationInfo) {
        super(TITLE);
        this.applicationInfo = Objects.requireNonNull(applicationInfo, "Application information must not be null.");
        // Every available size, so the platform picks the best one for each place it shows the
        // icon. The icon is the same in every theme, so theme changes leave it as it is.
        setIconImages(ApplicationIcons.load());
        // A single thread runs every file operation in order: configuration saves and exports.
        // It is not a daemon thread, and it is shut down when the window closes, so a save or an
        // export in progress completes before the JVM exits.
        ExecutorService ioExecutor = Executors.newSingleThreadExecutor(
                runnable -> new Thread(runnable, "configuration-io"));
        addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosed(WindowEvent event) {
                ioExecutor.shutdown();
            }
        });

        setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE);
        MainPanel content = new MainPanel(clock, configStore, loaded, ioExecutor);
        setContentPane(content);
        // Both exports share the file executor: their files are written in turn with the
        // configuration saves, and an accepted export completes before the application exits.
        // They also share one guard, so only one export of either format is under way at a time.
        ExportGuard exportGuard = new ExportGuard();
        PdfCalendarExporter exporter = new PdfCalendarExporter();
        PdfExportAction exportAction = new PdfExportAction(content::exportRequest,
                new FileChooserExportDialogs(this), exporter::export, ioExecutor, exportGuard,
                content::showExportSucceeded, content::showExportFailed);
        ICalendarExporter iCalendarExporter = new ICalendarExporter();
        ICalendarExportAction iCalendarExportAction = new ICalendarExportAction(content::exportSnapshot,
                new ICalendarExportDialogs(this), iCalendarExporter::export, ioExecutor, exportGuard,
                content::showExportSucceeded, content::showExportFailed);
        content.setActiveScheduleListener(exportGuard::refresh);
        MainMenuBar menuBar = new MainMenuBar(exportAction, iCalendarExportAction, this::showAbout,
                theme -> chooseTheme(theme, content, Appearance::changeTheme, this::reportThemeFailure));
        setJMenuBar(menuBar);
        setMinimumSize(fitToScreen(minimumSize(menuBar)));
        setSize(fitToScreen(UIScale.scale(INITIAL_SIZE)));
        setLocationRelativeTo(null);
    }

    /**
     * Applies a theme chosen in the menu, then saves it. The window keeps its size, position and
     * content. A theme that cannot be installed is reported, leaves the previous theme active and
     * is not saved. Choosing the active theme saves it only if it is not saved yet, for example
     * after a failed save.
     *
     * @param changer   installs the theme and refreshes the components; {@link Appearance#changeTheme}
     * @param onFailure reports a theme that could not be installed
     */
    static void chooseTheme(ApplicationTheme theme, MainPanel content, ThemeChanger changer,
            Consumer<ThemeChangeException> onFailure) {
        try {
            changer.change(theme, content::refreshTheme);
        } catch (ThemeChangeException failure) {
            onFailure.accept(failure);
            return;
        }
        content.saveTheme(theme.getPreference());
    }

    /**
     * Shows the About dialog. It is modal, so this returns once it is closed; an About request
     * while it is open (which its modality prevents from the menu) only brings it to the front, so
     * there is never more than one.
     */
    private void showAbout() {
        if (aboutDialog != null && aboutDialog.isDisplayable()) {
            aboutDialog.toFront();
            return;
        }
        AboutDialog dialog = new AboutDialog(this, applicationInfo);
        aboutDialog = dialog;
        try {
            dialog.setVisible(true);
        } finally {
            if (aboutDialog == dialog) {
                aboutDialog = null;
            }
        }
    }

    private void reportThemeFailure(ThemeChangeException failure) {
        String outcome = failure.getRestored()
                .map(restored -> "The " + restored.getDisplayName() + " theme is still active.")
                .orElse("The previous theme could not be restored either, so the appearance may be "
                        + "inconsistent. Restart the application to restore it.");
        JOptionPane.showMessageDialog(this, failure.getMessage() + "\n" + outcome, TITLE,
                JOptionPane.ERROR_MESSAGE);
    }

    /** Installs a theme and refreshes the components, as {@link Appearance#changeTheme} does. */
    @FunctionalInterface
    interface ThemeChanger {

        /**
         * @return true if the theme changed, false if it was already active
         * @throws ThemeChangeException if the theme could not be installed
         */
        boolean change(ApplicationTheme theme, Runnable refreshComponents);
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
