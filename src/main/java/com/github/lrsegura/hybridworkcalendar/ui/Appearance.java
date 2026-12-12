package com.github.lrsegura.hybridworkcalendar.ui;

import javax.swing.UIManager;
import javax.swing.UnsupportedLookAndFeelException;

import com.formdev.flatlaf.FlatLaf;
import com.formdev.flatlaf.FlatLightLaf;

/**
 * Installs the look and feel of the application: FlatLaf Light, completed by the application's
 * own defaults in the {@code ui/theme} resources ({@code FlatLaf.properties} for settings shared
 * by every theme, {@code FlatLightLaf.properties} for the light colors).
 *
 * <p>It must run on the Event Dispatch Thread before any Swing component is created. It is kept
 * apart from the rest of the application: no business logic depends on the look and feel.
 */
public final class Appearance {

    /** Package of the theme resources, as FlatLaf expects for a custom defaults source. */
    static final String THEME_PACKAGE = "com.github.lrsegura.hybridworkcalendar.ui.theme";

    private Appearance() {
    }

    /**
     * Installs FlatLaf Light with the application defaults.
     *
     * @throws IllegalStateException if the look and feel cannot be installed or the application
     *                               defaults are missing, for example because the theme resources
     *                               were left out of the JAR
     */
    public static void install() {
        ClassLoader loader = Appearance.class.getClassLoader();
        // FlatLaf keeps a list of sources; removing ours first lets install run more than once
        // (tests do) without loading the resources twice.
        FlatLaf.unregisterCustomDefaultsSource(THEME_PACKAGE, loader);
        FlatLaf.registerCustomDefaultsSource(THEME_PACKAGE, loader);
        try {
            UIManager.setLookAndFeel(new FlatLightLaf());
        } catch (UnsupportedLookAndFeelException exception) {
            throw new IllegalStateException("FlatLaf Light is not supported on this system.", exception);
        }
        CalendarStyle.requireDefaults();
    }

    /** Removes the application defaults source; used by tests to leave no global state behind. */
    static void unregisterDefaults() {
        FlatLaf.unregisterCustomDefaultsSource(THEME_PACKAGE, Appearance.class.getClassLoader());
    }
}
