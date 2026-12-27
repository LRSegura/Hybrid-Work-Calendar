package com.github.lrsegura.hybridworkcalendar.ui;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Insets;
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
    private static final float REGULAR_OUTLINE_WIDTH = 1f;
    private static final float TODAY_OUTLINE_WIDTH = 2f;

    private final JLabel dayLabel = new JLabel();
    private final JLabel modeLabel = new JLabel();
    /** Names the holiday or vacation day, at the end of the row of the day number. */
    private final JLabel planLabel = new JLabel();
    /** The marks of a holiday and a company day off, before the word, or alone where it has no room. */
    private final JLabel holidayLabel = new JLabel();
    private final JPanel header = new DayHeader();
    // Both borders have the same insets, so marking today never shifts the cell content. They hold
    // theme colors, so they are created again when the theme changes.
    private Border regularBorder;
    private Border todayBorder;

    private LocalDate date;
    private boolean inVisibleMonth;
    private boolean today;
    private WorkMode workMode;
    private DayStatus status = DayStatus.NONE;
    private Messages messages = Messages.english();

    DayCell() {
        super(new BorderLayout());
        setOpaque(true);
        createBorders();
        dayLabel.setHorizontalAlignment(JLabel.LEADING);
        dayLabel.putClientProperty(FlatClientProperties.STYLE_CLASS, CalendarStyle.STYLE_DAY_NUMBER);
        modeLabel.setHorizontalAlignment(JLabel.LEADING);
        modeLabel.putClientProperty(FlatClientProperties.STYLE_CLASS, CalendarStyle.STYLE_WORK_MODE);
        planLabel.putClientProperty(FlatClientProperties.STYLE_CLASS, CalendarStyle.STYLE_WORK_MODE);
        header.setOpaque(false);
        header.add(dayLabel);
        header.add(holidayLabel);
        header.add(planLabel);
        add(header, BorderLayout.NORTH);
        add(modeLabel, BorderLayout.SOUTH);
    }

    /**
     * Shows a date in this cell.
     *
     * @param date           the date of the cell
     * @param inVisibleMonth whether the date belongs to the visible month rather than an adjacent one
     * @param today          whether the date is the current system date
     * @param workMode       the work mode to show, or null for a non-working day or when no hybrid
     *                       cycle is active
     * @throws IllegalArgumentException if a work mode is given for a weekend
     */
    void showDate(LocalDate date, boolean inVisibleMonth, boolean today, WorkMode workMode) {
        this.date = Objects.requireNonNull(date, "Date must not be null.");
        if (workMode != null && CalendarMonth.isWeekend(date)) {
            throw new IllegalArgumentException("Weekends have no work mode: " + date + ".");
        }
        this.inVisibleMonth = inVisibleMonth;
        this.today = today;
        this.workMode = workMode;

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
        planLabel.setText(status.holiday().isPresent() ? messages.text("day.mark.holiday")
                : status.companyDay().isPresent() ? messages.text("day.mark.companyDay")
                : status.vacation() == VacationDay.CHARGED ? messages.text("day.mark.vacation") : "");
        String description = describe(date, workMode, today, null, status, messages);
        setToolTipText(description);
        getAccessibleContext().setAccessibleName(description);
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
        holidayLabel.setIcon(PlanMarks.dayIcon(status, 10));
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

    boolean isNonWorkingDay() {
        return CalendarMonth.isWeekend(date);
    }

    DayStatus getStatus() {
        return status;
    }

    JLabel getHolidayLabel() {
        return holidayLabel;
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

    /** Returns this cell and its child components, which all take part in row interaction. */
    List<JComponent> getInteractiveComponents() {
        return List.of(this, header, dayLabel, holidayLabel, planLabel, modeLabel);
    }

    private Color backgroundColor() {
        if (isNonWorkingDay()) {
            return CalendarStyle.color(CalendarStyle.NON_WORKING_DAY_BACKGROUND);
        }
        return workMode == null ? CalendarStyle.color(CalendarStyle.WORKING_DAY_BACKGROUND) : modeBackground(workMode);
    }

    private String textColorKey() {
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
     * @param workMode     its work mode, or null for a non-working day or when no hybrid cycle is active
     * @param today        whether the date is the current system date
     * @param noCycleLabel what a working day without a work mode is called, or null to name nothing
     * @param status       the holiday, company day off, vacation day or day off on the date
     * @param messages     the language of the description
     */
    static String describe(LocalDate date, WorkMode workMode, boolean today, String noCycleLabel, DayStatus status,
            Messages messages) {
        String description = messages.longDate(date);
        if (CalendarMonth.isWeekend(date)) {
            description = messages.format("day.nonWorking", description);
        } else if (workMode != null) {
            description = messages.format("day.withMode", description, modeName(workMode, messages));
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
     * The day number at the start, and the holiday mark and the word of the plan at the end. In a
     * narrow cell the word is left out: the marks stay, and the tooltip says it.
     */
    private final class DayHeader extends JPanel {

        DayHeader() {
            super(null);
        }

        @Override
        public void doLayout() {
            Dimension day = dayLabel.getPreferredSize();
            Dimension mark = holidayLabel.getPreferredSize();
            Dimension word = planLabel.getPreferredSize();
            int gap = CalendarStyle.scale(3);
            dayLabel.setBounds(0, 0, Math.min(day.width, getWidth()), getHeight());
            int markWidth = mark.width == 0 ? 0 : mark.width + gap;
            boolean wordFits = day.width + markWidth + word.width <= getWidth();
            int wordWidth = wordFits ? word.width : 0;
            planLabel.setBounds(getWidth() - wordWidth, 0, wordWidth, getHeight());
            holidayLabel.setBounds(getWidth() - (wordFits ? word.width + markWidth : mark.width), 0, mark.width, getHeight());
        }

        /** Without the word, which must not make the cells, all of one width, any wider. */
        @Override
        public Dimension getPreferredSize() {
            Dimension day = dayLabel.getPreferredSize();
            return new Dimension(day.width + holidayLabel.getPreferredSize().width,
                    Math.max(day.height, planLabel.getPreferredSize().height));
        }

        @Override
        public Dimension getMinimumSize() {
            return getPreferredSize();
        }
    }
}
