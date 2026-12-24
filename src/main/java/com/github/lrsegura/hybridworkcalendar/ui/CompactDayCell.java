package com.github.lrsegura.hybridworkcalendar.ui;

import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Insets;
import java.time.LocalDate;
import java.util.Objects;

import javax.swing.JLabel;
import javax.swing.SwingConstants;
import javax.swing.border.Border;

import com.formdev.flatlaf.FlatClientProperties;
import com.formdev.flatlaf.ui.FlatLineBorder;
import com.github.lrsegura.hybridworkcalendar.domain.CalendarMonth;
import com.github.lrsegura.hybridworkcalendar.domain.WorkMode;
import com.github.lrsegura.hybridworkcalendar.i18n.Messages;

/**
 * One slot of a miniature month in the annual view: either a date of that month, shown as its day
 * number on the color of its work mode, or an empty placeholder for a slot that belongs to an
 * adjacent month. A placeholder has no date, color, outline, tooltip or accessible name, so each
 * real date of the year appears exactly once.
 *
 * <p>The full description of a date (its work mode, or that it is a non-working day or that no
 * cycle is active) is its tooltip and accessible name; the cell itself only shows the number, so
 * the year is not filled with repeated mode labels. Cells are not focusable and react to nothing:
 * the annual view has no day or week selection.
 */
final class CompactDayCell extends JLabel {

    /**
     * Space between the cell edge and its number, the outline included; FlatLaf scales it. There
     * is none above and below: the line height of the font already leaves room for the outlines
     * around the digits, which keeps the twelve months within the usual window height.
     */
    private static final Insets PADDING = new Insets(0, 3, 0, 3);
    private static final float REGULAR_OUTLINE_WIDTH = 1f;
    private static final float TODAY_OUTLINE_WIDTH = 2f;
    /** The widest day number, measured in bold so that marking today never widens a cell. */
    private static final String WIDEST_NUMBER = "30";
    /** In English, as tests read it; the cell shows it in the language of its messages. */
    static final String NO_ACTIVE_CYCLE = "No active cycle";

    // The three borders have the same insets, so marking today or blanking a cell never shifts the
    // grid. They hold theme colors, so they are created again when the theme changes.
    private Border regularBorder;
    private Border todayBorder;
    private Border placeholderBorder;

    private LocalDate date;
    private boolean today;
    private WorkMode workMode;
    private Messages messages = Messages.english();

    CompactDayCell() {
        super("", SwingConstants.CENTER);
        // Days are not Tab stops: only the twelve month headings are.
        setFocusable(false);
        createBorders();
        showPlaceholder();
    }

    /**
     * Shows a date of the month in this cell.
     *
     * @param date     the date
     * @param today    whether it is the current system date
     * @param workMode its work mode, or null for a non-working day or when no cycle is active
     * @throws IllegalArgumentException if a work mode is given for a weekend
     */
    void showDate(LocalDate date, boolean today, WorkMode workMode) {
        this.date = Objects.requireNonNull(date, "Date must not be null.");
        if (workMode != null && CalendarMonth.isWeekend(date)) {
            throw new IllegalArgumentException("Weekends have no work mode: " + date + ".");
        }
        this.today = today;
        this.workMode = workMode;
        setText(Integer.toString(date.getDayOfMonth()));
        putClientProperty(FlatClientProperties.STYLE_CLASS,
                today ? CalendarStyle.STYLE_COMPACT_TODAY_NUMBER : CalendarStyle.STYLE_COMPACT_DAY_NUMBER);
        applyDescription();
        applyThemeColors();
    }

    /** Shows the description of the date in another language, keeping the date and its work mode. */
    void applyLanguage(Messages messages) {
        this.messages = Objects.requireNonNull(messages, "Messages must not be null.");
        if (date != null) {
            applyDescription();
        }
    }

    private void applyDescription() {
        String description = DayCell.describe(date, workMode, today, messages.text("cycle.none"), messages);
        setToolTipText(description);
        getAccessibleContext().setAccessibleName(description);
    }

