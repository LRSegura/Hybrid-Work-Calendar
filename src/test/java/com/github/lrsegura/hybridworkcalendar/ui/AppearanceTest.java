package com.github.lrsegura.hybridworkcalendar.ui;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static com.github.lrsegura.hybridworkcalendar.ui.SwingTestSupport.onEdt;

import java.awt.Color;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Properties;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;

import javax.swing.LookAndFeel;
import javax.swing.UIManager;
import javax.swing.UnsupportedLookAndFeelException;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;

import com.formdev.flatlaf.FlatDarkLaf;
import com.formdev.flatlaf.FlatLightLaf;

import com.github.lrsegura.hybridworkcalendar.ui.Appearance.ThemeChangeException;

/**
 * Installation and runtime change of the application themes and loading of their resources.
 * Each test restores the look and feel it found, so nothing leaks into other test classes.
 */
class AppearanceTest {

    private static final String THEME_FOLDER = "/com/github/lrsegura/hybridworkcalendar/ui/theme/";
    private static final String APPLICATION_PREFIX = "HybridWorkCalendar.";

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

    // ---- Installation ----------------------------------------------------------------------

    @Test
    @DisplayName("The application starts with FlatLaf Light")
    void installsFlatLightLafByDefault() {
        onEdt(() -> Appearance.install());
        assertAll(
                () -> assertInstanceOf(FlatLightLaf.class, onEdt(UIManager::getLookAndFeel)),
                () -> assertEquals(Optional.of(ApplicationTheme.LIGHT), onEdt(Appearance::activeTheme)));
    }

    @ParameterizedTest(name = "{0}")
    @EnumSource(ApplicationTheme.class)
    @DisplayName("Each theme installs its look and feel and reports itself as active")
    void installsEachTheme(ApplicationTheme theme) {
        onEdt(() -> Appearance.install(theme));
        LookAndFeel installed = onEdt(UIManager::getLookAndFeel);
        assertAll(
                () -> assertEquals(theme == ApplicationTheme.LIGHT ? FlatLightLaf.class : FlatDarkLaf.class,
                        installed.getClass()),
                () -> assertEquals(Optional.of(theme), onEdt(Appearance::activeTheme)),
                () -> assertEquals(Optional.of(theme), ApplicationTheme.of(installed)));
    }

    @Test
    @DisplayName("A look and feel that is not one of the themes is not reported as a theme")
    void foreignLookAndFeelIsNoTheme() {
        assertAll(
                () -> assertEquals(Optional.empty(), ApplicationTheme.of((javax.swing.LookAndFeel) null)),
                () -> assertEquals(Optional.empty(), ApplicationTheme.of(new javax.swing.plaf.metal.MetalLookAndFeel())),
                // A subclass has other colors, so it is not taken for the theme it extends.
                () -> assertEquals(Optional.empty(), ApplicationTheme.of(new FlatLightLaf() {
                })));
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = {"FlatLaf.properties", "FlatLightLaf.properties", "FlatDarkLaf.properties"})
    @DisplayName("The theme resources are on the classpath and can be read")
    void themeResourcesExist(String fileName) throws IOException {
        Properties properties = loadThemeResource(fileName);
        assertTrue(properties.stringPropertyNames().stream().anyMatch(key -> key.startsWith(APPLICATION_PREFIX)
                || key.startsWith("[style]")), fileName + " holds no application defaults");
    }

    @Test
    @DisplayName("The light and dark theme files define the same application colors")
    void themeFilesDefineTheSameKeys() throws IOException {
        Set<String> light = applicationKeys(loadThemeResource("FlatLightLaf.properties"));
        Set<String> dark = applicationKeys(loadThemeResource("FlatDarkLaf.properties"));
        Set<String> onlyLight = new TreeSet<>(light);
        onlyLight.removeAll(dark);
        Set<String> onlyDark = new TreeSet<>(dark);
        onlyDark.removeAll(light);
        assertAll(
                () -> assertTrue(onlyLight.isEmpty(), "Missing in the dark theme: " + onlyLight),
                () -> assertTrue(onlyDark.isEmpty(), "Missing in the light theme: " + onlyDark));
    }

