package com.github.lrsegura.hybridworkcalendar.ui;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static com.github.lrsegura.hybridworkcalendar.ui.SwingTestSupport.onEdt;

import java.awt.Color;
import java.io.IOException;
import java.io.InputStream;
import java.util.Properties;

import javax.swing.LookAndFeel;
import javax.swing.UIManager;
import javax.swing.UnsupportedLookAndFeelException;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import com.formdev.flatlaf.FlatLightLaf;

/**
 * Installation of the application appearance and loading of its theme resources. Each test
 * restores the look and feel it found, so nothing leaks into other test classes.
 */
class AppearanceTest {

    private static final String THEME_FOLDER = "/com/github/lrsegura/hybridworkcalendar/ui/theme/";

    private LookAndFeel previousLookAndFeel;

    @BeforeEach
    void rememberLookAndFeel() {
        previousLookAndFeel = onEdt(UIManager::getLookAndFeel);
    }

    @AfterEach
    void restoreLookAndFeel() {
        onEdt(() -> {
            Appearance.unregisterDefaults();
            try {
                UIManager.setLookAndFeel(previousLookAndFeel);
            } catch (UnsupportedLookAndFeelException exception) {
                throw new IllegalStateException(exception);
            }
        });
    }

    @Test
    @DisplayName("Installs FlatLaf Light as the look and feel")
    void installsFlatLightLaf() {
        onEdt(Appearance::install);
        assertInstanceOf(FlatLightLaf.class, onEdt(UIManager::getLookAndFeel));
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = {"FlatLaf.properties", "FlatLightLaf.properties"})
    @DisplayName("The theme resources are on the classpath and can be read")
    void themeResourcesExist(String fileName) throws IOException {
        try (InputStream input = Appearance.class.getResourceAsStream(THEME_FOLDER + fileName)) {
            assertNotNull(input, fileName + " is missing");
            Properties properties = new Properties();
            properties.load(input);
            assertTrue(properties.stringPropertyNames().stream().anyMatch(key -> key.startsWith("HybridWorkCalendar.")
                    || key.startsWith("[style]")), fileName + " holds no application defaults");
        }
    }

    @Test
    @DisplayName("Loads the application defaults on top of FlatLaf's own")
    void loadsApplicationDefaults() {
        onEdt(Appearance::install);
        assertAll(
                () -> assertDoesNotThrow(CalendarStyle::requireDefaults),
                () -> assertEquals(new Color(0xDDF2E4), CalendarStyle.color(CalendarStyle.REMOTE_BACKGROUND)),
                () -> assertEquals(new Color(0xFFE7C2), CalendarStyle.color(CalendarStyle.ON_SITE_BACKGROUND)),
                () -> assertEquals(new Color(0xEDF0F3), CalendarStyle.color(CalendarStyle.NON_WORKING_DAY_BACKGROUND)),
                () -> assertEquals(new Color(0x2563EB), CalendarStyle.color(CalendarStyle.ACCENT)),
                () -> assertEquals(new Color(0xDC2626), CalendarStyle.color(CalendarStyle.TODAY_OUTLINE)),
                // FlatLaf base colors overridden by the theme file.
                () -> assertEquals(new Color(0xF5F7FA), UIManager.getColor("Panel.background")),
                () -> assertEquals(new Color(0x1F2937), UIManager.getColor("Label.foreground")),
                // Shared settings from FlatLaf.properties.
                () -> assertEquals(8, UIManager.getInt("Button.arc")),
                () -> assertEquals(32, CalendarStyle.size(CalendarStyle.CONTROL_MINIMUM_HEIGHT)));
    }

    @Test
    @DisplayName("The overlays are translucent, so they tint the work-mode colors without hiding them")
    void overlaysAreTranslucent() {
        onEdt(Appearance::install);
        assertAll(
                () -> assertTrue(CalendarStyle.color(CalendarStyle.WEEK_HOVER_FILL).getAlpha() < 64),
                () -> assertTrue(CalendarStyle.color(CalendarStyle.WEEK_SELECTION_FILL).getAlpha() < 64));
    }

    @Test
    @DisplayName("Installing twice registers the theme resources only once and keeps the same values")
    void installIsRepeatable() {
        onEdt(Appearance::install);
        Color first = CalendarStyle.color(CalendarStyle.REMOTE_BACKGROUND);
        onEdt(Appearance::install);
        assertAll(
                () -> assertInstanceOf(FlatLightLaf.class, onEdt(UIManager::getLookAndFeel)),
                () -> assertEquals(first, CalendarStyle.color(CalendarStyle.REMOTE_BACKGROUND)));
    }

    @Test
    @DisplayName("Without the theme resources, the missing defaults are reported by name")
    void reportsMissingDefaults() {
        onEdt(() -> {
            Appearance.unregisterDefaults();
            try {
                UIManager.setLookAndFeel(new FlatLightLaf());
            } catch (UnsupportedLookAndFeelException exception) {
                throw new IllegalStateException(exception);
            }
        });
        IllegalStateException failure = assertThrows(IllegalStateException.class, CalendarStyle::requireDefaults);
        assertAll(
                () -> assertTrue(failure.getMessage().contains(CalendarStyle.REMOTE_BACKGROUND), failure::getMessage),
                () -> assertTrue(failure.getMessage().contains("[style]Button.primary"), failure::getMessage));
    }

    @Test
    @DisplayName("Reading an undefined color or size fails with a clear message")
    void undefinedValuesFail() {
        onEdt(Appearance::install);
        assertAll(
                () -> assertTrue(assertThrows(IllegalStateException.class,
                        () -> CalendarStyle.color("HybridWorkCalendar.undefined")).getMessage()
                        .contains("HybridWorkCalendar.undefined")),
                () -> assertThrows(IllegalStateException.class,
                        () -> CalendarStyle.size(CalendarStyle.REMOTE_BACKGROUND)));
    }
}
