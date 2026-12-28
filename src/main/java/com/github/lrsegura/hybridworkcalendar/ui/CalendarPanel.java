package com.github.lrsegura.hybridworkcalendar.ui;

import java.awt.BasicStroke;
import java.awt.BorderLayout;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GridLayout;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.event.ActionEvent;
import java.awt.geom.RoundRectangle2D;
import java.awt.event.FocusAdapter;
import java.awt.event.FocusEvent;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.IntConsumer;
import java.util.function.Predicate;

import javax.swing.AbstractAction;
import javax.swing.ActionMap;
import javax.swing.InputMap;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.KeyStroke;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;

import com.formdev.flatlaf.FlatClientProperties;

import com.github.lrsegura.hybridworkcalendar.domain.CalendarMonth;
import com.github.lrsegura.hybridworkcalendar.domain.PlanningHorizon;
import com.github.lrsegura.hybridworkcalendar.domain.WorkSchedule;
import com.github.lrsegura.hybridworkcalendar.i18n.Messages;

/**
 * Large, resizable monthly calendar: a header row with the day names and a stable grid of
 * six weeks by seven days (Sunday to Saturday).
 *
 * <p>The row is the unit of interaction: hovering or clicking any day, weekends included,
 * highlights or selects the whole week, identified by its Sunday. Rows can also be focused with
 * the arrow keys and selected with Enter or Space. Selection survives month navigation; the
 * hover is cleared whenever another month is shown.
 *
 * <p>In the vacation planner (RF-17) the unit is the date instead: only working days react to the
 * pointer, every arrow key moves the focus by days, and a click, Enter or Space reports the date,
 * whatever it is, to the listener, which decides whether a vacation can start there. The selected
 * week is kept but not drawn meanwhile.
 *
 * <p>Weeks cannot be selected while the chosen schedule type has no reference week (RF-18): the
 * rows then react to nothing and the grid takes no focus.
 *
 * <p>Work modes come from the active {@link WorkSchedule}, if it is hybrid, from its reference on.
 * Past dates can only be read (RF-25): the {@link PlanningHorizon} of the current date tells which
 * dates select their week, and a week that is partly over is highlighted on the others only.
 */
public final class CalendarPanel extends JPanel {

    // Unscaled pixels: the gaps are scaled when the layout is created, and the decorations
    // when they are painted. The selection outline is drawn in the space between the rows, so it
    // never covers the today outline of a cell.
    private static final int CELL_GAP = 4;
    private static final int GRID_PADDING = 3;
    private static final float SELECTION_BORDER_WIDTH = 2.5f;
    private static final int FOCUS_INSET = 5;

    private static final String ACTION_PREVIOUS_WEEK = "focusPreviousWeek";
    private static final String ACTION_NEXT_WEEK = "focusNextWeek";
    private static final String ACTION_SELECT_WEEK = "selectFocusedWeek";
    private static final String ACTION_PREVIOUS_DAY = "focusPreviousDay";
    private static final String ACTION_NEXT_DAY = "focusNextDay";

    private final List<DayCell> cells = new ArrayList<>(CalendarMonth.CELL_COUNT);
    private final List<JLabel> dayNameLabels = new ArrayList<>(CalendarMonth.DAYS_PER_WEEK);
    private final RowGrid gridPanel = new RowGrid();

    private CalendarMonth visibleMonth;
    private PlanningHorizon horizon;
    private WorkSchedule workSchedule;
    private boolean weekSelectable = true;
    private LocalDate selectedWeekStart;
    private LocalDate hoveredWeekStart;
    private LocalDate focusedWeekStart;
    private Consumer<LocalDate> weekSelectionListener = weekStart -> {
    };
    private Predicate<LocalDate> dateCheck = date -> horizon.canSelectWeekOf(date);
    private Predicate<LocalDate> rowCheck = weekStart -> horizon.isReferenceWeek(weekStart);
    private CalendarPlan plan = CalendarPlan.NONE;
    private LocalDate hoveredDate;
    private LocalDate focusedDate;
    private Consumer<LocalDate> dateListener = date -> {
    };
    private Messages messages = Messages.english();
    private IntConsumer wheelListener = step -> {
    };
    private final WheelNavigation wheelNavigation;