    @ParameterizedTest(name = "{0}")
    @EnumSource(ApplicationTheme.class)
    @DisplayName("Each theme provides every application default")
    void eachThemeProvidesAllDefaults(ApplicationTheme theme) {
        onEdt(() -> Appearance.install(theme));
        assertAll(
                () -> assertDoesNotThrow(CalendarStyle::requireDefaults),
                // Shared settings from FlatLaf.properties apply to every theme.
                () -> assertEquals(8, UIManager.getInt("Button.arc")),
                () -> assertEquals(32, CalendarStyle.size(CalendarStyle.CONTROL_MINIMUM_HEIGHT)),
                () -> assertFalse(UIManager.getBoolean("TitlePane.useWindowDecorations"),
                        "the operating system's title bar is kept"));
    }

    @Test
    @DisplayName("Loads the light application defaults on top of FlatLaf's own")
    void loadsLightDefaults() {
        onEdt(() -> Appearance.install(ApplicationTheme.LIGHT));
        assertLightValues();
    }

    @Test
    @DisplayName("Loads the dark application defaults on top of FlatLaf's own")
    void loadsDarkDefaults() {
        onEdt(() -> Appearance.install(ApplicationTheme.DARK));
        assertAll(
                () -> assertEquals(new Color(0x233E34), CalendarStyle.color(CalendarStyle.REMOTE_BACKGROUND)),
                () -> assertEquals(new Color(0x503C26), CalendarStyle.color(CalendarStyle.ON_SITE_BACKGROUND)),
                () -> assertEquals(new Color(0x21262E), CalendarStyle.color(CalendarStyle.NON_WORKING_DAY_BACKGROUND)),
                () -> assertEquals(new Color(0x282E38), CalendarStyle.color(CalendarStyle.PANEL_BACKGROUND)),
                () -> assertEquals(new Color(0x2563EB), CalendarStyle.color(CalendarStyle.ACCENT)),
                () -> assertEquals(new Color(0x60A5FA), CalendarStyle.color(CalendarStyle.WEEK_SELECTION_OUTLINE)),
                () -> assertEquals(new Color(0xF87171), CalendarStyle.color(CalendarStyle.TODAY_OUTLINE)),
                () -> assertEquals(new Color(0x1E222A), UIManager.getColor("Panel.background")),
                () -> assertEquals(new Color(0xE2E8F0), UIManager.getColor("Label.foreground")));
    }

    @ParameterizedTest(name = "{0}")
    @EnumSource(ApplicationTheme.class)
    @DisplayName("The overlays are translucent, so they tint the work-mode colors without hiding them")
    void overlaysAreTranslucent(ApplicationTheme theme) {
        onEdt(() -> Appearance.install(theme));
        assertAll(
                () -> assertTrue(CalendarStyle.color(CalendarStyle.WEEK_HOVER_FILL).getAlpha() < 64),
                () -> assertTrue(CalendarStyle.color(CalendarStyle.WEEK_SELECTION_FILL).getAlpha() < 64));
    }

    @Test
    @DisplayName("Installing again keeps the same values")
    void installIsRepeatable() {
        onEdt(() -> Appearance.install());
        Color first = CalendarStyle.color(CalendarStyle.REMOTE_BACKGROUND);
        onEdt(() -> Appearance.install());
        assertAll(
                () -> assertInstanceOf(FlatLightLaf.class, onEdt(UIManager::getLookAndFeel)),
                () -> assertEquals(first, CalendarStyle.color(CalendarStyle.REMOTE_BACKGROUND)));
    }

    @Test
    @DisplayName("Repeated installations register the theme resources only once")
    void repeatedInstallationsRegisterOneSource() {
        onEdt(() -> {
            Appearance.install(ApplicationTheme.LIGHT);
            Appearance.install(ApplicationTheme.DARK);
            Appearance.install(ApplicationTheme.LIGHT);
            Appearance.install(ApplicationTheme.LIGHT);
            // Had any installation added a second source, one removal would leave the defaults loaded.
            Appearance.unregisterDefaults();
            installWithoutApplicationDefaults();
        });
        assertThrows(IllegalStateException.class, CalendarStyle::requireDefaults);
    }

