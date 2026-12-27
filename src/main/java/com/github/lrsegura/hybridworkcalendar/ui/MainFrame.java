package com.github.lrsegura.hybridworkcalendar.ui;

import java.awt.Dimension;
import java.awt.GraphicsConfiguration;
import java.awt.GraphicsEnvironment;
import java.awt.Insets;
import java.awt.Rectangle;
import java.awt.Toolkit;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.lang.System.Logger;
import java.lang.System.Logger.Level;
import java.time.Clock;
import java.util.Locale;
import java.util.MissingResourceException;
import java.util.Objects;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

import javax.swing.JComponent;
import javax.swing.JFrame;
import javax.swing.JMenuBar;
import javax.swing.JOptionPane;
import javax.swing.UIManager;
import javax.swing.WindowConstants;

import com.formdev.flatlaf.util.UIScale;

import com.github.lrsegura.hybridworkcalendar.config.ApplicationConfigStore;
import com.github.lrsegura.hybridworkcalendar.config.ConfigLoadResult;
import com.github.lrsegura.hybridworkcalendar.export.ICalendarExporter;
import com.github.lrsegura.hybridworkcalendar.export.PdfCalendarExporter;
import com.github.lrsegura.hybridworkcalendar.i18n.ApplicationLanguage;
import com.github.lrsegura.hybridworkcalendar.i18n.Messages;
import com.github.lrsegura.hybridworkcalendar.info.ApplicationInfo;
import com.github.lrsegura.hybridworkcalendar.ui.Appearance.ThemeChangeException;

/**
 * Main window of the application: the application icon, the menu bar and, as content,
 * {@link MainPanel}, which coordinates the pending, active and persisted cycle and saves the chosen
 * theme. It connects the PDF and iCalendar exports of the File menu to the content, to the file
 * executor and to one shared {@link ExportGuard}, and Help → About to the {@link AboutDialog}.
 *
 * <p>It also changes the language chosen in View → Language, in place: the window, its content and
 * its state stay as they are, and only their texts change (see {@link #chooseLanguage}).
 */
public final class MainFrame extends JFrame {

    /** The name of the application, the same in every language. */
    private static final String TITLE = "Hybrid Work Calendar";
    private static final Logger LOGGER = System.getLogger(MainFrame.class.getName());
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
    /** The language shown. */
    private Messages messages;
    private final MainPanel content;
    private final MainMenuBar menuBar;
    private final PdfExportAction exportAction;
    private final ICalendarExportAction iCalendarExportAction;

    /**
     * Creates the window with the system clock. The theme saved in the configuration must be
     * installed already.
     *
     * @param configStore     where the cycle and the theme are saved
     * @param loaded          the configuration read at startup
     * @param applicationInfo the build information read at startup, for Help → About
     */
    public MainFrame(ApplicationConfigStore configStore, ConfigLoadResult loaded, ApplicationInfo applicationInfo) {
        this(configStore, loaded, applicationInfo, Messages.english());
    }

    /**
     * Creates the window with the system clock, in a language. The theme saved in the
     * configuration must be installed already, and the default locale of the Swing components set
     * to the language.
     *
     * @param messages the language to start in, resolved from the saved preference
     */
    public MainFrame(ApplicationConfigStore configStore, ConfigLoadResult loaded, ApplicationInfo applicationInfo,
            Messages messages) {
        this(Clock.systemDefaultZone(), configStore, loaded, applicationInfo, messages);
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
        this(clock, configStore, loaded, applicationInfo, Messages.english());
    }

    MainFrame(Clock clock, ApplicationConfigStore configStore, ConfigLoadResult loaded,
            ApplicationInfo applicationInfo, Messages messages) {
        super(TITLE);
        this.applicationInfo = Objects.requireNonNull(applicationInfo, "Application information must not be null.");
        this.messages = Objects.requireNonNull(messages, "Messages must not be null.");
        setLocale(messages.getLocale());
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
        content = new MainPanel(clock, configStore, loaded, ioExecutor, messages);
        setContentPane(content);
        // Both exports share the file executor: their files are written in turn with the
        // configuration saves, and an accepted export completes before the application exits.
        // They also share one guard, so only one export of either format is under way at a time.
        ExportGuard exportGuard = new ExportGuard();
        ExportConfirmations confirmations = new ExportConfirmations(ExportCompletionDialog.over(this, () -> this.messages));
        Consumer<ExportCompletion> onExported = completion -> reportExport(completion, content, confirmations);
        PdfCalendarExporter exporter = new PdfCalendarExporter();
        exportAction = new PdfExportAction(content::exportRequest,
                new FileChooserExportDialogs(this), exporter::export, ioExecutor, exportGuard,
                onExported, content::showExportFailed);
        ICalendarExporter iCalendarExporter = new ICalendarExporter();
        iCalendarExportAction = new ICalendarExportAction(content::exportSnapshot,
                new ICalendarExportDialogs(this), iCalendarExporter::export, ioExecutor, exportGuard,
                onExported, content::showExportFailed);
        exportAction.applyLanguage(messages);
        iCalendarExportAction.applyLanguage(messages);
        content.setExportableListener(exportGuard::refresh);
        menuBar = new MainMenuBar(exportAction, iCalendarExportAction, this::showAbout,
                theme -> chooseTheme(theme, content, (chosen, refresh) -> Appearance.changeTheme(chosen, () -> {
                    // A new look and feel brings new defaults, in the JVM's locale until told otherwise.
                    useLocale(this.messages.getLocale());
                    refresh.run();
                }), this::reportThemeFailure),
                language -> this.messages = chooseLanguage(language, this.messages, Messages::of, this::applyLanguage,
                        content::saveLanguage, this::reportLanguageFailure),
                () -> this.messages);
        setJMenuBar(menuBar);
        setMinimumSize(fitToScreen(minimumSize(menuBar)));
        setSize(fitToScreen(UIScale.scale(INITIAL_SIZE)));
        setLocationRelativeTo(null);
    }

