package com.github.lrsegura.hybridworkcalendar;

import java.lang.System.Logger;
import java.lang.System.Logger.Level;
import java.util.Locale;

import javax.swing.JComponent;
import javax.swing.JOptionPane;
import javax.swing.SwingUtilities;

import com.github.lrsegura.hybridworkcalendar.config.ApplicationConfigStore;
import com.github.lrsegura.hybridworkcalendar.config.ConfigLoadResult;
import com.github.lrsegura.hybridworkcalendar.info.ApplicationInfo;
import com.github.lrsegura.hybridworkcalendar.ui.Appearance;
import com.github.lrsegura.hybridworkcalendar.ui.MainFrame;

/**
 * Application entry point.
 */
public final class Main {

    private static final Logger LOGGER = System.getLogger(Main.class.getName());
    private static final String TITLE = "Hybrid Work Calendar";

    private Main() {
    }

    public static void main(String[] args) {
        // Standard Swing dialogs take their button texts from the component locale;
        // the whole interface is in English regardless of the system locale.
        JComponent.setDefaultLocale(Locale.ENGLISH);
        // The configuration is read once, here on the main thread rather than the Event Dispatch
        // Thread, before any window exists: the saved theme is then installed before the first
        // component is created, so the window never opens in one theme and switches to another.
        ApplicationConfigStore configStore = new ApplicationConfigStore(ApplicationConfigStore.defaultConfigFile());
        ConfigLoadResult loaded = configStore.load();
        loaded.themeWarning().ifPresent(warning -> LOGGER.log(Level.WARNING, warning));
        // The build information for Help → About is a resource read once, here as well.
        ApplicationInfo applicationInfo = ApplicationInfo.load();
        SwingUtilities.invokeLater(() -> {
            try {
                Appearance.installAtStartup(loaded.startupTheme());
            } catch (IllegalStateException exception) {
                reportStartupFailure(exception);
                return;
            }
            MainFrame frame = new MainFrame(configStore, loaded, applicationInfo);
            frame.setVisible(true);
        });
    }

    /**
     * The calendar's work-mode colors come from the application appearance, so the application
     * does not start without it. The failure is logged and shown, and the process ends with an
     * error status.
     */
    private static void reportStartupFailure(IllegalStateException exception) {
        LOGGER.log(Level.ERROR, "The application appearance could not be initialized.", exception);
        JOptionPane.showMessageDialog(null,
                "The application appearance could not be initialized:\n" + exception.getMessage(),
                TITLE, JOptionPane.ERROR_MESSAGE);
        System.exit(1);
    }
}
