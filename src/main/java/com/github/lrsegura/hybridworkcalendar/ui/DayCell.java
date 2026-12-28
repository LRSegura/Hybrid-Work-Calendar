package com.github.lrsegura.hybridworkcalendar.ui;

import java.awt.Color;
import java.awt.Component;
import java.awt.Container;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Insets;
import java.awt.LayoutManager;
import java.time.LocalDate;
import java.util.List;
import java.util.Objects;

import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.border.Border;

import com.formdev.flatlaf.FlatClientProperties;
import com.formdev.flatlaf.ui.FlatLineBorder;
import com.github.lrsegura.hybridworkcalendar.domain.CalendarMonth;
import com.github.lrsegura.hybridworkcalendar.domain.CalendarOverlay.DayStatus;
import com.github.lrsegura.hybridworkcalendar.domain.CalendarOverlay.VacationDay;
import com.github.lrsegura.hybridworkcalendar.domain.PlanningHorizon.DayPhase;
import com.github.lrsegura.hybridworkcalendar.domain.WorkMode;
import com.github.lrsegura.hybridworkcalendar.i18n.Messages;

/**
 * One date of the monthly grid. The cell is reused when the visible month changes, and its
 * colors and outlines follow the theme through {@link #refreshTheme()}.
 *
 * <p>The cell stays enabled on weekends: it only looks non-working, so that row hover and
 * selection receive mouse events from every day of the week. The work mode is shown both as a
 * background color and as text, so it does not depend on color alone. A holiday and a vacation day
 * are marked and named too, next to the day number, and leave the work mode as it is.
 */
final class DayCell extends JPanel {


    /** Space between the cell edge and its texts, the outline included; FlatLaf scales it. */
    private static final Insets PADDING = new Insets(4, 10, 4, 10);
    /** Room for the marks of a holiday and a company day off beside a work mode, before scaling. */
    private static final int MARKS_WIDTH = 24;
    private static final int MARK_SIZE = 10;
    private static final int TEXT_GAP = 3;
    /** Space after the marks where the work mode is a letter. */
    private static final int NARROW_END = 4;
    private static final float REGULAR_OUTLINE_WIDTH = 1f;
    private static final float TODAY_OUTLINE_WIDTH = 2f;

    private final JLabel dayLabel = new JLabel();
    private final JLabel modeLabel = new JLabel();
    /** Names the holiday or vacation day, at the end of the row of the day number. */
    private final JLabel planLabel = new JLabel();
    /**
     * The marks of a holiday and a company day off, before the word, or alone where it has no room.
     * A date may have both: they are side by side, or one above the other in a narrow cell.
     */
    private final JLabel holidayLabel = new JLabel();
    private final JLabel companyDayLabel = new JLabel();
    /** The letter of the work mode, where its name has no room. */
    private final JLabel markLabel = new JLabel();
    private int widestMode;
    private int widestMark;
    private int widestDay;
    // Both borders have the same insets, so marking today never shifts the cell content. They hold
    // theme colors, so they are created again when the theme changes.
    private Border regularBorder;
    private Border todayBorder;

    private LocalDate date;
    private boolean inVisibleMonth;
    private boolean today;
    private WorkMode workMode;
    private DayPhase phase = DayPhase.OPEN;
    private DayStatus status = DayStatus.NONE;
    private Messages messages = Messages.english();

    DayCell() {
        super((LayoutManager) null);
        setOpaque(true);
        createBorders();
        dayLabel.setHorizontalAlignment(JLabel.LEADING);
        dayLabel.putClientProperty(FlatClientProperties.STYLE_CLASS, CalendarStyle.STYLE_DAY_NUMBER);
        modeLabel.setHorizontalAlignment(JLabel.LEADING);
        modeLabel.putClientProperty(FlatClientProperties.STYLE_CLASS, CalendarStyle.STYLE_WORK_MODE);
        planLabel.putClientProperty(FlatClientProperties.STYLE_CLASS, CalendarStyle.STYLE_WORK_MODE);
        markLabel.putClientProperty(FlatClientProperties.STYLE_CLASS, CalendarStyle.STYLE_WORK_MODE);
        setLayout(new CellLayout());
        for (JLabel label : List.of(dayLabel, companyDayLabel, holidayLabel, planLabel, modeLabel, markLabel)) {
            add(label);
        }
    }

