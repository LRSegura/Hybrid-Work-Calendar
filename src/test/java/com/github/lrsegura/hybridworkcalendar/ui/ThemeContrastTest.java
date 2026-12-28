package com.github.lrsegura.hybridworkcalendar.ui;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static com.github.lrsegura.hybridworkcalendar.ui.SwingTestSupport.onEdt;

import java.awt.Color;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import javax.swing.LookAndFeel;
import javax.swing.UIManager;
import javax.swing.UnsupportedLookAndFeelException;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

/**
 * WCAG contrast of the colors each theme actually loads, measured on the backgrounds they are
 * painted on, the translucent week overlays included.
 *
 * <p>Targets: 4.5:1 for text; 3:1 for the outlines and indicators that carry meaning, and for the
 * adjacent-month dates, which both themes dim on purpose so the visible month stands out.
 */
class ThemeContrastTest {

    private static final double TEXT = 4.5;
    private static final double DIMMED_TEXT = 3.0;
    private static final double INDICATOR = 3.0;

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

    @ParameterizedTest(name = "{0}")
    @EnumSource(ApplicationTheme.class)
    @DisplayName("Past dates (RF-25) can be read, and are neither a weekend nor a day that can be chosen")
    void pastDates(ApplicationTheme theme) {
        onEdt(() -> Appearance.install(theme));
        List<String> failures = new ArrayList<>();
        check(failures, CalendarStyle.PAST_DAY_TEXT, color(CalendarStyle.PAST_DAY_BACKGROUND), "past day", TEXT);
        check(failures, CalendarStyle.TODAY_OUTLINE, color(CalendarStyle.PAST_DAY_BACKGROUND), "past day", INDICATOR);
        for (String other : List.of(CalendarStyle.WORKING_DAY_BACKGROUND, CalendarStyle.NON_WORKING_DAY_BACKGROUND)) {
            if (color(other).equals(color(CalendarStyle.PAST_DAY_BACKGROUND))) {
                failures.add("A past day looks like " + shortName(other));
            }
        }
        assertTrue(failures.isEmpty(), () -> String.join("\n", failures));
    }

    @ParameterizedTest(name = "{0}")
    @EnumSource(ApplicationTheme.class)
    @DisplayName("Calendar texts and outlines keep their contrast on every cell background and overlay")
    void calendarContrast(ApplicationTheme theme) {
        onEdt(() -> Appearance.install(theme));
        List<String> failures = new ArrayList<>();
        for (String cellKey : List.of(CalendarStyle.WORKING_DAY_BACKGROUND, CalendarStyle.REMOTE_BACKGROUND,
                CalendarStyle.ON_SITE_BACKGROUND, CalendarStyle.NON_WORKING_DAY_BACKGROUND)) {
            boolean nonWorking = cellKey.equals(CalendarStyle.NON_WORKING_DAY_BACKGROUND);
            boolean workMode = cellKey.equals(CalendarStyle.REMOTE_BACKGROUND)
                    || cellKey.equals(CalendarStyle.ON_SITE_BACKGROUND);
            for (String overlayKey : new String[] {null, CalendarStyle.WEEK_HOVER_FILL, CalendarStyle.WEEK_SELECTION_FILL}) {
                Color cell = color(cellKey);
                Color background = overlayKey == null ? cell : over(color(overlayKey), cell);
                String where = shortName(cellKey) + (overlayKey == null ? "" : " + " + shortName(overlayKey));
                if (nonWorking) {
                    check(failures, CalendarStyle.NON_WORKING_DAY_TEXT, background, where, TEXT);
                    check(failures, CalendarStyle.ADJACENT_MONTH_NON_WORKING_DAY_TEXT, background, where, DIMMED_TEXT);
                } else {
                    check(failures, CalendarStyle.DAY_TEXT, background, where, TEXT);
                    check(failures, CalendarStyle.ADJACENT_MONTH_DAY_TEXT, background, where, DIMMED_TEXT);
                }
                if (workMode) {
                    check(failures, CalendarStyle.MODE_TEXT, background, where, TEXT);
                    check(failures, CalendarStyle.ADJACENT_MONTH_MODE_TEXT, background, where, DIMMED_TEXT);
                }
                check(failures, CalendarStyle.TODAY_OUTLINE, background, where, INDICATOR);
                check(failures, CalendarStyle.WEEK_SELECTION_OUTLINE, background, where, INDICATOR);
                check(failures, CalendarStyle.VACATION_MARK, background, where, INDICATOR);
                check(failures, CalendarStyle.HOLIDAY_MARK, background, where, INDICATOR);
                check(failures, CalendarStyle.COMPANY_DAY_MARK, background, where, INDICATOR);
            }
        }
        // The week outline and the focus outline are also drawn in the gaps between the cells.
        Color calendarBackground = UIManager.getColor("Panel.background");
        check(failures, CalendarStyle.WEEK_SELECTION_OUTLINE, calendarBackground, "calendar background", INDICATOR);
        check(failures, CalendarStyle.WEEK_FOCUS_OUTLINE, calendarBackground, "calendar background", INDICATOR);
        check(failures, CalendarStyle.DAY_NAME_TEXT, calendarBackground, "calendar background", TEXT);
        check(failures, CalendarStyle.WEEKEND_DAY_NAME_TEXT, calendarBackground, "calendar background", TEXT);
        // The legend sits on the window background.
        check(failures, CalendarStyle.VACATION_MARK, calendarBackground, "legend", INDICATOR);
        check(failures, CalendarStyle.HOLIDAY_MARK, calendarBackground, "legend", INDICATOR);
        check(failures, CalendarStyle.COMPANY_DAY_MARK, calendarBackground, "legend", INDICATOR);
        check(failures, CalendarStyle.SECONDARY_TEXT, calendarBackground, "legend", TEXT);
        assertTrue(failures.isEmpty(), theme + ": " + String.join("; ", failures));
    }