    public CalendarPanel() {
        super(new BorderLayout(0, CalendarStyle.scale(CELL_GAP)));
        setBorder(CalendarStyle.padding(0, 8, 6, 8));
        add(createDayNamesPanel(), BorderLayout.NORTH);
        add(gridPanel, BorderLayout.CENTER);
        createCells();
        installKeyboardActions();
        gridPanel.addFocusListener(new FocusAdapter() {
            @Override
            public void focusGained(FocusEvent event) {
                gridPanel.repaint();
            }

            @Override
            public void focusLost(FocusEvent event) {
                gridPanel.repaint();
            }
        });
        wheelNavigation = WheelNavigation.install(this, this, step -> wheelListener.accept(step));
        applyTexts();
    }

    /** An unfinished movement of the wheel does not outlive the view. */
    @Override
    public void setVisible(boolean visible) {
        super.setVisible(visible);
        wheelNavigation.reset();
    }

    /**
     * Sets the listener told when the wheel asks for another month.
     *
     * @param listener receives -1 for the previous month or 1 for the next one
     */
    void setWheelListener(IntConsumer listener) {
        wheelListener = Objects.requireNonNull(listener, "Listener must not be null.");
    }

    /**
     * Shows the texts in another language. As for a theme change, only the presentation changes:
     * the month, the cycle and the selected, focused and hovered weeks are kept.
     */
    void applyLanguage(Messages messages) {
        this.messages = Objects.requireNonNull(messages, "Messages must not be null.");
        applyTexts();
        for (DayCell cell : cells) {
            cell.applyLanguage(messages);
        }
        revalidate();
        repaint();
    }

    private void applyTexts() {
        for (int column = 0; column < dayNameLabels.size(); column++) {
            DayOfWeek dayOfWeek = DayOfWeek.SUNDAY.plus(column);
            JLabel label = dayNameLabels.get(column);
            label.setText(messages.shortDayName(dayOfWeek));
            String fullName = messages.standaloneDayName(dayOfWeek);
            label.setToolTipText(isWeekend(dayOfWeek) ? messages.format("calendar.weekday.weekend", fullName) : fullName);
        }
        applyGridTexts();
    }

    private void applyGridTexts() {
        if (plan.selectable()) {
            gridPanel.getAccessibleContext().setAccessibleName(messages.text("calendar.days.accessibleName"));
            // The focused date first: it is what changes while the arrow keys move the focus.
            String instructions = messages.text("calendar.days.accessibleDescription");
            DayCell focused = cellOf(focusedDate);
            gridPanel.getAccessibleContext().setAccessibleDescription(focused == null ? instructions
                    : focused.getToolTipText() + ". " + instructions);
        } else {
            gridPanel.getAccessibleContext().setAccessibleName(messages.text("calendar.weeks.accessibleName"));
            gridPanel.getAccessibleContext().setAccessibleDescription(messages.text(weekSelectable
                    ? "calendar.weeks.accessibleDescription" : "calendar.weeks.notNeeded"));
        }
    }

    /**
     * Allows or refuses the selection of weeks, outside the vacation planner. While it is refused
     * there is no hover either, and the month can only be read.
     */
    void setWeekSelectable(boolean selectable) {
        weekSelectable = selectable;
        if (!selectable) {
            setHoveredWeekStart(null);
        }
        updateFocusable();
        applyGridTexts();
    }

    boolean isWeekSelectable() {
        return weekSelectable;
    }

    /** The grid is a Tab stop only while something in it can be chosen. */
    private void updateFocusable() {
        gridPanel.setFocusable(weekSelectable || plan.selectable());
    }

