package com.github.lrsegura.hybridworkcalendar.ui;

import java.awt.event.KeyEvent;
import java.util.Optional;
import java.util.function.Supplier;

import javax.swing.LookAndFeel;

import com.formdev.flatlaf.FlatDarkLaf;
import com.formdev.flatlaf.FlatLaf;
import com.formdev.flatlaf.FlatLightLaf;

/**
 * Themes the application offers. Each one is a FlatLaf look and feel completed by the
 * application's own theme resource of the same name ({@code ui/theme/FlatLightLaf.properties},
 * {@code ui/theme/FlatDarkLaf.properties}).
 */
enum ApplicationTheme {

    LIGHT("Light", KeyEvent.VK_L, FlatLightLaf.class, FlatLightLaf::new),
    DARK("Dark", KeyEvent.VK_D, FlatDarkLaf.class, FlatDarkLaf::new);

    /** The theme the application starts with. */
    static final ApplicationTheme DEFAULT = LIGHT;

    private final String displayName;
    private final int mnemonic;
    private final Class<? extends FlatLaf> lookAndFeelClass;
    private final Supplier<FlatLaf> lookAndFeelFactory;

    ApplicationTheme(String displayName, int mnemonic, Class<? extends FlatLaf> lookAndFeelClass,
            Supplier<FlatLaf> lookAndFeelFactory) {
        this.displayName = displayName;
        this.mnemonic = mnemonic;
        this.lookAndFeelClass = lookAndFeelClass;
        this.lookAndFeelFactory = lookAndFeelFactory;
    }

    /** English name shown in the View → Appearance menu. */
    String getDisplayName() {
        return displayName;
    }

    /** Key that selects the theme in the open menu. */
    int getMnemonic() {
        return mnemonic;
    }

    /** Creates a new instance of the look and feel of this theme. */
    FlatLaf createLookAndFeel() {
        return lookAndFeelFactory.get();
    }

    /**
     * Returns the theme whose look and feel is the given one. The class must match exactly, so
     * that a FlatLaf subclass with other colors is not taken for one of these themes.
     */
    static Optional<ApplicationTheme> of(LookAndFeel lookAndFeel) {
        if (lookAndFeel == null) {
            return Optional.empty();
        }
        for (ApplicationTheme theme : values()) {
            if (lookAndFeel.getClass() == theme.lookAndFeelClass) {
                return Optional.of(theme);
            }
        }
        return Optional.empty();
    }
}
