package com.github.lrsegura.hybridworkcalendar.ui;

import java.awt.BasicStroke;
import java.awt.BorderLayout;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GridLayout;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.geom.RoundRectangle2D;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.Month;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;

import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.SwingConstants;
import javax.swing.UIManager;

import com.formdev.flatlaf.FlatClientProperties;
import com.github.lrsegura.hybridworkcalendar.domain.CalendarMonth;
import com.github.lrsegura.hybridworkcalendar.domain.CalendarOverlay;
import com.github.lrsegura.hybridworkcalendar.domain.PlanningHorizon;
import com.github.lrsegura.hybridworkcalendar.domain.WorkSchedule;
import com.github.lrsegura.hybridworkcalendar.i18n.Messages;
import com.github.lrsegura.hybridworkcalendar.ui.ChevronIcon.Direction;

/**
 * One miniature month of the annual view: its name, which is a button that opens the month in
 * the monthly view, the weekday headings (Su to Sa) and a stable grid of six weeks by seven days.
 *
 * <p>The grid comes from {@link CalendarMonth}, so its columns are real weekdays. Only the dates
 * of the month are shown; the slots of adjacent months are empty placeholders. Work modes come
 * from the active {@link WorkSchedule}, as far as the {@link PlanningHorizon} takes them; as in the
 * monthly calendar, weekends carry no work color. The heading of a month that is over can be read
 * and opens nothing (RF-25).
 */
final class CompactMonthPanel extends JPanel {

    // Unscaled pixels, scaled when the layout is created. The rows are closer than the columns,
    // so the twelve months fit in the usual window height.
    private static final int CELL_GAP = 2;
    private static final int ROW_GAP = 1;
    private static final int HEADING_GAP = 2;
    private static final float WEEK_OUTLINE_WIDTH = 2f;

    private final Month month;
    private final JButton headingButton = new JButton();
    private final List<JLabel> dayNameLabels = new ArrayList<>(CalendarMonth.DAYS_PER_WEEK);
    private final List<CompactDayCell> cells = new ArrayList<>(CalendarMonth.CELL_COUNT);
    private final CellsPanel cellsPanel = new CellsPanel();

    private CalendarMonth calendarMonth;
    private PlanningHorizon horizon;
    private Messages messages = Messages.english();

    /**
     * Creates the miniature of a month of the year; {@link #showMonth} gives it its year.
     *
     * @param month      the month of the year this panel always shows
     * @param openAction receives the month to open when the heading is activated
     */
    CompactMonthPanel(Month month, Consumer<YearMonth> openAction) {
        super(new BorderLayout(0, CalendarStyle.scale(HEADING_GAP)));
        this.month = Objects.requireNonNull(month, "Month must not be null.");
        Objects.requireNonNull(openAction, "Open action must not be null.");
        setOpaque(false);

        headingButton.putClientProperty(FlatClientProperties.STYLE_CLASS, CalendarStyle.STYLE_MONTH_HEADING);
        headingButton.putClientProperty(FlatClientProperties.BUTTON_TYPE, FlatClientProperties.BUTTON_TYPE_BORDERLESS);
        // The chevron after the name tells that the heading opens the month.
        headingButton.setHorizontalTextPosition(SwingConstants.LEADING);
        headingButton.setHorizontalAlignment(SwingConstants.LEADING);
        headingButton.addActionListener(event -> {
            if (calendarMonth != null) {
                openAction.accept(calendarMonth.getYearMonth());
            }
        });
        installHeadingIcon();

        JPanel heading = new JPanel(new BorderLayout());
        heading.setOpaque(false);
        heading.add(headingButton, BorderLayout.LINE_START);

        JPanel grid = new JPanel(new BorderLayout(0, CalendarStyle.scale(CELL_GAP)));
        grid.setOpaque(false);
        grid.add(createDayNamesPanel(), BorderLayout.NORTH);
        grid.add(createCellsPanel(), BorderLayout.CENTER);

        add(heading, BorderLayout.NORTH);
        add(grid, BorderLayout.CENTER);
        applyTexts();
    }

    /** Shows the texts of the month in another language, keeping what is shown. */
    void applyLanguage(Messages messages) {
        this.messages = Objects.requireNonNull(messages, "Messages must not be null.");
        for (CompactDayCell cell : cells) {
            cell.applyLanguage(messages);
        }
        applyTexts();
    }