    /** Leaves this slot empty: it belongs to an adjacent month, whose own panel shows that date. */
    void showPlaceholder() {
        date = null;
        today = false;
        workMode = null;
        setText("");
        putClientProperty(FlatClientProperties.STYLE_CLASS, CalendarStyle.STYLE_COMPACT_DAY_NUMBER);
        setToolTipText(null);
        getAccessibleContext().setAccessibleName(null);
        applyThemeColors();
    }

    /** Takes the colors and outlines of the installed theme, keeping the date and its work mode. */
    void refreshTheme() {
        createBorders();
        applyThemeColors();
    }

    private void createBorders() {
        int arc = CalendarStyle.size(CalendarStyle.COMPACT_CELL_ARC);
        // A negative arc makes FlatLaf take the corners of the background from the outline: rounded
        // like it for a date, none for a placeholder. A positive arc would fill the rounded
        // background even when the label is not opaque, so a placeholder would keep the color of
        // the date it showed before.
        putClientProperty(FlatClientProperties.STYLE, "arc: -1");
        regularBorder = new FlatLineBorder(PADDING, CalendarStyle.color(CalendarStyle.CELL_BORDER),
                REGULAR_OUTLINE_WIDTH, arc);
        todayBorder = new FlatLineBorder(PADDING, CalendarStyle.color(CalendarStyle.TODAY_OUTLINE),
                TODAY_OUTLINE_WIDTH, arc);
        placeholderBorder = CalendarStyle.padding(PADDING.top, PADDING.left, PADDING.bottom, PADDING.right);
    }

    private void applyThemeColors() {
        if (date == null) {
            setOpaque(false);
            setBorder(placeholderBorder);
            return;
        }
        boolean nonWorking = CalendarMonth.isWeekend(date);
        setOpaque(true);
        setBackground(backgroundColor(nonWorking));
        setForeground(CalendarStyle.color(nonWorking ? CalendarStyle.NON_WORKING_DAY_TEXT : CalendarStyle.DAY_TEXT));
        setBorder(today ? todayBorder : regularBorder);
    }

    private Color backgroundColor(boolean nonWorking) {
        if (nonWorking) {
            return CalendarStyle.color(CalendarStyle.NON_WORKING_DAY_BACKGROUND);
        }
        return workMode == null ? CalendarStyle.color(CalendarStyle.WORKING_DAY_BACKGROUND)
                : DayCell.modeBackground(workMode);
    }

    /**
     * FlatLaf line borders are UI resources, which updating the UI replaces with the label default
     * (none); the cell keeps its own outline and padding.
     */
    @Override
    public void updateUI() {
        super.updateUI();
        // Null while the label constructor runs, before the borders exist.
        if (regularBorder != null) {
            setBorder(date == null ? placeholderBorder : today ? todayBorder : regularBorder);
        }
    }

    /**
     * As large as the widest bold number, whatever this cell shows, so that every slot of every
     * month has the same size and a placeholder takes as much room as a date.
     */
    @Override
    public Dimension getPreferredSize() {
        if (isPreferredSizeSet()) {
            return super.getPreferredSize();
        }
        Font font = getFont();
        FontMetrics metrics = getFontMetrics(font.deriveFont(Font.BOLD));
        Insets insets = getInsets();
        return new Dimension(metrics.stringWidth(WIDEST_NUMBER) + insets.left + insets.right,
                metrics.getHeight() + insets.top + insets.bottom);
    }

    @Override
    public Dimension getMinimumSize() {
        return isMinimumSizeSet() ? super.getMinimumSize() : getPreferredSize();
    }

    /** The date shown, or null for a placeholder. */
    LocalDate getDate() {
        return date;
    }

    boolean isPlaceholder() {
        return date == null;
    }

    boolean isToday() {
        return today;
    }

    WorkMode getWorkMode() {
        return workMode;
    }

    boolean isNonWorkingDay() {
        return date != null && CalendarMonth.isWeekend(date);
    }
}
