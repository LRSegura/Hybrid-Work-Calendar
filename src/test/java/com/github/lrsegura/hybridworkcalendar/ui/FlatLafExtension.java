package com.github.lrsegura.hybridworkcalendar.ui;

import java.util.Optional;

import javax.swing.JComponent;
import javax.swing.LookAndFeel;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import javax.swing.UnsupportedLookAndFeelException;

import org.junit.jupiter.api.extension.AfterAllCallback;
import org.junit.jupiter.api.extension.AfterEachCallback;
import org.junit.jupiter.api.extension.BeforeAllCallback;
import org.junit.jupiter.api.extension.ExtensionContext;
import org.junit.jupiter.api.extension.ExtensionContext.Namespace;

/**
 * Installs the application appearance, as {@code Main} does, around a test class that creates
 * Swing components, and restores the previous look and feel afterwards, so that no global UI
 * state leaks into other test classes. A test that changes the theme gets the default theme
 * back before the next test. It works headless: no window is shown.
 */
final class FlatLafExtension implements BeforeAllCallback, AfterEachCallback, AfterAllCallback {

    private static final Namespace NAMESPACE = Namespace.create(FlatLafExtension.class);
    private static final String PREVIOUS_LOOK_AND_FEEL = "previousLookAndFeel";

    @Override
    public void beforeAll(ExtensionContext context) {
        LookAndFeel previous = SwingTestSupport.onEdt(() -> {
            LookAndFeel current = UIManager.getLookAndFeel();
            Appearance.install();
            return current;
        });
        if (previous != null) {
            context.getStore(NAMESPACE).put(PREVIOUS_LOOK_AND_FEEL, previous);
        }
    }

    @Override
    public void afterEach(ExtensionContext context) {
        SwingTestSupport.onEdt(() -> {
            if (!Appearance.activeTheme().equals(Optional.of(ApplicationTheme.DEFAULT))) {
                Appearance.install();
            }
        });
    }

    @Override
    public void afterAll(ExtensionContext context) {
        LookAndFeel previous = context.getStore(NAMESPACE).remove(PREVIOUS_LOOK_AND_FEEL, LookAndFeel.class);
        SwingTestSupport.onEdt(() -> {
            Appearance.unregisterDefaults();
            if (previous != null) {
                try {
                    UIManager.setLookAndFeel(previous);
                } catch (UnsupportedLookAndFeelException exception) {
                    throw new IllegalStateException("Could not restore the previous look and feel.", exception);
                }
            }
            return null;
        });
    }

    /**
     * Changes the theme on the EDT as the application menu does. Headless there is no window for
     * FlatLaf to update, so the given component tree is updated the way FlatLaf updates a window
     * before the application refresh runs.
     *
     * @return true if the theme changed
     */
    static boolean changeTheme(ApplicationTheme theme, JComponent root, Runnable refreshComponents) {
        return SwingTestSupport.onEdt(() -> Appearance.changeTheme(theme, () -> {
            SwingUtilities.updateComponentTreeUI(root);
            refreshComponents.run();
        }));
    }
}