    /**
     * Shows a date in this cell.
     *
     * @param date           the date of the cell
     * @param inVisibleMonth whether the date belongs to the visible month rather than an adjacent one
     * @param today          whether the date is the current system date
     * @param workMode       the work mode to show, or null for a non-working day or when no hybrid
     *                       cycle assigns one
     * @param phase          whether the date is past, before the cycle or neither
     * @throws IllegalArgumentException if a work mode is given for a weekend
     */
    void showDate(LocalDate date, boolean inVisibleMonth, boolean today, WorkMode workMode, DayPhase phase) {
        this.date = Objects.requireNonNull(date, "Date must not be null.");
        if (workMode != null && CalendarMonth.isWeekend(date)) {
            throw new IllegalArgumentException("Weekends have no work mode: " + date + ".");
        }
        this.inVisibleMonth = inVisibleMonth;
        this.today = today;
        this.workMode = workMode;
        this.phase = Objects.requireNonNull(phase, "Phase must not be null.");

        dayLabel.setText(Integer.toString(date.getDayOfMonth()));
        dayLabel.putClientProperty(FlatClientProperties.STYLE_CLASS,
                today ? CalendarStyle.STYLE_TODAY_NUMBER : CalendarStyle.STYLE_DAY_NUMBER);
        applyThemeColors();
        applyTexts();
    }

    /** Marks the date as a holiday, company day off, vacation day or day off, or as none of them. */
    void showStatus(DayStatus status) {
        this.status = Objects.requireNonNull(status, "Status must not be null.");
        applyThemeColors();
        applyTexts();
        repaint();
    }

    /** Shows the texts of the cell in another language, keeping its date and work mode. */
    void applyLanguage(Messages messages) {
        this.messages = Objects.requireNonNull(messages, "Messages must not be null.");
        if (date != null) {
            applyTexts();
        }
    }

    private void applyTexts() {
        modeLabel.setText(workMode == null ? " " : modeName(workMode, messages));
        markLabel.setText(workMode == null ? "" : messages.text("day.mark." + workMode.name()));
        measureWidestTexts();
        planLabel.setText(status.holiday().isPresent() ? messages.text("day.mark.holiday")
                : status.companyDay().isPresent() ? messages.text("day.mark.companyDay")
                : status.vacation() == VacationDay.CHARGED ? messages.text("day.mark.vacation") : "");
        String description = describe(date, workMode, phase, today, null, status, messages);
        setToolTipText(description);
        getAccessibleContext().setAccessibleName(description);
    }

    /** The widths every cell decides with, whatever it shows itself. */
    private void measureWidestTexts() {
        FontMetrics modeMetrics = modeLabel.getFontMetrics(modeLabel.getFont());
        widestMode = 0;
        widestMark = 0;
        for (WorkMode mode : WorkMode.values()) {
            widestMode = Math.max(widestMode, modeMetrics.stringWidth(modeName(mode, messages)));
            widestMark = Math.max(widestMark, modeMetrics.stringWidth(messages.text("day.mark." + mode.name())));
        }
        // Today is bold, and must not decide differently from the days around it.
        widestDay = dayLabel.getFontMetrics(dayLabel.getFont().deriveFont(Font.BOLD)).stringWidth("30");
    }

    /**
     * Takes the colors and outlines of the installed theme, keeping the date, the work mode and
     * the texts. The UI delegates do not do it: these colors and borders are set by the cell.
     */
    void refreshTheme() {
        createBorders();
        if (date == null) {
            setBorder(regularBorder);
        } else {
            applyThemeColors();
        }
    }