    @Test
    @DisplayName("Without the theme resources, the missing defaults are reported by name")
    void reportsMissingDefaults() {
        onEdt(() -> {
            Appearance.unregisterDefaults();
            installWithoutApplicationDefaults();
        });
        IllegalStateException failure = assertThrows(IllegalStateException.class, CalendarStyle::requireDefaults);
        assertAll(
                () -> assertTrue(failure.getMessage().contains(CalendarStyle.REMOTE_BACKGROUND), failure::getMessage),
                () -> assertTrue(failure.getMessage().contains("[style]Button.primary"), failure::getMessage));
    }

    @Test
    @DisplayName("Reading an undefined color or size fails with a clear message")
    void undefinedValuesFail() {
        onEdt(() -> Appearance.install());
        assertAll(
                () -> assertTrue(assertThrows(IllegalStateException.class,
                        () -> CalendarStyle.color("HybridWorkCalendar.undefined")).getMessage()
                        .contains("HybridWorkCalendar.undefined")),
                () -> assertThrows(IllegalStateException.class,
                        () -> CalendarStyle.size(CalendarStyle.REMOTE_BACKGROUND)));
    }

    // ---- Runtime change --------------------------------------------------------------------

    @Test
    @DisplayName("Changing the theme installs the new look and feel, then refreshes the components once")
    void changeThemeUpdatesLookAndFeel() {
        onEdt(() -> Appearance.install());
        List<Optional<ApplicationTheme>> refreshedWith = new ArrayList<>();
        boolean changed = onEdt(() -> Appearance.changeTheme(ApplicationTheme.DARK,
                () -> refreshedWith.add(Appearance.activeTheme())));
        assertAll(
                () -> assertTrue(changed),
                () -> assertInstanceOf(FlatDarkLaf.class, onEdt(UIManager::getLookAndFeel)),
                () -> assertEquals(List.of(Optional.of(ApplicationTheme.DARK)), refreshedWith),
                () -> assertEquals(new Color(0x233E34), CalendarStyle.color(CalendarStyle.REMOTE_BACKGROUND)));
    }

    @Test
    @DisplayName("Changing back to Light restores the light values")
    void changingBackRestoresLightValues() {
        onEdt(() -> Appearance.install());
        onEdt(() -> {
            Appearance.changeTheme(ApplicationTheme.DARK, () -> {
            });
            Appearance.changeTheme(ApplicationTheme.LIGHT, () -> {
            });
        });
        assertAll(
                () -> assertInstanceOf(FlatLightLaf.class, onEdt(UIManager::getLookAndFeel)),
                this::assertLightValues);
    }

    @Test
    @DisplayName("Repeated changes stay stable")
    void repeatedChangesAreStable() {
        onEdt(() -> Appearance.install());
        for (int round = 0; round < 10; round++) {
            ApplicationTheme theme = round % 2 == 0 ? ApplicationTheme.DARK : ApplicationTheme.LIGHT;
            assertTrue(onEdt(() -> Appearance.changeTheme(theme, () -> {
            })));
            assertEquals(Optional.of(theme), onEdt(Appearance::activeTheme));
            assertDoesNotThrow(CalendarStyle::requireDefaults);
        }
    }

    @ParameterizedTest(name = "{0}")
    @EnumSource(ApplicationTheme.class)
    @DisplayName("Choosing the active theme changes nothing and refreshes nothing")
    void choosingTheActiveThemeIsANoOp(ApplicationTheme theme) {
        onEdt(() -> Appearance.install(theme));
        LookAndFeel before = onEdt(UIManager::getLookAndFeel);
        AtomicInteger refreshes = new AtomicInteger();
        AtomicInteger installations = new AtomicInteger();
        boolean changed = onEdt(() -> Appearance.changeTheme(theme, refreshes::incrementAndGet,
                requested -> installations.incrementAndGet()));
        assertAll(
                () -> assertFalse(changed),
                () -> assertEquals(0, refreshes.get()),
                () -> assertEquals(0, installations.get()),
                () -> assertEquals(before, onEdt(UIManager::getLookAndFeel), "the same look and feel instance"));
    }