    @ParameterizedTest(name = "{0}")
    @EnumSource(ApplicationTheme.class)
    @DisplayName("Settings texts, messages, indicators and the primary button keep their contrast")
    void settingsContrast(ApplicationTheme theme) {
        onEdt(() -> Appearance.install(theme));
        List<String> failures = new ArrayList<>();
        Color panel = color(CalendarStyle.PANEL_BACKGROUND);
        Color readOnlyField = color(CalendarStyle.READ_ONLY_FIELD_BACKGROUND);
        Color labelText = UIManager.getColor("Label.foreground");
        check(failures, "Label.foreground", labelText, panel, "section", TEXT);
        check(failures, CalendarStyle.SECONDARY_TEXT, panel, "section", TEXT);
        check(failures, "Label.foreground", labelText, readOnlyField, "selected week field", TEXT);
        check(failures, CalendarStyle.SECONDARY_TEXT, readOnlyField, "selected week field", TEXT);
        check(failures, CalendarStyle.STATUS_INFO_TEXT, panel, "section", TEXT);
        check(failures, CalendarStyle.STATUS_ERROR_TEXT, panel, "section", TEXT);
        check(failures, CalendarStyle.ACTIVE_CYCLE_INDICATOR, panel, "section", INDICATOR);
        check(failures, CalendarStyle.NO_CYCLE_INDICATOR, panel, "section", INDICATOR);
        for (String buttonKey : List.of(CalendarStyle.ACCENT, CalendarStyle.ACCENT_HOVER, CalendarStyle.ACCENT_PRESSED)) {
            check(failures, CalendarStyle.PRIMARY_BUTTON_TEXT, color(buttonKey), shortName(buttonKey), TEXT);
        }
        assertTrue(failures.isEmpty(), theme + ": " + String.join("; ", failures));
    }

    private static void check(List<String> failures, String foregroundKey, Color background, String where,
            double target) {
        check(failures, foregroundKey, color(foregroundKey), background, where, target);
    }

    private static void check(List<String> failures, String foregroundName, Color foreground, Color background,
            String where, double target) {
        double ratio = contrast(foreground, background);
        if (ratio < target) {
            failures.add(String.format(Locale.ROOT, "%s on %s is %.2f:1, below %.1f:1",
                    shortName(foregroundName), where, ratio, target));
        }
    }

    private static Color color(String key) {
        return CalendarStyle.color(key);
    }

    /** The color seen when a translucent overlay is painted on an opaque background. */
    private static Color over(Color overlay, Color background) {
        double alpha = overlay.getAlpha() / 255.0;
        return new Color(
                (int) Math.round(alpha * overlay.getRed() + (1 - alpha) * background.getRed()),
                (int) Math.round(alpha * overlay.getGreen() + (1 - alpha) * background.getGreen()),
                (int) Math.round(alpha * overlay.getBlue() + (1 - alpha) * background.getBlue()));
    }

    /** WCAG 2 contrast ratio between two opaque colors. */
    static double contrast(Color first, Color second) {
        double lighter = Math.max(luminance(first), luminance(second));
        double darker = Math.min(luminance(first), luminance(second));
        return (lighter + 0.05) / (darker + 0.05);
    }

    private static double luminance(Color color) {
        return 0.2126 * channel(color.getRed()) + 0.7152 * channel(color.getGreen()) + 0.0722 * channel(color.getBlue());
    }

    private static double channel(int value) {
        double srgb = value / 255.0;
        return srgb <= 0.04045 ? srgb / 12.92 : Math.pow((srgb + 0.055) / 1.055, 2.4);
    }

    private static String shortName(String key) {
        return key.startsWith("HybridWorkCalendar.") ? key.substring("HybridWorkCalendar.".length()) : key;
    }
}
