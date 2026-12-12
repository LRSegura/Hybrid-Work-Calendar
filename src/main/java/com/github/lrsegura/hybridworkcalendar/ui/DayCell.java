package com.github.lrsegura.hybridworkcalendar.ui;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Font;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

import javax.swing.BorderFactory;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.border.Border;

import com.github.lrsegura.hybridworkcalendar.domain.CalendarMonth;
import com.github.lrsegura.hybridworkcalendar.domain.WorkMode;

/**
 * One date of the monthly grid. The cell is reused when the visible month changes.
 *
 * <p>The cell stays enabled on weekends: it only looks non-working, so that row hover and
 * selection receive mouse events from every day of the week. The work mode is shown both as a
 * background color and as text, so it does not depend on color alone.
 */
final class DayCell extends JPanel {

    private static final DateTimeFormatter DESCRIPTION_FORMATTER =
            DateTimeFormatter.ofPattern("EEEE, MMMM d, uuuu", Locale.ENGLISH);

    private static final int PADDING_VERTICAL = 4;
    private static final int PADDING_HORIZONTAL = 8;

    // Both borders have the same insets, so marking today never shifts the cell content.
    private static final Border REGULAR_BORDER = BorderFactory.createCompoundBorder(
            BorderFactory.createLineBorder(CalendarStyle.CELL_BORDER, 1),
            BorderFactory.createEmptyBorder(PADDING_VERTICAL + 1, PADDING_HORIZONTAL + 1,
                    PADDING_VERTICAL + 1, PADDING_HORIZONTAL + 1));
    private static final Border TODAY_BORDER = BorderFactory.createCompoundBorder(
            BorderFactory.createLineBorder(CalendarStyle.TODAY_BORDER, 2),
            BorderFactory.createEmptyBorder(PADDING_VERTICAL, PADDING_HORIZONTAL,
                    PADDING_VERTICAL, PADDING_HORIZONTAL));

    private final JLabel dayLabel = new JLabel();
    private final JLabel modeLabel = new JLabel();
    private final Font regularFont;
    private final Font todayFont;

    private LocalDate date;
    private boolean inVisibleMonth;
    private boolean today;
    private WorkMode workMode;

    DayCell() {
        super(new BorderLayout());
        setOpaque(true);
        regularFont = dayLabel.getFont().deriveFont(Font.PLAIN, CalendarStyle.DAY_FONT_SIZE);
        todayFont = regularFont.deriveFont(Font.BOLD);
        dayLabel.setHorizontalAlignment(JLabel.LEADING);
        modeLabel.setHorizontalAlignment(JLabel.LEADING);
        modeLabel.setFont(modeLabel.getFont().deriveFont(Font.PLAIN, CalendarStyle.MODE_FONT_SIZE));
        add(dayLabel, BorderLayout.NORTH);
        add(modeLabel, BorderLayout.SOUTH);
    }

    /**
     * Shows a date in this cell.
     *
     * @param date           the date of the cell
     * @param inVisibleMonth whether the date belongs to the visible month rather than an adjacent one
     * @param today          whether the date is the current system date
     * @param workMode       the work mode to show, or null for a non-working day or when no cycle is active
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
        dayLabel.setFont(today ? todayFont : regularFont);
        dayLabel.setForeground(textColor());
        modeLabel.setText(workMode == null ? " " : modeName(workMode));
        modeLabel.setForeground(inVisibleMonth ? CalendarStyle.MODE_TEXT : CalendarStyle.ADJACENT_MONTH_MODE_TEXT);
        setBackground(backgroundColor());
        setBorder(today ? TODAY_BORDER : REGULAR_BORDER);

        String description = describe();
        setToolTipText(description);
        getAccessibleContext().setAccessibleName(description);
    }

    /** Returns the English name of a work mode, as shown in cells and in the legend. */
    static String modeName(WorkMode workMode) {
        return switch (workMode) {
            case REMOTE -> "Remote";
            case ON_SITE -> "On-site";
        };
    }

    /** Returns the background color of a work mode, as shown in cells and in the legend. */
    static Color modeBackground(WorkMode workMode) {
        return switch (workMode) {
            case REMOTE -> CalendarStyle.REMOTE_BACKGROUND;
            case ON_SITE -> CalendarStyle.ON_SITE_BACKGROUND;
        };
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

    JLabel getDayLabel() {
        return dayLabel;
    }

    JLabel getModeLabel() {
        return modeLabel;
    }

    /** Returns this cell and its child components, which all take part in row interaction. */
    List<JComponent> getInteractiveComponents() {
        return List.of(this, dayLabel, modeLabel);
    }

    private Color backgroundColor() {
        if (isNonWorkingDay()) {
            return CalendarStyle.NON_WORKING_DAY_BACKGROUND;
        }
        return workMode == null ? CalendarStyle.WORKING_DAY_BACKGROUND : modeBackground(workMode);
    }

    private Color textColor() {
        if (isNonWorkingDay()) {
            return inVisibleMonth
                    ? CalendarStyle.NON_WORKING_DAY_TEXT
                    : CalendarStyle.ADJACENT_MONTH_NON_WORKING_DAY_TEXT;
        }
        return inVisibleMonth ? CalendarStyle.DAY_TEXT : CalendarStyle.ADJACENT_MONTH_DAY_TEXT;
    }

    private String describe() {
        StringBuilder description = new StringBuilder(date.format(DESCRIPTION_FORMATTER));
        if (isNonWorkingDay()) {
            description.append(" — Non-working day");
        } else if (workMode != null) {
            description.append(" — ").append(modeName(workMode));
        }
        if (today) {
            description.append(" (Today)");
        }
        return description.toString();
    }
}