    /**
     * Marks the holidays and the vacation, and chooses between week and date interaction. The
     * month, the cycle and the selected week are kept.
     */
    void setPlan(CalendarPlan plan) {
        boolean modeChanged = plan.selectable() != this.plan.selectable();
        this.plan = Objects.requireNonNull(plan, "Plan must not be null.");
        updateFocusable();
        if (visibleMonth == null) {
            return;
        }
        if (modeChanged) {
            hoveredWeekStart = null;
            hoveredDate = null;
            focusedDate = initialFocusedDate();
        }
        refreshCells();
        applyGridTexts();
    }

    /** Sets the listener told which date the user chooses in the vacation planner. */
    void setDateListener(Consumer<LocalDate> listener) {
        dateListener = Objects.requireNonNull(listener, "Listener must not be null.");
    }

    /** The vacation start if it is in the grid, else today, else the first day of the month. */
    private LocalDate initialFocusedDate() {
        if (plan.selectedStart() != null && visibleMonth.contains(plan.selectedStart())) {
            return plan.selectedStart();
        }
        return visibleMonth.isInMonth(horizon.asOf()) ? horizon.asOf() : visibleMonth.getYearMonth().atDay(1);
    }

    /** The selected week if the user could select it in the grid now, else the first one they can, or null. */
    private LocalDate initialFocusedWeek() {
        return isVisible(selectedWeekStart) && horizon.isReferenceWeek(selectedWeekStart) ? selectedWeekStart
                : visibleMonth.getWeekStarts().stream().filter(horizon::isReferenceWeek).findFirst().orElse(null);
    }

    /**
     * Shows a month in the grid. The selection is kept; the hover is cleared. The keyboard focus
     * stays where it is if only the current date changed and it can still be there.
     *
     * @param month the month to show
     * @param today the current system date, highlighted when visible
     */
    public void showMonth(CalendarMonth month, LocalDate today) {
        PlanningHorizon current = new PlanningHorizon(today);
        boolean dayChanged = month.equals(visibleMonth) && !current.equals(horizon);
        visibleMonth = Objects.requireNonNull(month, "Month must not be null.");
        horizon = current;
        hoveredWeekStart = null;
        if (!dayChanged || focusedWeekStart == null || !horizon.isReferenceWeek(focusedWeekStart)) {
            focusedWeekStart = initialFocusedWeek();
        }
        hoveredDate = null;
        if (!dayChanged || !horizon.includes(focusedDate)) {
            focusedDate = initialFocusedDate();
        }
        refreshCells();
        applyGridTexts();
    }

    /**
     * Sets the schedule whose work modes color the calendar, or removes the colors.
     *
     * @param schedule the active schedule, or null when there is none; one that is not hybrid
     *                 colors nothing
     */
    public void setWorkSchedule(WorkSchedule schedule) {
        workSchedule = schedule;
        if (visibleMonth != null) {
            refreshCells();
        }
    }

    public WorkSchedule getWorkSchedule() {
        return workSchedule;
    }

    /**
     * Takes the colors of the installed theme after a theme change. Only the presentation
     * changes: the visible month, the cycle, the selected, focused and hovered weeks are kept, and
     * the cells are reused. The row decorations read their colors when they are painted.
     */
    void refreshTheme() {
        for (int column = 0; column < dayNameLabels.size(); column++) {
            applyDayNameColor(dayNameLabels.get(column), DayOfWeek.SUNDAY.plus(column));
        }
        for (DayCell cell : cells) {
            cell.refreshTheme();
        }
        revalidate();
        repaint();
    }

    private void refreshCells() {
        List<LocalDate> dates = visibleMonth.getDates();
        for (int index = 0; index < CalendarMonth.CELL_COUNT; index++) {
            LocalDate date = dates.get(index);
            cells.get(index).showDate(date, visibleMonth.isInMonth(date), date.equals(horizon.asOf()),
                    horizon.workModeOf(date, workSchedule).orElse(null), horizon.phaseOf(date, workSchedule));
            cells.get(index).showStatus(plan.overlay().statusOf(date, horizon));
        }
        revalidate();
        repaint();
    }


