package com.github.lrsegura.hybridworkcalendar.ui;

import java.awt.Color;
import java.util.List;
import java.util.stream.Stream;

import javax.swing.UIManager;
import javax.swing.border.Border;
import javax.swing.border.EmptyBorder;
import javax.swing.plaf.UIResource;

import com.formdev.flatlaf.util.UIScale;

/**
 * Colors and sizes of the application, read from the UI defaults that {@link Appearance}
 * installs. The values themselves live in the theme resources ({@code ui/theme/*.properties}),
 * so this class holds only their keys and the names the code uses for them.
 *
 * <p>Values are read when they are needed, on the Event Dispatch Thread, so they always match
 * the installed look and feel; nothing is cached, and components read them again when the theme
 * changes. Sizes are returned unscaled; custom painting and layout gaps scale them with
 * {@link #scale(int)} and {@link #padding(int, int, int, int)}, while FlatLaf scales its own
 * borders and fonts.
 *
 * <p>Colors and borders returned here are not UI resources. Swing replaces UI resources with
 * the theme defaults whenever a component's UI is updated, which would drop the calendar colors
 * and the padding of the panels; values set by the application are kept and refreshed by it.
 */
final class CalendarStyle {

    private static final String PREFIX = "HybridWorkCalendar.";

    // ---- Calendar -----------------------------------------------------------------------

    static final String WORKING_DAY_BACKGROUND = PREFIX + "workingDayBackground";
    static final String NON_WORKING_DAY_BACKGROUND = PREFIX + "nonWorkingDayBackground";
    /** A Monday to Friday before the current date (RF-25), and the number of any past date. */
    static final String PAST_DAY_BACKGROUND = PREFIX + "pastDayBackground";
    static final String PAST_DAY_TEXT = PREFIX + "pastDayForeground";
    static final String REMOTE_BACKGROUND = PREFIX + "remoteBackground";
    static final String ON_SITE_BACKGROUND = PREFIX + "onSiteBackground";
    static final String CELL_BORDER = PREFIX + "cellBorderColor";

    static final String DAY_TEXT = PREFIX + "dayForeground";
    static final String NON_WORKING_DAY_TEXT = PREFIX + "nonWorkingDayForeground";
    static final String ADJACENT_MONTH_DAY_TEXT = PREFIX + "adjacentMonthDayForeground";
    static final String ADJACENT_MONTH_NON_WORKING_DAY_TEXT = PREFIX + "adjacentMonthNonWorkingDayForeground";
    static final String MODE_TEXT = PREFIX + "workModeForeground";
    static final String ADJACENT_MONTH_MODE_TEXT = PREFIX + "adjacentMonthWorkModeForeground";
    static final String DAY_NAME_TEXT = PREFIX + "dayNameForeground";
    static final String WEEKEND_DAY_NAME_TEXT = PREFIX + "weekendDayNameForeground";

    static final String TODAY_OUTLINE = PREFIX + "todayOutlineColor";
    static final String WEEK_SELECTION_OUTLINE = PREFIX + "weekSelectionOutlineColor";
    static final String WEEK_SELECTION_FILL = PREFIX + "weekSelectionBackground";
    static final String WEEK_HOVER_FILL = PREFIX + "weekHoverBackground";
    static final String WEEK_FOCUS_OUTLINE = PREFIX + "weekFocusOutlineColor";

    /** The strip of vacation days and days off, the holiday diamond (RF-17) and the company day square (RF-22). */
    static final String VACATION_MARK = PREFIX + "vacationMarkColor";
    static final String HOLIDAY_MARK = PREFIX + "holidayMarkColor";
    static final String COMPANY_DAY_MARK = PREFIX + "companyDayMarkColor";

    // ---- Settings and status ------------------------------------------------------------
    // Some of these colors are only referenced by the style classes; they are listed so that
    // every theme is checked for them.

