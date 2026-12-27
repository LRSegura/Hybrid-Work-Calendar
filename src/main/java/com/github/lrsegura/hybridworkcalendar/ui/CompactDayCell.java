package com.github.lrsegura.hybridworkcalendar.ui;

import java.awt.Color;
import java.awt.BasicStroke;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Insets;
import java.awt.RenderingHints;
import java.awt.geom.RoundRectangle2D;
import java.time.LocalDate;
import java.util.Objects;

import javax.swing.JLabel;
import javax.swing.SwingConstants;
import javax.swing.border.Border;

import com.formdev.flatlaf.FlatClientProperties;
import com.formdev.flatlaf.ui.FlatLineBorder;
import com.github.lrsegura.hybridworkcalendar.domain.CalendarMonth;
import com.github.lrsegura.hybridworkcalendar.domain.CalendarOverlay.DayStatus;
import com.github.lrsegura.hybridworkcalendar.domain.PlanningHorizon.DayPhase;
import com.github.lrsegura.hybridworkcalendar.domain.WorkMode;
import com.github.lrsegura.hybridworkcalendar.i18n.Messages;

/**
 * One slot of a miniature month in the annual view: either a date of that month, shown as its day
 * number on the color of its work mode, or an empty placeholder for a slot that belongs to an
 * adjacent month. A placeholder has no date, color, outline, tooltip or accessible name, so each
 * real date of the year appears exactly once.
 *
 * <p>The full description of a date (its work mode, or that it is a non-working day or that no
 * schedule is active) is its tooltip and accessible name; the cell itself only shows the number, so
 * the year is not filled with repeated mode labels. The marks of a holiday, a vacation day or a day
 * off are small, and named in the description too. Cells are not focusable: in the vacation planner
 * {@link AnnualCalendarPanel} handles the pointer and the keyboard for all of them, and tells each
 * which {@link Highlight} to show.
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
    private DayPhase phase = DayPhase.OPEN;
    /** Whether the description of a working day without a work mode says that no cycle is active. */
    private boolean noSchedule;
    private DayStatus status = DayStatus.NONE;
    private Highlight highlight = Highlight.NONE;
    private Messages messages = Messages.english();

    /**
     * How the interaction with the dates shows on a cell.
     *
     * @param hovered        the date, or its week while weeks are selected, is under the pointer
     * @param selected       the date is the chosen vacation start, which the cell outlines
     * @param inSelectedWeek the date belongs to the selected week, which {@link CompactMonthPanel}
     *                       outlines as one row
     * @param focused        the date has the keyboard focus
     */
    record Highlight(boolean hovered, boolean selected, boolean inSelectedWeek, boolean focused) {

        static final Highlight NONE = new Highlight(false, false, false, false);
    }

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
     * @param date       the date
     * @param today      whether it is the current system date
     * @param workMode   its work mode, or null for a non-working day or when no hybrid cycle assigns one
     * @param phase      whether the date is past, before the cycle or neither
     * @param noSchedule whether there is no active schedule at all, which the description then
     *                   says; one that is not hybrid (RF-18) shows no work mode and needs no such note
     * @throws IllegalArgumentException if a work mode is given for a weekend
     */
    void showDate(LocalDate date, boolean today, WorkMode workMode, DayPhase phase, boolean noSchedule) {
        this.date = Objects.requireNonNull(date, "Date must not be null.");
        if (workMode != null && CalendarMonth.isWeekend(date)) {
            throw new IllegalArgumentException("Weekends have no work mode: " + date + ".");
        }
        this.today = today;
        this.workMode = workMode;
        this.phase = Objects.requireNonNull(phase, "Phase must not be null.");
        this.noSchedule = noSchedule;
        setText(Integer.toString(date.getDayOfMonth()));
        putClientProperty(FlatClientProperties.STYLE_CLASS,
                today ? CalendarStyle.STYLE_COMPACT_TODAY_NUMBER : CalendarStyle.STYLE_COMPACT_DAY_NUMBER);
        applyDescription();
        applyThemeColors();
    }

    /** Marks the date as a holiday, company day off, vacation day or day off, or as none of them. */
    void showStatus(DayStatus status) {
        this.status = Objects.requireNonNull(status, "Status must not be null.");
        if (date != null) {
            applyDescription();
        }
        repaint();
    }

    void setHighlight(Highlight highlight) {
        if (!highlight.equals(this.highlight)) {
            boolean weekChanged = highlight.inSelectedWeek() != this.highlight.inSelectedWeek();
            this.highlight = highlight;
            if (weekChanged && getParent() != null) {
                // The outline of the week also takes the gaps around the cell.
                getParent().repaint();
            } else {
                repaint();
            }
        }
    }

    /** Paints the outline of today again, over that of the selected week, in the coordinates of the cell. */
    void paintTodayOutline(Graphics graphics) {
        todayBorder.paintBorder(this, graphics, 0, 0, getWidth(), getHeight());
    }

    /** Shows the description of the date in another language, keeping the date and its work mode. */
    void applyLanguage(Messages messages) {
        this.messages = Objects.requireNonNull(messages, "Messages must not be null.");
        if (date != null) {
            applyDescription();
        }
    }

    private void applyDescription() {
        String description = DayCell.describe(date, workMode, phase, today, noSchedule ? messages.text("cycle.none") : null,
                status, messages);
        setToolTipText(description);
        getAccessibleContext().setAccessibleName(description);
    }

    /** Leaves this slot empty: it belongs to an adjacent month, whose own panel shows that date. */
    void showPlaceholder() {
        date = null;
        today = false;
        workMode = null;
        phase = DayPhase.OPEN;
        noSchedule = false;
        status = DayStatus.NONE;
        highlight = Highlight.NONE;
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
        setForeground(CalendarStyle.color(isPast() ? CalendarStyle.PAST_DAY_TEXT
                : nonWorking ? CalendarStyle.NON_WORKING_DAY_TEXT : CalendarStyle.DAY_TEXT));
        setBorder(today ? todayBorder : regularBorder);
    }

    private Color backgroundColor(boolean nonWorking) {
        if (nonWorking) {
            return CalendarStyle.color(CalendarStyle.NON_WORKING_DAY_BACKGROUND);
        }
        if (isPast()) {
            return CalendarStyle.color(CalendarStyle.PAST_DAY_BACKGROUND);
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

    @Override
    protected void paintComponent(Graphics graphics) {
        super.paintComponent(graphics);
        if (date == null) {
            return;
        }
        Graphics2D marks = (Graphics2D) graphics.create();
        try {
            // Below the digits and in a corner: beside them there is no room.
            float inset = CalendarStyle.scale(1f);
            float height = CalendarStyle.scale(3f);
            PlanMarks.paintStrip(marks, status.vacation(), inset, getHeight() - inset - height, getWidth() - 2 * inset,
                    height);
            if (status.holiday().isPresent()) {
                float size = CalendarStyle.scale(6f);
                PlanMarks.paintHoliday(marks, getWidth() - size, 0f, size);
            }
            if (status.companyDay().isPresent()) {
                // In the other corner, so that a date with both reasons shows both marks.
                PlanMarks.paintCompanyDay(marks, 0f, 0f, CalendarStyle.scale(6f));
            }
        } finally {
            marks.dispose();
        }
    }

    /** The hover, the chosen start and the focus go over the outline of the cell, as in the monthly view. */
    @Override
    protected void paintBorder(Graphics graphics) {
        super.paintBorder(graphics);
        if (highlight == null || highlight.equals(Highlight.NONE)) {
            return;
        }
        Graphics2D overlay = (Graphics2D) graphics.create();
        try {
            overlay.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            overlay.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
            float arc = CalendarStyle.scale((float) CalendarStyle.size(CalendarStyle.COMPACT_CELL_ARC));
            if (highlight.hovered()) {
                overlay.setColor(CalendarStyle.color(CalendarStyle.WEEK_HOVER_FILL));
                overlay.fill(outline(0f, arc));
            }
            if (highlight.selected()) {
                float width = CalendarStyle.scale(2f);
                overlay.setColor(CalendarStyle.color(CalendarStyle.WEEK_SELECTION_OUTLINE));
                overlay.setStroke(new BasicStroke(width));
                overlay.draw(outline(width / 2f, arc));
            }
            if (highlight.focused()) {
                float dash = CalendarStyle.scale(2f);
                overlay.setColor(CalendarStyle.color(CalendarStyle.WEEK_FOCUS_OUTLINE));
                overlay.setStroke(new BasicStroke(CalendarStyle.scale(1f), BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER,
                        10f, new float[] {dash, dash}, 0f));
                overlay.draw(outline(CalendarStyle.scale(2f) + 0.5f, 0f));
            }
        } finally {
            overlay.dispose();
        }
    }

    private RoundRectangle2D outline(float inset, float arc) {
        return new RoundRectangle2D.Float(inset, inset, getWidth() - 2 * inset, getHeight() - 2 * inset, arc, arc);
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

    DayStatus getStatus() {
        return status;
    }

    Highlight getHighlight() {
        return highlight;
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

    boolean isPast() {
        return phase == DayPhase.PAST;
    }

    boolean isNonWorkingDay() {
        return date != null && CalendarMonth.isWeekend(date);
    }
}