    /**
     * Sets the listener notified when the user selects a week with the mouse or the keyboard.
     * It is not notified by {@link #setSelectedWeekStart(LocalDate)}.
     *
     * @param listener receives the Sunday of the selected week
     */
    public void setWeekSelectionListener(Consumer<LocalDate> listener) {
        weekSelectionListener = Objects.requireNonNull(listener, "Listener must not be null.");
    }

    /**
     * Sets who decides whether what the user acted on selects a week, before anything changes. The
     * day may have changed since the calendar was drawn, so a check may show another date or month
     * here first; it is given what the user acted on, not what took its place.
     *
     * @param ofDate accepts the date that was clicked
     * @param ofRow  accepts the Sunday of the row the keyboard acts on, which may itself be past
     */
    void setWeekChecks(Predicate<LocalDate> ofDate, Predicate<LocalDate> ofRow) {
        dateCheck = Objects.requireNonNull(ofDate, "Check must not be null.");
        rowCheck = Objects.requireNonNull(ofRow, "Check must not be null.");
    }

    /**
     * Shows a week as selected, or clears the selection. A week that is over stays selected, as the
     * reference of a cycle saved long ago, but nothing of it is highlighted.
     *
     * @param weekStart the Sunday of the week to select, or null to clear the selection
     * @throws IllegalArgumentException if {@code weekStart} is not a Sunday
     */
    public void setSelectedWeekStart(LocalDate weekStart) {
        if (weekStart != null && weekStart.getDayOfWeek() != WorkSchedule.WEEK_START) {
            throw new IllegalArgumentException("Week start must be a Sunday, but was " + weekStart + ".");
        }
        selectedWeekStart = weekStart;
        gridPanel.repaint();
    }

    public LocalDate getSelectedWeekStart() {
        return selectedWeekStart;
    }

    public CalendarMonth getVisibleMonth() {
        return visibleMonth;
    }

    LocalDate getHoveredWeekStart() {
        return hoveredWeekStart;
    }

    LocalDate getFocusedWeekStart() {
        return focusedWeekStart;
    }

    JComponent getGrid() {
        return gridPanel;
    }

    List<DayCell> getCells() {
        return List.copyOf(cells);
    }

    List<JLabel> getDayNameLabels() {
        return List.copyOf(dayNameLabels);
    }

    LocalDate getHoveredDate() {
        return hoveredDate;
    }

    LocalDate getFocusedDate() {
        return focusedDate;
    }

    CalendarPlan getPlan() {
        return plan;
    }

    private DayCell cellOf(LocalDate date) {
        return date == null || visibleMonth == null || !visibleMonth.contains(date) ? null
                : cells.get(Math.toIntExact(ChronoUnit.DAYS.between(visibleMonth.getFirstVisibleDay(), date)));
    }

    /** Moves the keyboard focus by days within the visible grid and the dates to plan, in the vacation planner. */
    void moveDateFocus(int days) {
        if (focusedDate != null && visibleMonth.contains(focusedDate.plusDays(days))
                && horizon.includes(focusedDate.plusDays(days))) {
            focusedDate = focusedDate.plusDays(days);
            applyGridTexts();
            gridPanel.repaint();
            scrollTo(focusedDate);
        }
    }

    /** Reports the date that has the keyboard focus, in the vacation planner. Nothing is chosen in a hidden view. */
    void chooseFocusedDate() {
        if (focusedDate != null && isVisible()) {
            dateListener.accept(focusedDate);
        }
    }

    /** Moves the keyboard focus to another row that can be selected, without leaving the visible grid. */
    void moveFocus(int rowDelta) {
        if (visibleMonth == null || !weekSelectable || focusedWeekStart == null) {
            return;
        }
        List<LocalDate> rows = visibleMonth.getWeekStarts().stream().filter(horizon::isReferenceWeek).toList();
        focusedWeekStart = rows.get(Math.clamp(rows.indexOf(focusedWeekStart) + rowDelta, 0, rows.size() - 1));
        gridPanel.repaint();
        scrollTo(focusedWeekStart);
    }

