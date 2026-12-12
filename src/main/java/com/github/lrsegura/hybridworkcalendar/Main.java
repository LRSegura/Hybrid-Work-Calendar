package com.github.lrsegura.hybridworkcalendar;

import java.util.Locale;

import javax.swing.JComponent;
import javax.swing.SwingUtilities;

import com.github.lrsegura.hybridworkcalendar.ui.MainFrame;

/**
 * Application entry point.
 */
public final class Main {

    private Main() {
    }

    public static void main(String[] args) {
        // Standard Swing dialogs take their button texts from the component locale;
        // the whole interface is in English regardless of the system locale.
        JComponent.setDefaultLocale(Locale.ENGLISH);
        SwingUtilities.invokeLater(() -> {
            MainFrame frame = new MainFrame();
            frame.setVisible(true);
        });
    }
}