    private void applyTexts() {
        headingButton.setText(messages.standaloneMonthName(month));
        for (int column = 0; column < dayNameLabels.size(); column++) {
            DayOfWeek dayOfWeek = DayOfWeek.SUNDAY.plus(column);
            JLabel label = dayNameLabels.get(column);
            label.setText(messages.compactDayName(dayOfWeek));
            String fullName = messages.standaloneDayName(dayOfWeek);
            label.setToolTipText(isWeekend(dayOfWeek) ? messages.format("calendar.weekday.weekend", fullName) : fullName);
            label.getAccessibleContext().setAccessibleName(fullName);
        }
        if (calendarMonth != null && isOver()) {
            String over = messages.format("annual.month.past", messages.monthTitle(calendarMonth.getYearMonth()));
            headingButton.setToolTipText(over);
            headingButton.getAccessibleContext().setAccessibleName(messages.monthTitle(calendarMonth.getYearMonth()));
            headingButton.getAccessibleContext().setAccessibleDescription(over);
            getAccessibleContext().setAccessibleName(messages.monthTitle(calendarMonth.getYearMonth()));
        } else if (calendarMonth != null) {
            String name = messages.monthInSentence(calendarMonth.getYearMonth());
            headingButton.setToolTipText(messages.format("annual.month.open.tooltip", name));
            headingButton.getAccessibleContext().setAccessibleName(messages.format("annual.month.open.accessibleName", name));
            headingButton.getAccessibleContext().setAccessibleDescription(
                    messages.format("annual.month.open.accessibleDescription", name));
            getAccessibleContext().setAccessibleName(messages.monthTitle(calendarMonth.getYearMonth()));
        }
    }

    /**
     * Shows the month of the given year.
     *
     * @param calendarMonth the month to show; it must be the month of the year of this panel
     * @param today         the current system date, outlined when it belongs to this month
     * @param schedule      the active schedule, or null when there is none; only a hybrid one colors
     *                      the dates
     */
    void showMonth(CalendarMonth calendarMonth, LocalDate today, WorkSchedule schedule) {
        Objects.requireNonNull(calendarMonth, "Month must not be null.");
        Objects.requireNonNull(today, "Today must not be null.");
        if (calendarMonth.getYearMonth().getMonth() != month) {
            throw new IllegalArgumentException("This panel shows " + month + ", not " + calendarMonth + ".");
        }
        this.calendarMonth = calendarMonth;
        this.horizon = new PlanningHorizon(today);
        headingButton.setEnabled(!isOver());
        installHeadingIcon();
        List<LocalDate> dates = calendarMonth.getDates();
        for (int index = 0; index < CalendarMonth.CELL_COUNT; index++) {
            LocalDate date = dates.get(index);
            CompactDayCell cell = cells.get(index);
            if (calendarMonth.isInMonth(date)) {
                cell.showDate(date, date.equals(today), horizon.workModeOf(date, schedule).orElse(null),
                        horizon.phaseOf(date, schedule), schedule == null);
            } else {
                // The adjacent month shows this date in its own panel.
                cell.showPlaceholder();
            }
        }

        applyTexts();
    }

    /** Marks the holidays and the vacation on the dates shown. */
    void showOverlay(CalendarOverlay overlay) {
        for (CompactDayCell cell : cells) {
            if (!cell.isPlaceholder()) {
                cell.showStatus(overlay.statusOf(cell.getDate(), horizon));
            }
        }
    }

    /** Whether the month shown is over, so that it cannot be opened. */
    private boolean isOver() {
        return !horizon.includes(calendarMonth.getYearMonth());
    }

    /**
     * Returns the date at a point of the grid of dates, or null at an empty slot or outside. The
     * narrow gap between two dates belongs to one of them, so the pointer does not leave a week on
     * its way through it.
     *
     * @param point a point in the coordinates of {@link #getCellsPanel()}
     */
    LocalDate dateAt(Point point) {
        if (cellsPanel.getComponentAt(point) instanceof CompactDayCell cell) {
            return cell.getDate();
        }
        if (cellsPanel.contains(point)) {
            for (CompactDayCell cell : cells) {
                Rectangle bounds = cell.getBounds();
                bounds.grow(CalendarStyle.scale(CELL_GAP), CalendarStyle.scale(ROW_GAP));
                if (!cell.isPlaceholder() && bounds.contains(point)) {
                    return cell.getDate();
                }
            }
        }
        return null;
    }

    /** The grid of dates, without the weekday headings. */
    JComponent getCellsPanel() {
        return cellsPanel;
    }

    /** The cell of a date of the month shown. */
    CompactDayCell cellOf(LocalDate date) {
        return cells.get(Math.toIntExact(ChronoUnit.DAYS.between(calendarMonth.getFirstVisibleDay(), date)));
    }


    /** Takes the colors, icon and outlines of the installed theme, keeping what is shown. */
    void refreshTheme() {
        installHeadingIcon();
        for (int column = 0; column < dayNameLabels.size(); column++) {
            applyDayNameColor(dayNameLabels.get(column), DayOfWeek.SUNDAY.plus(column));
        }
        for (CompactDayCell cell : cells) {
            cell.refreshTheme();
        }
    }

    private void installHeadingIcon() {
        // The chevron says that the month opens.
        headingButton.setIcon(calendarMonth != null && isOver() ? null
                : new ChevronIcon(Direction.RIGHT, UIManager.getColor("Button.foreground")));
    }