    /** Shows a date where the window is so small that its content scrolls. */
    private void scrollTo(LocalDate date) {
        Reveal.show(cellOf(date));
    }

    /** Selects the week that currently has the keyboard focus. A hidden view does not: the annual one is shown then. */
    void selectFocusedWeek() {
        LocalDate weekStart = focusedWeekStart;
        if (weekStart != null && weekSelectable && isVisible() && rowCheck.test(weekStart)) {
            selectWeek(weekStart);
        }
    }

    /** Selects a week for the user, once it has been accepted, and gives it the keyboard focus. */
    private void selectWeek(LocalDate weekStart) {
        focusedWeekStart = weekStart;
        gridPanel.repaint();
        if (!weekStart.equals(selectedWeekStart)) {
            selectedWeekStart = weekStart;
            weekSelectionListener.accept(weekStart);
        }
    }

    private void setHoveredWeekStart(LocalDate weekStart) {
        // Repainting only on an actual change keeps the row steady while the pointer moves
        // between the cells, labels and gaps of the same week.
        if (!Objects.equals(weekStart, hoveredWeekStart)) {
            hoveredWeekStart = weekStart;
            gridPanel.repaint();
        }
    }

    private boolean isVisible(LocalDate weekStart) {
        return weekStart != null && visibleMonth != null && visibleMonth.containsWeek(weekStart);
    }

    private JPanel createDayNamesPanel() {
        JPanel dayNamesPanel = new JPanel(new GridLayout(1, CalendarMonth.DAYS_PER_WEEK, CalendarStyle.scale(CELL_GAP), 0));
        dayNamesPanel.setBorder(CalendarStyle.padding(0, GRID_PADDING, 0, GRID_PADDING));
        for (int column = 0; column < CalendarMonth.DAYS_PER_WEEK; column++) {
            DayOfWeek dayOfWeek = DayOfWeek.SUNDAY.plus(column);
            JLabel label = new JLabel("", SwingConstants.CENTER);
            label.putClientProperty(FlatClientProperties.STYLE_CLASS, CalendarStyle.STYLE_DAY_NAME);
            applyDayNameColor(label, dayOfWeek);
            dayNameLabels.add(label);
            dayNamesPanel.add(label);
        }
        return dayNamesPanel;
    }

    private static void applyDayNameColor(JLabel label, DayOfWeek dayOfWeek) {
        label.setForeground(CalendarStyle.color(
                isWeekend(dayOfWeek) ? CalendarStyle.WEEKEND_DAY_NAME_TEXT : CalendarStyle.DAY_NAME_TEXT));
    }

    private static boolean isWeekend(DayOfWeek dayOfWeek) {
        return dayOfWeek == DayOfWeek.SATURDAY || dayOfWeek == DayOfWeek.SUNDAY;
    }

    private void createCells() {
        RowMouseHandler mouseHandler = new RowMouseHandler();
        gridPanel.addMouseListener(mouseHandler);
        gridPanel.addMouseMotionListener(mouseHandler);
        for (int index = 0; index < CalendarMonth.CELL_COUNT; index++) {
            DayCell cell = new DayCell();
            // Every component of the row reports to the same handler, so child components
            // never swallow the hover or the click of their week.
            for (JComponent component : cell.getInteractiveComponents()) {
                component.addMouseListener(mouseHandler);
                component.addMouseMotionListener(mouseHandler);
            }
            cells.add(cell);
            gridPanel.add(cell);
        }
    }