    static final String ACCENT = PREFIX + "accentColor";
    static final String ACCENT_HOVER = PREFIX + "accentHoverColor";
    static final String ACCENT_PRESSED = PREFIX + "accentPressedColor";
    static final String PRIMARY_BUTTON_TEXT = PREFIX + "primaryButtonForeground";
    static final String PRIMARY_BUTTON_FOCUS = PREFIX + "primaryButtonFocusColor";
    static final String PANEL_BACKGROUND = PREFIX + "panelBackground";
    static final String SUBTLE_BORDER = PREFIX + "subtleBorderColor";
    static final String READ_ONLY_FIELD_BACKGROUND = PREFIX + "readOnlyFieldBackground";
    static final String SECONDARY_TEXT = PREFIX + "secondaryForeground";
    static final String ACTIVE_CYCLE_INDICATOR = PREFIX + "activeCycleColor";
    static final String NO_CYCLE_INDICATOR = PREFIX + "noCycleColor";
    static final String STATUS_INFO_TEXT = PREFIX + "statusForeground";
    static final String STATUS_ERROR_TEXT = PREFIX + "statusErrorForeground";

    // ---- Sizes (unscaled pixels) --------------------------------------------------------

    static final String CONTROL_MINIMUM_HEIGHT = PREFIX + "controlMinimumHeight";
    static final String CELL_ARC = PREFIX + "cellArc";
    static final String WEEK_ARC = PREFIX + "weekArc";
    static final String COMPACT_CELL_ARC = PREFIX + "compactCellArc";

    // ---- Style classes defined in the theme resources -----------------------------------

    static final String STYLE_SECTION = "section";
    static final String STYLE_TOOLBAR_SECTION = "toolbarSection";
    static final String STYLE_READ_ONLY_FIELD = "readOnlyField";
    static final String STYLE_CYCLE_WEEKS = "cycleWeeks";
    static final String STYLE_PRIMARY_BUTTON = "primary";
    static final String STYLE_SECONDARY_BUTTON = "secondary";
    static final String STYLE_MONTH_ARROW = "monthArrow";
    static final String STYLE_FIELD_CAPTION = "fieldCaption";
    static final String STYLE_ACTIVE_CYCLE = "activeCycle";
    static final String STYLE_MONTH_TITLE = "monthTitle";
    static final String STYLE_DAY_NAME = "dayName";
    static final String STYLE_DAY_NUMBER = "dayNumber";
    static final String STYLE_TODAY_NUMBER = "todayNumber";
    static final String STYLE_WORK_MODE = "workMode";
    static final String STYLE_LEGEND = "legend";
    static final String STYLE_VIEW_TOGGLE = "viewToggle";
    static final String STYLE_MONTH_HEADING = "monthHeading";
    static final String STYLE_COMPACT_DAY_NAME = "compactDayName";
    static final String STYLE_COMPACT_DAY_NUMBER = "compactDayNumber";
    static final String STYLE_COMPACT_TODAY_NUMBER = "compactTodayNumber";
    static final String STYLE_ABOUT_TITLE = "aboutTitle";
    static final String STYLE_ABOUT_SECONDARY = "aboutSecondary";
    static final String STYLE_ABOUT_BADGE = "aboutBadge";
    static final String STYLE_ABOUT_SECTION = "aboutSection";
    static final String STYLE_OPTIONS_HEADING = "optionsHeading";
    static final String STYLE_OPTIONS_HINT = "optionsHint";