    @Test
    @DisplayName("A theme that fails to install is undone: the previous theme is installed and refreshed again")
    void failedChangeRestoresPreviousTheme() {
        onEdt(() -> Appearance.install());
        List<Optional<ApplicationTheme>> refreshedWith = new ArrayList<>();
        // Installs Dark and then fails, as an incomplete theme would after the look and feel is set.
        Consumer<ApplicationTheme> darkFails = theme -> {
            Appearance.install(theme);
            if (theme == ApplicationTheme.DARK) {
                throw new IllegalStateException("Simulated failure");
            }
        };
        ThemeChangeException failure = assertThrows(ThemeChangeException.class, () -> onEdt(() ->
                Appearance.changeTheme(ApplicationTheme.DARK, () -> refreshedWith.add(Appearance.activeTheme()),
                        darkFails)));
        assertAll(
                () -> assertEquals(ApplicationTheme.DARK, failure.getRequested()),
                () -> assertEquals(Optional.of(ApplicationTheme.LIGHT), failure.getRestored()),
                () -> assertTrue(failure.getMessage().contains("Dark"), failure::getMessage),
                () -> assertTrue(failure.getMessage().contains("Simulated failure"), failure::getMessage),
                () -> assertInstanceOf(FlatLightLaf.class, onEdt(UIManager::getLookAndFeel)),
                () -> assertEquals(List.of(Optional.of(ApplicationTheme.LIGHT)), refreshedWith),
                this::assertLightValues);
    }

    @Test
    @DisplayName("When the previous theme cannot be restored either, the failure says so")
    void unrecoverableChangeIsReported() {
        onEdt(() -> Appearance.install());
        AtomicInteger refreshes = new AtomicInteger();
        Consumer<ApplicationTheme> everythingFails = theme -> {
            throw new IllegalStateException("Simulated failure of " + theme);
        };
        ThemeChangeException failure = assertThrows(ThemeChangeException.class, () -> onEdt(() ->
                Appearance.changeTheme(ApplicationTheme.DARK, refreshes::incrementAndGet, everythingFails)));
        assertAll(
                () -> assertEquals(Optional.empty(), failure.getRestored()),
                () -> assertEquals(1, failure.getCause().getSuppressed().length, "the restore failure is kept"),
                () -> assertEquals(0, refreshes.get(), "nothing is refreshed with an unknown appearance"));
    }

    // ---- Helpers ---------------------------------------------------------------------------

    private void assertLightValues() {
        assertAll(
                () -> assertDoesNotThrow(CalendarStyle::requireDefaults),
                () -> assertEquals(new Color(0xDDF2E4), CalendarStyle.color(CalendarStyle.REMOTE_BACKGROUND)),
                () -> assertEquals(new Color(0xFFE7C2), CalendarStyle.color(CalendarStyle.ON_SITE_BACKGROUND)),
                () -> assertEquals(new Color(0xEDF0F3), CalendarStyle.color(CalendarStyle.NON_WORKING_DAY_BACKGROUND)),
                () -> assertEquals(new Color(0x2563EB), CalendarStyle.color(CalendarStyle.ACCENT)),
                () -> assertEquals(new Color(0x2563EB), CalendarStyle.color(CalendarStyle.WEEK_SELECTION_OUTLINE)),
                () -> assertEquals(new Color(0xDC2626), CalendarStyle.color(CalendarStyle.TODAY_OUTLINE)),
                // FlatLaf base colors overridden by the theme file.
                () -> assertEquals(new Color(0xF5F7FA), UIManager.getColor("Panel.background")),
                () -> assertEquals(new Color(0x1F2937), UIManager.getColor("Label.foreground")));
    }

    private static void installWithoutApplicationDefaults() {
        try {
            UIManager.setLookAndFeel(new FlatLightLaf());
        } catch (UnsupportedLookAndFeelException exception) {
            throw new IllegalStateException(exception);
        }
    }

    private static Properties loadThemeResource(String fileName) throws IOException {
        try (InputStream input = Appearance.class.getResourceAsStream(THEME_FOLDER + fileName)) {
            assertNotNull(input, fileName + " is missing");
            Properties properties = new Properties();
            properties.load(input);
            return properties;
        }
    }

    private static Set<String> applicationKeys(Properties properties) {
        Set<String> keys = new TreeSet<>();
        for (String key : properties.stringPropertyNames()) {
            if (key.startsWith(APPLICATION_PREFIX)) {
                keys.add(key);
            }
        }
        return keys;
    }
}