    private void installKeyboardActions() {
        InputMap inputMap = gridPanel.getInputMap(JComponent.WHEN_FOCUSED);
        inputMap.put(KeyStroke.getKeyStroke(KeyEvent.VK_LEFT, 0), ACTION_PREVIOUS_DAY);
        inputMap.put(KeyStroke.getKeyStroke(KeyEvent.VK_RIGHT, 0), ACTION_NEXT_DAY);
        inputMap.put(KeyStroke.getKeyStroke(KeyEvent.VK_UP, 0), ACTION_PREVIOUS_WEEK);
        inputMap.put(KeyStroke.getKeyStroke(KeyEvent.VK_DOWN, 0), ACTION_NEXT_WEEK);
        inputMap.put(KeyStroke.getKeyStroke(KeyEvent.VK_ENTER, 0), ACTION_SELECT_WEEK);
        inputMap.put(KeyStroke.getKeyStroke(KeyEvent.VK_SPACE, 0), ACTION_SELECT_WEEK);

        ActionMap actionMap = gridPanel.getActionMap();
        actionMap.put(ACTION_PREVIOUS_WEEK, new AbstractAction() {
            @Override
            public void actionPerformed(ActionEvent event) {
                if (plan.selectable()) {
                    moveDateFocus(-CalendarMonth.DAYS_PER_WEEK);
                } else {
                    moveFocus(-1);
                }
            }
        });
        actionMap.put(ACTION_PREVIOUS_DAY, new DayStep(-1));
        actionMap.put(ACTION_NEXT_DAY, new DayStep(1));
        actionMap.put(ACTION_NEXT_WEEK, new AbstractAction() {
            @Override
            public void actionPerformed(ActionEvent event) {
                if (plan.selectable()) {
                    moveDateFocus(CalendarMonth.DAYS_PER_WEEK);
                } else {
                    moveFocus(1);
                }
            }
        });
        actionMap.put(ACTION_SELECT_WEEK, new AbstractAction() {
            @Override
            public void actionPerformed(ActionEvent event) {
                if (plan.selectable()) {
                    chooseFocusedDate();
                } else {
                    selectFocusedWeek();
                }
            }
        });
    }

    /** Left and Right: a day in the vacation planner, nothing while weeks are selected. */
    private final class DayStep extends AbstractAction {

        private final int days;

        DayStep(int days) {
            this.days = days;
        }

        @Override
        public boolean isEnabled() {
            return plan.selectable();
        }

        @Override
        public void actionPerformed(ActionEvent event) {
            moveDateFocus(days);
        }
    }

    /** Returns the date under a point of the grid, its share of the gaps included, or null outside. */
    private LocalDate dateAt(Point gridPoint) {
        LocalDate weekStart = gridPanel.contains(gridPoint) ? weekStartAt(gridPoint) : null;
        if (weekStart == null) {
            return null;
        }
        for (int column = CalendarMonth.DAYS_PER_WEEK - 1; column > 0; column--) {
            if (gridPoint.x >= cells.get(column).getX() - CalendarStyle.scale(CELL_GAP) / 2) {
                return weekStart.plusDays(column);
            }
        }
        return weekStart;
    }

    private void setHoveredDate(LocalDate date) {
        LocalDate hovered = date != null && horizon.includes(date) && plan.canStartOn(date) ? date : null;
        if (!Objects.equals(hovered, hoveredDate)) {
            hoveredDate = hovered;
            gridPanel.repaint();
        }
    }

    private void paintDateDecorations(Graphics2D graphics, float arc) {
        if (cellOf(hoveredDate) != null) {
            graphics.setColor(CalendarStyle.color(CalendarStyle.WEEK_HOVER_FILL));
            graphics.fill(roundRect(dateBounds(hoveredDate), 0f, arc));
        }
        if (cellOf(plan.selectedStart()) != null) {
            float strokeWidth = CalendarStyle.scale(SELECTION_BORDER_WIDTH);
            graphics.setColor(CalendarStyle.color(CalendarStyle.WEEK_SELECTION_OUTLINE));
            graphics.setStroke(new BasicStroke(strokeWidth));
            graphics.draw(roundRect(dateBounds(plan.selectedStart()), strokeWidth / 2f, arc - strokeWidth / 2f));
        }
        if (gridPanel.isFocusOwner() && cellOf(focusedDate) != null) {
            paintFocus(graphics, dateBounds(focusedDate));
        }
    }