    private static final List<String> COLOR_KEYS = List.of(
            WORKING_DAY_BACKGROUND, NON_WORKING_DAY_BACKGROUND, PAST_DAY_BACKGROUND, PAST_DAY_TEXT, REMOTE_BACKGROUND,
            ON_SITE_BACKGROUND,
            CELL_BORDER, DAY_TEXT, NON_WORKING_DAY_TEXT, ADJACENT_MONTH_DAY_TEXT,
            ADJACENT_MONTH_NON_WORKING_DAY_TEXT, MODE_TEXT, ADJACENT_MONTH_MODE_TEXT, DAY_NAME_TEXT,
            WEEKEND_DAY_NAME_TEXT, TODAY_OUTLINE, WEEK_SELECTION_OUTLINE, WEEK_SELECTION_FILL,
            WEEK_HOVER_FILL, WEEK_FOCUS_OUTLINE, VACATION_MARK, HOLIDAY_MARK, COMPANY_DAY_MARK, ACCENT, ACCENT_HOVER, ACCENT_PRESSED, PRIMARY_BUTTON_TEXT,
            PRIMARY_BUTTON_FOCUS, PANEL_BACKGROUND, SUBTLE_BORDER, READ_ONLY_FIELD_BACKGROUND, SECONDARY_TEXT,
            ACTIVE_CYCLE_INDICATOR, NO_CYCLE_INDICATOR, STATUS_INFO_TEXT, STATUS_ERROR_TEXT);
    private static final List<String> SIZE_KEYS = List.of(CONTROL_MINIMUM_HEIGHT, CELL_ARC, WEEK_ARC, COMPACT_CELL_ARC);
    private static final List<String> STYLE_CLASS_KEYS = List.of(
            "[style]Panel." + STYLE_SECTION, "[style]Panel." + STYLE_TOOLBAR_SECTION,
            "[style]Panel." + STYLE_READ_ONLY_FIELD, "[style]Spinner." + STYLE_CYCLE_WEEKS,
            "[style]Button." + STYLE_PRIMARY_BUTTON, "[style]Button." + STYLE_SECONDARY_BUTTON,
            "[style]Button." + STYLE_MONTH_ARROW, "[style]Label." + STYLE_FIELD_CAPTION,
            "[style]Label." + STYLE_ACTIVE_CYCLE,
            "[style]Label." + STYLE_MONTH_TITLE, "[style]Label." + STYLE_DAY_NAME,
            "[style]Label." + STYLE_DAY_NUMBER, "[style]Label." + STYLE_TODAY_NUMBER,
            "[style]Label." + STYLE_WORK_MODE, "[style]Label." + STYLE_LEGEND,
            "[style]ToggleButton." + STYLE_VIEW_TOGGLE, "[style]Button." + STYLE_MONTH_HEADING,
            "[style]Label." + STYLE_COMPACT_DAY_NAME, "[style]Label." + STYLE_COMPACT_DAY_NUMBER,
            "[style]Label." + STYLE_COMPACT_TODAY_NUMBER, "[style]Label." + STYLE_ABOUT_TITLE,
            "[style]Label." + STYLE_ABOUT_SECONDARY, "[style]Label." + STYLE_ABOUT_BADGE,
            "[style]Button." + STYLE_ABOUT_SECTION, "[style]Label." + STYLE_OPTIONS_HEADING,
            "[style]Label." + STYLE_OPTIONS_HINT);

    private CalendarStyle() {
    }

    /**
     * Returns a color of the application theme.
     *
     * @param key one of the color keys of this class
     * @throws IllegalStateException if the theme does not define it
     */
    static Color color(String key) {
        Color color = UIManager.getColor(key);
        if (color == null) {
            throw new IllegalStateException("The application theme does not define the color " + key + ".");
        }
        return color instanceof UIResource ? new Color(color.getRGB(), true) : color;
    }

    /**
     * Returns empty space around a component, in unscaled pixels scaled for the display. Negative
     * values are allowed; they cancel the outer gaps of a layout.
     */
    static Border padding(int top, int left, int bottom, int right) {
        return new EmptyBorder(UIScale.scale(top), UIScale.scale(left), UIScale.scale(bottom), UIScale.scale(right));
    }

    /**
     * Returns a size of the application theme, in unscaled pixels.
     *
     * @param key one of the size keys of this class
     * @throws IllegalStateException if the theme does not define it
     */
    static int size(String key) {
        if (!(UIManager.get(key) instanceof Integer size)) {
            throw new IllegalStateException("The application theme does not define the size " + key + ".");
        }
        return size;
    }

    /** Scales a size in pixels for the display, as FlatLaf scales its own sizes. */
    static int scale(int pixels) {
        return UIScale.scale(pixels);
    }

    /** Scales a stroke width or other fractional size for the display. */
    static float scale(float pixels) {
        return UIScale.scale(pixels);
    }

    /**
     * Checks that the application theme is installed completely, so that a missing or damaged
     * theme resource is reported at startup instead of when a component is first painted.
     *
     * @throws IllegalStateException naming the missing keys
     */
    static void requireDefaults() {
        List<String> missing = Stream.of(
                        COLOR_KEYS.stream().filter(key -> UIManager.getColor(key) == null),
                        SIZE_KEYS.stream().filter(key -> !(UIManager.get(key) instanceof Integer)),
                        STYLE_CLASS_KEYS.stream().filter(key -> !(UIManager.get(key) instanceof String)))
                .flatMap(keys -> keys)
                .toList();
        if (!missing.isEmpty()) {
            throw new IllegalStateException("The application theme is incomplete; missing: "
                    + String.join(", ", missing) + ".");
        }
    }
}