    private void createBorders() {
        int arc = CalendarStyle.size(CalendarStyle.CELL_ARC);
        // FlatLaf paints the background with the same rounded corners as the outline.
        putClientProperty(FlatClientProperties.STYLE, "arc: " + arc);
        regularBorder = new FlatLineBorder(PADDING, CalendarStyle.color(CalendarStyle.CELL_BORDER),
                REGULAR_OUTLINE_WIDTH, arc);
        todayBorder = new FlatLineBorder(PADDING, CalendarStyle.color(CalendarStyle.TODAY_OUTLINE),
                TODAY_OUTLINE_WIDTH, arc);
    }

    private void applyThemeColors() {
        dayLabel.setForeground(CalendarStyle.color(textColorKey()));
        modeLabel.setForeground(CalendarStyle.color(
                inVisibleMonth ? CalendarStyle.MODE_TEXT : CalendarStyle.ADJACENT_MONTH_MODE_TEXT));
        planLabel.setForeground(modeLabel.getForeground());
        markLabel.setForeground(modeLabel.getForeground());
        holidayLabel.setIcon(status.holiday().isPresent() ? new PlanMarks.HolidayIcon(MARK_SIZE) : null);
        companyDayLabel.setIcon(status.companyDay().isPresent() ? new PlanMarks.CompanyDayIcon(MARK_SIZE) : null);
        setBackground(backgroundColor());
        setBorder(today ? todayBorder : regularBorder);
    }

    @Override
    protected void paintComponent(Graphics graphics) {
        super.paintComponent(graphics);
        if (status != null && status.vacation() != VacationDay.NONE) {
            Graphics2D strip = (Graphics2D) graphics.create();
            try {
                // Between the outline and the texts, which start after the padding.
                float inset = CalendarStyle.scale(4f);
                PlanMarks.paintStrip(strip, status.vacation(), CalendarStyle.scale(3f), inset, CalendarStyle.scale(4f),
                        getHeight() - 2 * inset);
            } finally {
                strip.dispose();
            }
        }
    }

    /**
     * FlatLaf line borders are UI resources, which updating the UI replaces with the panel
     * default (none). The cell keeps its outline and padding; {@link #refreshTheme()} gives the
     * outline the colors of a new theme.
     */
    @Override
    public void updateUI() {
        super.updateUI();
        // Null while the panel constructor runs, before the borders exist.
        if (regularBorder != null) {
            setBorder(today ? todayBorder : regularBorder);
        }
    }

    /** Returns the English name of a work mode. */
    static String modeName(WorkMode workMode) {
        return modeName(workMode, Messages.english());
    }

    /** Returns the name of a work mode, as shown in cells and in the legend. */
    static String modeName(WorkMode workMode, Messages messages) {
        return messages.text("mode." + workMode.name());
    }

    /** Returns the background color of a work mode, as shown in cells and in the legend. */
    static Color modeBackground(WorkMode workMode) {
        return CalendarStyle.color(switch (workMode) {
            case REMOTE -> CalendarStyle.REMOTE_BACKGROUND;
            case ON_SITE -> CalendarStyle.ON_SITE_BACKGROUND;
        });
    }

    LocalDate getDate() {
        return date;
    }

    boolean isInVisibleMonth() {
        return inVisibleMonth;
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
        return CalendarMonth.isWeekend(date);
    }

    DayStatus getStatus() {
        return status;
    }

    JLabel getHolidayLabel() {
        return holidayLabel;
    }

    JLabel getCompanyDayLabel() {
        return companyDayLabel;
    }

    JLabel getPlanLabel() {
        return planLabel;
    }

    JLabel getDayLabel() {
        return dayLabel;
    }

    JLabel getModeLabel() {
        return modeLabel;
    }

    /** The letter of the work mode, shown in place of its name in a narrow cell. */
    JLabel getMarkLabel() {
        return markLabel;
    }