    private Rectangle dateBounds(LocalDate date) {
        Rectangle bounds = cellOf(date).getBounds();
        int halfGap = CalendarStyle.scale(CELL_GAP) / 2;
        bounds.grow(halfGap, halfGap);
        return bounds;
    }

    private static void paintFocus(Graphics2D graphics, Rectangle bounds) {
        float dash = CalendarStyle.scale(3f);
        graphics.setColor(CalendarStyle.color(CalendarStyle.WEEK_FOCUS_OUTLINE));
        graphics.setStroke(new BasicStroke(CalendarStyle.scale(1f), BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER,
                10f, new float[] {dash, dash}, 0f));
        graphics.draw(roundRect(bounds, CalendarStyle.scale(FOCUS_INSET) + 0.5f, 0f));
    }

    /** Returns the week under a point of the grid, or null when no month is laid out. */
    private LocalDate weekStartAt(Point gridPoint) {
        if (visibleMonth == null || gridPanel.getHeight() == 0) {
            return null;
        }
        // Each gap between two rows is split between them, so the pointer never falls "between" weeks.
        for (int row = CalendarMonth.WEEK_COUNT - 1; row > 0; row--) {
            int rowTop = cells.get(row * CalendarMonth.DAYS_PER_WEEK).getY();
            if (gridPoint.y >= rowTop - CalendarStyle.scale(CELL_GAP) / 2) {
                return visibleMonth.getWeekStart(row);
            }
        }
        return visibleMonth.getWeekStart(0);
    }

    /** The dates of a visible row that select it, those left of its week, with their gaps; or null if none does. */
    Rectangle rowBounds(LocalDate weekStart) {
        if (!isVisible(weekStart) || !horizon.isReferenceWeek(weekStart)) {
            return null;
        }
        Rectangle bounds = cellOf(horizon.from(weekStart)).getBounds();
        bounds.add(cellOf(weekStart.plusDays(CalendarMonth.DAYS_PER_WEEK - 1L)).getBounds());
        int halfGap = CalendarStyle.scale(CELL_GAP) / 2;
        bounds.grow(halfGap, halfGap);
        return bounds;
    }

    private void paintRowDecorations(Graphics2D graphics) {
        graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        graphics.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
        float arc = CalendarStyle.scale((float) CalendarStyle.size(CalendarStyle.WEEK_ARC));
        if (plan.selectable()) {
            paintDateDecorations(graphics, arc);
            return;
        }
        Rectangle hovered = rowBounds(hoveredWeekStart);
        if (hovered != null && !hoveredWeekStart.equals(selectedWeekStart)) {
            graphics.setColor(CalendarStyle.color(CalendarStyle.WEEK_HOVER_FILL));
            graphics.fill(roundRect(hovered, 0f, arc));
        }
        Rectangle bounds = rowBounds(selectedWeekStart);
        if (bounds != null) {
            float strokeWidth = CalendarStyle.scale(SELECTION_BORDER_WIDTH);
            graphics.setColor(CalendarStyle.color(CalendarStyle.WEEK_SELECTION_FILL));
            graphics.fill(roundRect(bounds, 0f, arc));
            graphics.setColor(CalendarStyle.color(CalendarStyle.WEEK_SELECTION_OUTLINE));
            graphics.setStroke(new BasicStroke(strokeWidth));
            // Inset by half the stroke, so the outline stays inside the row bounds.
            graphics.draw(roundRect(bounds, strokeWidth / 2f, arc - strokeWidth / 2f));
        }
        Rectangle focused = rowBounds(focusedWeekStart);
        if (gridPanel.isFocusOwner() && focused != null) {
            paintFocus(graphics, focused);
        }
    }