    private JPanel createDayNamesPanel() {
        JPanel dayNames = new JPanel(new GridLayout(1, CalendarMonth.DAYS_PER_WEEK, CalendarStyle.scale(CELL_GAP), 0));
        dayNames.setOpaque(false);
        for (int column = 0; column < CalendarMonth.DAYS_PER_WEEK; column++) {
            DayOfWeek dayOfWeek = DayOfWeek.SUNDAY.plus(column);
            JLabel label = new JLabel("", SwingConstants.CENTER);
            label.putClientProperty(FlatClientProperties.STYLE_CLASS, CalendarStyle.STYLE_COMPACT_DAY_NAME);
            applyDayNameColor(label, dayOfWeek);
            dayNameLabels.add(label);
            dayNames.add(label);
        }
        return dayNames;
    }

    private JPanel createCellsPanel() {
        for (int index = 0; index < CalendarMonth.CELL_COUNT; index++) {
            CompactDayCell cell = new CompactDayCell();
            cells.add(cell);
            cellsPanel.add(cell);
        }
        return cellsPanel;
    }

    /** Two-letter English weekday name, unambiguous for Tuesday and Thursday: Su, Mo, Tu, ... */
    static String shortDayName(DayOfWeek dayOfWeek) {
        return Messages.english().compactDayName(dayOfWeek);
    }

    private static void applyDayNameColor(JLabel label, DayOfWeek dayOfWeek) {
        label.setForeground(CalendarStyle.color(
                isWeekend(dayOfWeek) ? CalendarStyle.WEEKEND_DAY_NAME_TEXT : CalendarStyle.DAY_NAME_TEXT));
    }

    private static boolean isWeekend(DayOfWeek dayOfWeek) {
        return dayOfWeek == DayOfWeek.SATURDAY || dayOfWeek == DayOfWeek.SUNDAY;
    }

    /** The dates, with the outline of the selected week over them: as much of it as the month has. */
    private final class CellsPanel extends JPanel {

        CellsPanel() {
            super(new GridLayout(CalendarMonth.WEEK_COUNT, CalendarMonth.DAYS_PER_WEEK,
                    CalendarStyle.scale(CELL_GAP), CalendarStyle.scale(ROW_GAP)));
            setOpaque(false);
        }

        @Override
        public void paint(Graphics graphics) {
            super.paint(graphics);
            // The dates of a week in a month are contiguous and in one row.
            List<CompactDayCell> week = cells.stream().filter(cell -> cell.getHighlight().inSelectedWeek()).toList();
            if (week.isEmpty()) {
                return;
            }
            Graphics2D overlay = (Graphics2D) graphics.create();
            try {
                overlay.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                overlay.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
                paintWeekOutline(overlay, week.getFirst().getBounds().union(week.getLast().getBounds()));
            } finally {
                overlay.dispose();
            }
            // Today keeps its own outline whole.
            for (CompactDayCell cell : week) {
                if (cell.isToday()) {
                    Graphics cellGraphics = graphics.create(cell.getX(), cell.getY(), cell.getWidth(), cell.getHeight());
                    try {
                        cell.paintTodayOutline(cellGraphics);
                    } finally {
                        cellGraphics.dispose();
                    }
                }
            }
        }

        private void paintWeekOutline(Graphics2D overlay, Rectangle dates) {
            // Half in the gaps around the dates, to cover as little of them and of their marks as possible.
            int grow = CalendarStyle.scale(1);
            dates.grow(grow, grow);
            Rectangle bounds = dates.intersection(new Rectangle(getSize()));
            float width = CalendarStyle.scale(WEEK_OUTLINE_WIDTH);
            float arc = CalendarStyle.scale((float) CalendarStyle.size(CalendarStyle.COMPACT_CELL_ARC));
            overlay.setColor(CalendarStyle.color(CalendarStyle.WEEK_SELECTION_OUTLINE));
            overlay.setStroke(new BasicStroke(width));
            overlay.draw(new RoundRectangle2D.Float(bounds.x + width / 2f, bounds.y + width / 2f, bounds.width - width,
                    bounds.height - width, arc, arc));
        }

        // A repaint of a single cell must start here, otherwise it would erase the outline over it.
        @Override
        protected boolean isPaintingOrigin() {
            return true;
        }
    }

    // ---- Accessors for tests ---------------------------------------------------------------

    Month getMonth() {
        return month;
    }

    /** The month shown, or null before {@link #showMonth} is first called. */
    CalendarMonth getCalendarMonth() {
        return calendarMonth;
    }

    JButton getHeadingButton() {
        return headingButton;
    }

    List<JLabel> getDayNameLabels() {
        return List.copyOf(dayNameLabels);
    }

    /** The 42 slots in row-major order, placeholders included. */
    List<CompactDayCell> getCells() {
        return List.copyOf(cells);
    }
}