    /**
     * Tells that an export of either format is finished: on the status line at once, whatever
     * happens next, and in a confirmation that offers to open the file or its folder (RF-23).
     */
    static void reportExport(ExportCompletion completion, MainPanel content, ExportConfirmations confirmations) {
        content.showExportSucceeded(completion);
        confirmations.add(completion);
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
     * Shows a language chosen in the menu, then saves it. The texts change in place: nothing is
     * created again, no action runs and no state changes. A language whose texts cannot be loaded
     * is reported, leaves the language shown as it is and is not saved. Choosing the language shown
     * saves it only if it is not saved yet, for example after a failed save.
     *
     * @param shown     the language shown now
     * @param loader    loads and checks the texts of a language; {@link Messages#of}
     * @param presenter shows every text in the loaded language; if it fails, the texts are shown
     *                  in the previous language again, the failure is reported and nothing is saved
     * @param saver     saves the language; {@link MainPanel#saveLanguage}
     * @param onFailure reports a language whose texts could not be loaded or shown
     * @return the language shown afterwards
     */
    static Messages chooseLanguage(ApplicationLanguage language, Messages shown, LanguageLoader loader,
            Consumer<Messages> presenter, Consumer<ApplicationLanguage> saver,
            BiConsumer<ApplicationLanguage, MissingResourceException> onFailure) {
        Messages next = shown;
        if (language != shown.getLanguage()) {
            try {
                next = loader.load(language);
            } catch (MissingResourceException failure) {
                onFailure.accept(language, failure);
                return shown;
            }
            try {
                presenter.accept(next);
            } catch (RuntimeException failure) {
                // Not expected: the texts were checked. Show every text as before, so that no
                // label is left in the language that failed.
                LOGGER.log(Level.ERROR, "The " + language.getAutonym() + " texts could not be shown.", failure);
                presenter.accept(shown);
                MissingResourceException reported = new MissingResourceException(
                        String.valueOf(failure.getMessage()), Messages.class.getName(), "");
                reported.initCause(failure);
                onFailure.accept(language, reported);
                return shown;
            }
        }
        saver.accept(language);
        return next;
    }

    /**
     * Makes the standard Swing texts, such as those of the save dialog and the message boxes,
     * follow a language: new components take it as their locale, and the look and feel defaults
     * use it for texts asked without a locale. The JVM's default locale is left as it is. It runs
     * on the Event Dispatch Thread, after the look and feel is installed, and again after a theme
     * change, which brings new defaults.
     */
    public static void useLocale(Locale locale) {
        JComponent.setDefaultLocale(locale);
        UIManager.getDefaults().setDefaultLocale(locale);
        UIManager.getLookAndFeelDefaults().setDefaultLocale(locale);
    }

    /** Loads and checks the texts of a language, as {@link Messages#of} does. */
    @FunctionalInterface
    interface LanguageLoader {

        /** @throws MissingResourceException if the texts are missing or incomplete */
        Messages load(ApplicationLanguage language);
    }

    /**
     * Shows every text of the window in a language. Standard Swing dialogs, such as the save
     * dialog and the message boxes, take their texts from the default locale of the components
     * when they are created, so it is set too; the JVM's default locale is left as it is.
     */
    private void applyLanguage(Messages next) {
        setLocale(next.getLocale());
        presentLanguage(next, exportAction, iCalendarExportAction, content, menuBar);
        getRootPane().revalidate();
        repaint();
    }

    /** Shows the content, the menus and the actions of the window in a language. */
    static void presentLanguage(Messages next, PdfExportAction exportAction, ICalendarExportAction iCalendarExportAction,
            MainPanel content, MainMenuBar menuBar) {
        useLocale(next.getLocale());
        // The actions first: the menu items copy their descriptions.
        exportAction.applyLanguage(next);
        iCalendarExportAction.applyLanguage(next);
        content.applyLanguage(next);
        menuBar.applyLanguage(next);
    }

    private void reportLanguageFailure(ApplicationLanguage language, MissingResourceException failure) {
        JOptionPane.showMessageDialog(this, messages.format("language.failure", language.getAutonym(),
                failure.getMessage(), messages.getLanguage().getAutonym()), TITLE, JOptionPane.ERROR_MESSAGE);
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
        AboutDialog dialog = new AboutDialog(this, applicationInfo, messages);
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
                .map(restored -> messages.format("theme.failure.stillActive", themeName(restored)))
                .orElse(messages.text("theme.failure.notRestored"));
        Throwable cause = failure.getCause() != null ? failure.getCause() : failure;
        JOptionPane.showMessageDialog(this, messages.format("theme.failure.notApplied",
                themeName(failure.getRequested()), String.valueOf(cause.getMessage())) + "\n" + outcome, TITLE,
                JOptionPane.ERROR_MESSAGE);
    }

    private String themeName(ApplicationTheme theme) {
        return messages.text("theme." + theme.name());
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