    private static RoundRectangle2D roundRect(Rectangle bounds, float inset, float arc) {
        return new RoundRectangle2D.Float(bounds.x + inset, bounds.y + inset,
                bounds.width - 2 * inset, bounds.height - 2 * inset, arc, arc);
    }

    /** Grid of day cells with the row decorations painted on top of them. */
    private final class RowGrid extends JPanel implements Reveal.FocusedPart {

        RowGrid() {
            super(new GridLayout(CalendarMonth.WEEK_COUNT, CalendarMonth.DAYS_PER_WEEK,
                    CalendarStyle.scale(CELL_GAP), CalendarStyle.scale(CELL_GAP)));
            setBorder(CalendarStyle.padding(GRID_PADDING, GRID_PADDING, GRID_PADDING, GRID_PADDING));
            setFocusable(true);
        }

        /** The date or the week the arrow keys move from. */
        @Override
        public Rectangle getFocusedPart() {
            LocalDate date = plan.selectable() ? focusedDate : focusedWeekStart;
            DayCell cell = date == null ? null : cellOf(date);
            if (cell == null) {
                return null;
            }
            return plan.selectable() ? cell.getBounds() : cell.getBounds().union(
                    cellOf(date.plusDays(CalendarMonth.DAYS_PER_WEEK - 1L)).getBounds());
        }

        @Override
        public void paint(Graphics graphics) {
            super.paint(graphics);
            Graphics2D decorations = (Graphics2D) graphics.create();
            try {
                paintRowDecorations(decorations);
            } finally {
                decorations.dispose();
            }
        }

        // A repaint of a single cell must start here, otherwise it would erase the row decorations
        // painted over that cell.
        @Override
        protected boolean isPaintingOrigin() {
            return true;
        }
    }

    /** Translates pointer events from any component of the grid into week hover and selection. */
    private final class RowMouseHandler extends MouseAdapter {

        @Override
        public void mouseEntered(MouseEvent event) {
            hover(event);
        }

        @Override
        public void mouseMoved(MouseEvent event) {
            hover(event);
        }

        private void hover(MouseEvent event) {
            if (plan.selectable()) {
                setHoveredDate(dateAt(toGrid(event)));
            } else if (weekSelectable) {
                LocalDate date = dateAt(toGrid(event));
                setHoveredWeekStart(date != null && horizon.canSelectWeekOf(date) ? WorkSchedule.weekStartOf(date) : null);
            }
        }

        @Override
        public void mouseExited(MouseEvent event) {
            // Leaving a cell for its neighbor or for a gap keeps the pointer inside the grid:
            // only leaving the grid itself clears the hover.
            if (!gridPanel.contains(toGrid(event))) {
                setHoveredWeekStart(null);
                setHoveredDate(null);
            }
        }

        @Override
        public void mousePressed(MouseEvent event) {
            // A press that reaches a hidden view does not move its focus either.
            if (!isVisible() || !SwingUtilities.isLeftMouseButton(event)) {
                return;
            }
            if (plan.selectable()) {
                LocalDate date = dateAt(toGrid(event));
                if (date != null && horizon.includes(date)) {
                    gridPanel.requestFocusInWindow(FocusEvent.Cause.MOUSE_EVENT);
                    focusedDate = date;
                    applyGridTexts();
                    gridPanel.repaint();
                }
                if (date != null) {
                    // The listener also tells why a vacation cannot start on it.
                    dateListener.accept(date);
                }
                return;
            }
            LocalDate date = weekSelectable ? dateAt(toGrid(event)) : null;
            if (date != null && dateCheck.test(date)) {
                gridPanel.requestFocusInWindow(FocusEvent.Cause.MOUSE_EVENT);
                selectWeek(WorkSchedule.weekStartOf(date));
            }
        }

        private Point toGrid(MouseEvent event) {
            return SwingUtilities.convertPoint(event.getComponent(), event.getPoint(), gridPanel);
        }
    }
}
