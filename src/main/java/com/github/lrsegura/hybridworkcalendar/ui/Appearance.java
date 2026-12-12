package com.github.lrsegura.hybridworkcalendar.ui;

import java.lang.System.Logger;
import java.lang.System.Logger.Level;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Consumer;

import javax.swing.UIManager;
import javax.swing.UnsupportedLookAndFeelException;

import com.formdev.flatlaf.FlatLaf;

import com.github.lrsegura.hybridworkcalendar.config.ThemePreference;

/**
 * Installs and changes the look and feel of the application: one of the {@link ApplicationTheme}
 * FlatLaf themes, completed by the application's own defaults in the {@code ui/theme} resources
 * ({@code FlatLaf.properties} for settings shared by every theme, {@code FlatLightLaf.properties}
 * and {@code FlatDarkLaf.properties} for the colors of each theme).
 *
 * <p>Every method must run on the Event Dispatch Thread. The first installation happens before
 * any Swing component is created. This is the only class that installs a look and feel, and no
 * business logic depends on it. It never reads or writes files: the saved theme is passed in.
 */
public final class Appearance {

    /** Package of the theme resources, as FlatLaf expects for a custom defaults source. */
    static final String THEME_PACKAGE = "com.github.lrsegura.hybridworkcalendar.ui.theme";

    private static final Logger LOGGER = System.getLogger(Appearance.class.getName());

    private Appearance() {
    }

    /**
     * Installs the saved theme at startup, before any component is created, so that the window
     * opens directly with it. If the saved theme cannot be installed, the default theme (Light)
     * is installed instead; the saved preference is not changed.
     *
     * @param saved the theme read from the configuration file, or the default one
     * @throws IllegalStateException if the default theme cannot be installed either
     */
    public static void installAtStartup(ThemePreference saved) {
        installAtStartup(ApplicationTheme.of(Objects.requireNonNull(saved, "Theme must not be null.")),
                Appearance::install);
    }

    /**
     * Installs a theme at startup, falling back to the default theme.
     *
     * @param installer installs a theme or throws {@link IllegalStateException}; tests use it to
     *                  simulate failures
     * @return the theme that was installed
     */
    static ApplicationTheme installAtStartup(ApplicationTheme saved, Consumer<ApplicationTheme> installer) {
        try {
            installer.accept(saved);
            return saved;
        } catch (IllegalStateException failure) {
            if (saved == ApplicationTheme.DEFAULT) {
                throw failure;
            }
            LOGGER.log(Level.WARNING, "The saved " + saved.getDisplayName() + " theme could not be installed; "
                    + "starting with the " + ApplicationTheme.DEFAULT.getDisplayName() + " theme.", failure);
            try {
                installer.accept(ApplicationTheme.DEFAULT);
            } catch (IllegalStateException defaultFailure) {
                defaultFailure.addSuppressed(failure);
                throw defaultFailure;
            }
            return ApplicationTheme.DEFAULT;
        }
    }

    /**
     * Installs the default theme (Light) with the application defaults.
     *
     * @throws IllegalStateException if the look and feel cannot be installed or the application
     *                               defaults are missing, for example because the theme resources
     *                               were left out of the JAR
     */
    public static void install() {
        install(ApplicationTheme.DEFAULT);
    }

    /**
     * Installs a theme with the application defaults. Existing components keep their old look
     * until they are updated; {@link #changeTheme(ApplicationTheme, Runnable)} does that.
     *
     * @throws IllegalStateException if the look and feel cannot be installed or the application
     *                               defaults are missing
     */
    static void install(ApplicationTheme theme) {
        Objects.requireNonNull(theme, "Theme must not be null.");
        ClassLoader loader = Appearance.class.getClassLoader();
        // FlatLaf keeps a list of sources; removing ours first lets install run more than once
        // (every theme change does) without loading the resources twice.
        FlatLaf.unregisterCustomDefaultsSource(THEME_PACKAGE, loader);
        FlatLaf.registerCustomDefaultsSource(THEME_PACKAGE, loader);
        try {
            UIManager.setLookAndFeel(theme.createLookAndFeel());
        } catch (UnsupportedLookAndFeelException exception) {
            throw new IllegalStateException("FlatLaf " + theme.getDisplayName() + " is not supported on this system.",
                    exception);
        }
        CalendarStyle.requireDefaults();
    }

