package com.github.lrsegura.hybridworkcalendar;

import java.lang.System.Logger;
import java.lang.System.Logger.Level;
import java.util.Locale;

import javax.swing.JComponent;
import javax.swing.JOptionPane;
import javax.swing.SwingUtilities;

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
        SwingUtilities.invokeLater(() -> {
            try {
                Appearance.install();
            } catch (IllegalStateException exception) {
                reportStartupFailure(exception);
                return;
            }
            MainFrame frame = new MainFrame();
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