    /** Returns this cell and its child components, which all take part in row interaction. */
    List<JComponent> getInteractiveComponents() {
        return List.of(this, dayLabel, companyDayLabel, holidayLabel, planLabel, modeLabel, markLabel);
    }

    private Color backgroundColor() {
        if (isNonWorkingDay()) {
            return CalendarStyle.color(CalendarStyle.NON_WORKING_DAY_BACKGROUND);
        }
        if (isPast()) {
            return CalendarStyle.color(CalendarStyle.PAST_DAY_BACKGROUND);
        }
        return workMode == null ? CalendarStyle.color(CalendarStyle.WORKING_DAY_BACKGROUND) : modeBackground(workMode);
    }

    private String textColorKey() {
        if (isPast()) {
            return CalendarStyle.PAST_DAY_TEXT;
        }
        if (isNonWorkingDay()) {
            return inVisibleMonth
                    ? CalendarStyle.NON_WORKING_DAY_TEXT
                    : CalendarStyle.ADJACENT_MONTH_NON_WORKING_DAY_TEXT;
        }
        return inVisibleMonth ? CalendarStyle.DAY_TEXT : CalendarStyle.ADJACENT_MONTH_DAY_TEXT;
    }

    /**
     * Returns the description of a date, as given in tooltips and to screen readers, for example
     * {@code Friday, December 11, 2026 — Remote (Today)}.
     *
     * @param date         the date
     * @param workMode     its work mode, or null for a non-working day or when no hybrid cycle assigns one
     * @param phase        a past date is only called past; a working day before the cycle says so
     * @param today        whether the date is the current system date
     * @param noCycleLabel what a working day without a work mode is called, or null to name nothing
     * @param status       the holiday, company day off, vacation day or day off on the date
     * @param messages     the language of the description
     */
    static String describe(LocalDate date, WorkMode workMode, DayPhase phase, boolean today, String noCycleLabel,
            DayStatus status, Messages messages) {
        String description = messages.longDate(date);
        if (phase == DayPhase.PAST) {
            description = messages.format("day.past", description);
        } else if (CalendarMonth.isWeekend(date)) {
            description = messages.format("day.nonWorking", description);
        } else if (workMode != null) {
            description = messages.format("day.withMode", description, modeName(workMode, messages));
        } else if (phase == DayPhase.BEFORE_CYCLE) {
            description = messages.format("day.withMode", description, messages.text("cycle.notStarted"));
        } else if (noCycleLabel != null) {
            description = messages.format("day.withMode", description, noCycleLabel);
        }
        if (status.holiday().isPresent()) {
            String name = status.holiday().get().name();
            description = name.isEmpty() ? messages.format("day.holiday", description)
                    : messages.format("day.holiday.named", description, name);
        }
        if (status.companyDay().isPresent()) {
            String name = status.companyDay().get().name();
            description = name.isEmpty() ? messages.format("day.companyDay", description)
                    : messages.format("day.companyDay.named", description, name);
        }
        description = switch (status.vacation()) {
            case NONE -> description;
            case CHARGED -> messages.format("day.vacation", description);
            case DAY_OFF -> messages.format("day.dayOff", description);
        };
        return today ? messages.format("day.today", description) : description;
    }

    /**
     * The day number at the start, and the marks and the word of the plan at the end, with the work
     * mode below. Without the height for two lines, the work mode follows the day number on the
     * only one (RF-24). In a narrow cell the word of the plan is left out, and the work mode is a
     * letter, in every cell alike: the marks and the color stay, and the tooltip says it all.
     */
    private final class CellLayout implements LayoutManager {