    /** Returns the theme of the installed look and feel, or empty if none of ours is installed. */
    static Optional<ApplicationTheme> activeTheme() {
        return ApplicationTheme.of(UIManager.getLookAndFeel());
    }

    /**
     * Changes the theme while the application runs, without recreating any window or state.
     *
     * @see #changeTheme(ApplicationTheme, Runnable, Consumer)
     */
    static boolean changeTheme(ApplicationTheme requested, Runnable refreshComponents) {
        return changeTheme(requested, refreshComponents, Appearance::install);
    }

    /**
     * Changes the theme while the application runs: installs and validates the requested theme,
     * updates the UI delegates of every open window, then lets the application refresh the colors,
     * icons and borders its own components resolved from the theme.
     *
     * <p>If the requested theme cannot be installed, the previous one is installed again and the
     * components are refreshed with it, so the application never stays half updated.
     *
     * @param requested         the theme to change to
     * @param refreshComponents refreshes the application components after the UI delegates
     * @param installer         installs a theme or throws {@link IllegalStateException}; tests use
     *                          it to simulate failures
     * @return true if the theme changed, false if the requested theme was already active
     * @throws ThemeChangeException if the requested theme could not be installed; it tells
     *                              whether the previous theme could be restored
     */
    static boolean changeTheme(ApplicationTheme requested, Runnable refreshComponents,
            Consumer<ApplicationTheme> installer) {
        Objects.requireNonNull(requested, "Theme must not be null.");
        Objects.requireNonNull(refreshComponents, "Refresh must not be null.");
        Objects.requireNonNull(installer, "Installer must not be null.");
        Optional<ApplicationTheme> previous = activeTheme();
        if (previous.equals(Optional.of(requested))) {
            return false;
        }
        try {
            installer.accept(requested);
        } catch (IllegalStateException failure) {
            throw restoreAfterFailure(requested, previous.orElse(ApplicationTheme.DEFAULT), refreshComponents,
                    installer, failure);
        }
        updateComponents(refreshComponents);
        return true;
    }

    private static ThemeChangeException restoreAfterFailure(ApplicationTheme requested, ApplicationTheme previous,
            Runnable refreshComponents, Consumer<ApplicationTheme> installer, IllegalStateException failure) {
        try {
            installer.accept(previous);
        } catch (IllegalStateException restoreFailure) {
            failure.addSuppressed(restoreFailure);
            LOGGER.log(Level.ERROR, "The " + requested.getDisplayName() + " theme could not be installed, and the "
                    + previous.getDisplayName() + " theme could not be restored.", failure);
            return new ThemeChangeException(requested, null, failure);
        }
        LOGGER.log(Level.WARNING, "The " + requested.getDisplayName() + " theme could not be installed; the "
                + previous.getDisplayName() + " theme was restored.", failure);
        updateComponents(refreshComponents);
        return new ThemeChangeException(requested, previous, failure);
    }

    private static void updateComponents(Runnable refreshComponents) {
        // Updates the UI delegates of every window, menus included. Components that set colors,
        // icons or borders from the theme themselves keep them until refreshComponents runs.
        FlatLaf.updateUI();
        refreshComponents.run();
    }

    /** Removes the application defaults source; used by tests to leave no global state behind. */
    static void unregisterDefaults() {
        FlatLaf.unregisterCustomDefaultsSource(THEME_PACKAGE, Appearance.class.getClassLoader());
    }

    /** A theme change that failed; the requested theme is not active. */
    static final class ThemeChangeException extends RuntimeException {

        private static final long serialVersionUID = 1L;

        private final ApplicationTheme requested;
        private final ApplicationTheme restored;

        ThemeChangeException(ApplicationTheme requested, ApplicationTheme restored, IllegalStateException cause) {
            super("The " + requested.getDisplayName() + " theme could not be applied: " + cause.getMessage(), cause);
            this.requested = requested;
            this.restored = restored;
        }

        ApplicationTheme getRequested() {
            return requested;
        }

        /** Returns the previous theme, active again, or empty if it could not be restored either. */
        Optional<ApplicationTheme> getRestored() {
            return Optional.ofNullable(restored);
        }
    }
}
