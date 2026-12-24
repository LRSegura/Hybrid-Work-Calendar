package com.github.lrsegura.hybridworkcalendar;

import java.lang.System.Logger;
import java.lang.System.Logger.Level;
import java.util.Locale;
import java.util.MissingResourceException;
import java.util.function.Function;

import javax.swing.JComponent;
import javax.swing.JOptionPane;
import javax.swing.SwingUtilities;

import com.github.lrsegura.hybridworkcalendar.config.ApplicationConfigStore;
import com.github.lrsegura.hybridworkcalendar.config.ConfigLoadResult;
import com.github.lrsegura.hybridworkcalendar.i18n.ApplicationLanguage;
import com.github.lrsegura.hybridworkcalendar.i18n.Messages;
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
        // Standard Swing dialogs take their button texts from the component locale, which is
        // English until the saved language is known; the system locale is never used.
        JComponent.setDefaultLocale(Locale.ENGLISH);
        // The configuration is read once, here on the main thread rather than the Event Dispatch
        // Thread, before any window exists: the saved theme is then installed before the first
        // component is created, so the window never opens in one theme and switches to another.
        ApplicationConfigStore configStore = new ApplicationConfigStore(ApplicationConfigStore.defaultConfigFile());
        ConfigLoadResult loaded = configStore.load();
        loaded.themeWarning().ifPresent(warning -> LOGGER.log(Level.WARNING, Messages.english().render(warning)));
        loaded.languageWarning().ifPresent(warning -> LOGGER.log(Level.WARNING, Messages.english().render(warning)));
        Messages messages;
        try {
            messages = startupMessages(loaded.startupLanguage(), Messages::of);
        } catch (MissingResourceException exception) {
            // Without its English texts the application cannot show anything.
            LOGGER.log(Level.ERROR, "The English texts of the application cannot be used.", exception);
            SwingUtilities.invokeLater(() -> {
                JOptionPane.showMessageDialog(null, "The application texts could not be loaded:\n"
                        + exception.getMessage(), TITLE, JOptionPane.ERROR_MESSAGE);
                System.exit(1);
            });
            return;
        }
        JComponent.setDefaultLocale(messages.getLocale());
        // The build information for Help → About is a resource read once, here as well.
        ApplicationInfo applicationInfo = ApplicationInfo.load();
        SwingUtilities.invokeLater(() -> {
            try {
                Appearance.installAtStartup(loaded.startupTheme());
            } catch (IllegalStateException exception) {
                reportStartupFailure(exception, messages);
                return;
            }
            MainFrame.useLocale(messages.getLocale());
            MainFrame frame = new MainFrame(configStore, loaded, applicationInfo, messages);
            frame.setVisible(true);
        });
    }

    /**
     * The calendar's work-mode colors come from the application appearance, so the application
     * does not start without it. The failure is logged and shown, and the process ends with an
     * error status.
     */
    private static void reportStartupFailure(IllegalStateException exception, Messages messages) {
        LOGGER.log(Level.ERROR, "The application appearance could not be initialized.", exception);
        JOptionPane.showMessageDialog(null, messages.format("startup.appearanceFailed", exception.getMessage()),
                TITLE, JOptionPane.ERROR_MESSAGE);
        System.exit(1);
    }

    /**
     * The texts of the saved language. If they cannot be used, for example in a damaged
     * installation, the application starts in English, which is logged; the saved preference is
     * kept, so it can be chosen again once the installation is repaired.
     *
     * @param loader loads and checks the texts of a language; {@link Messages#of}
     * @throws MissingResourceException if the English texts cannot be used either
     */
    static Messages startupMessages(ApplicationLanguage language, Function<ApplicationLanguage, Messages> loader) {
        if (language != ApplicationLanguage.ENGLISH) {
            try {
                return loader.apply(language);
            } catch (MissingResourceException exception) {
                LOGGER.log(Level.WARNING, "The " + language.getAutonym() + " texts cannot be used; "
                        + "starting in English.", exception);
            }
        }
        return loader.apply(ApplicationLanguage.ENGLISH);
    }
}
