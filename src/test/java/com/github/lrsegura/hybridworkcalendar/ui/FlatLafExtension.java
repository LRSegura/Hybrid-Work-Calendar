package com.github.lrsegura.hybridworkcalendar.ui;

import javax.swing.LookAndFeel;
import javax.swing.UIManager;
import javax.swing.UnsupportedLookAndFeelException;

import org.junit.jupiter.api.extension.AfterAllCallback;
import org.junit.jupiter.api.extension.BeforeAllCallback;
import org.junit.jupiter.api.extension.ExtensionContext;
import org.junit.jupiter.api.extension.ExtensionContext.Namespace;

/**
 * Installs the application appearance, as {@code Main} does, around a test class that creates
 * Swing components, and restores the previous look and feel afterwards, so that no global UI
 * state leaks into other test classes. It works headless: no window is shown.
 */
final class FlatLafExtension implements BeforeAllCallback, AfterAllCallback {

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
}