        @Override
        public void layoutContainer(Container parent) {
            Insets insets = getInsets();
            int width = Math.max(0, getWidth() - insets.left - insets.right);
            int height = Math.max(0, getHeight() - insets.top - insets.bottom);
            Dimension word = planLabel.getPreferredSize();
            Dimension mode = modeLabel.getPreferredSize();
            int gap = CalendarStyle.scale(TEXT_GAP);
            int line = headerHeight();
            boolean twoLines = height >= line + mode.height;
            int top = twoLines ? insets.top : insets.top + (height - line) / 2;

            // Decided with the widest name, so that every cell shows names or every one letters.
            boolean named = twoLines ? widestMode <= width
                    : widestDay + 2 * gap + widestMode + CalendarStyle.scale(MARKS_WIDTH) <= width;
            JLabel shown = named ? modeLabel : markLabel;
            hide(named ? markLabel : modeLabel);

            int start = insets.left + Math.min(dayLabel.getPreferredSize().width, width);
            dayLabel.setBounds(insets.left, top, start - insets.left, line);
            if (twoLines) {
                shown.setBounds(insets.left, insets.top + height - mode.height, width, mode.height);
            } else {
                int space = named ? 2 * gap : gap;
                int shownWidth = shown.getPreferredSize().width;
                shown.setBounds(start + space, top, shownWidth, line);
                start += space + shownWidth;
            }

            int end = named ? insets.left + width : getWidth() - CalendarStyle.scale(NARROW_END);
            int left = end - start - gap;
            int marks = holidayLabel.getPreferredSize().width + companyDayLabel.getPreferredSize().width;
            if (word.width > 0 && word.width + (marks == 0 ? 0 : marks + gap) <= left) {
                planLabel.setBounds(end - word.width, top, word.width, line);
                end -= word.width + gap;
            } else {
                hide(planLabel);
            }
            placeMarks(end, top, line, marks > left);
        }

        /** The marks up to an end, one above the other if they do not fit side by side. */
        private void placeMarks(int end, int top, int line, boolean narrow) {
            Dimension holiday = holidayLabel.getPreferredSize();
            Dimension company = companyDayLabel.getPreferredSize();
            if (narrow && holiday.width > 0 && company.width > 0) {
                int middle = top + line / 2;
                companyDayLabel.setBounds(end - company.width, middle - company.height, company.width, company.height);
                holidayLabel.setBounds(end - holiday.width, middle, holiday.width, holiday.height);
            } else {
                holidayLabel.setBounds(end - holiday.width, top, holiday.width, line);
                companyDayLabel.setBounds(end - holiday.width - company.width, top, company.width, line);
            }
        }

        private static void hide(JLabel label) {
            label.setBounds(0, 0, 0, 0);
        }

        private int headerHeight() {
            return Math.max(dayLabel.getPreferredSize().height, planLabel.getPreferredSize().height);
        }

        /** Without the word of the plan, which must not make the cells, all of one width, any wider. */
        @Override
        public Dimension preferredLayoutSize(Container parent) {
            Insets insets = getInsets();
            int width = Math.max(dayLabel.getPreferredSize().width + companyDayLabel.getPreferredSize().width
                    + holidayLabel.getPreferredSize().width, modeLabel.getPreferredSize().width);
            return new Dimension(width + insets.left + insets.right,
                    headerHeight() + modeLabel.getPreferredSize().height + insets.top + insets.bottom);
        }

        /**
         * One line with the day number, the letter of the work mode, and both marks, one above the
         * other, whatever this date has: every cell gets the same size.
         */
        @Override
        public Dimension minimumLayoutSize(Container parent) {
            Insets insets = getInsets();
            int mark = CalendarStyle.scale(MARK_SIZE);
            int width = widestDay + widestMark + 2 * CalendarStyle.scale(TEXT_GAP) + mark;
            return new Dimension(insets.left + width + CalendarStyle.scale(NARROW_END),
                    Math.max(headerHeight(), 2 * mark) + insets.top + insets.bottom);
        }

        @Override
        public void addLayoutComponent(String name, Component component) {
            // The components are the fields of the cell.
        }

        @Override
        public void removeLayoutComponent(Component component) {
            // None is ever removed.
        }
    }
}
