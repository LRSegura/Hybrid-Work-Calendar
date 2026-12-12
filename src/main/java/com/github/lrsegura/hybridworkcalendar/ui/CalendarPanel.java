package com.github.lrsegura.hybridworkcalendar.ui;

import java.awt.BasicStroke;
import java.awt.BorderLayout;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GridLayout;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.event.ActionEvent;
import java.awt.event.FocusAdapter;
import java.awt.event.FocusEvent;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.format.TextStyle;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.function.Consumer;

import javax.swing.AbstractAction;
import javax.swing.ActionMap;
import javax.swing.BorderFactory;
import javax.swing.InputMap;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.KeyStroke;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;

import com.github.lrsegura.hybridworkcalendar.domain.CalendarMonth;
import com.github.lrsegura.hybridworkcalendar.domain.WorkMode;
import com.github.lrsegura.hybridworkcalendar.domain.WorkSchedule;

/**
 * Large, resizable monthly calendar: a header row with the day names and a stable grid of
 * six weeks by seven days (Sunday to Saturday).
 *
 * <p>The row is the unit of interaction: hovering or clicking any day, weekends included,
 * highlights or selects the whole week, identified by its Sunday. Rows can also be focused with
 * the arrow keys and selected with Enter or Space. Selection survives month navigation; the
 * hover is cleared whenever another month is shown.
 *
 * <p>Work modes come from the active {@link WorkSchedule}; the panel only decides that weekends
 * are shown without a work color.
 */
public final class CalendarPanel extends JPanel {

    private static final int CELL_GAP = 4;
    private static final int GRID_PADDING = 3;
    private static final int SELECTION_BORDER_WIDTH = 3;
    private static final int FOCUS_INSET = 5;
    private static final int CORNER_ARC = 8;

    private static final String ACTION_PREVIOUS_WEEK = "focusPreviousWeek";
    private static final String ACTION_NEXT_WEEK = "focusNextWeek";
    private static final String ACTION_SELECT_WEEK = "selectFocusedWeek";

    private final List<DayCell> cells = new ArrayList<>(CalendarMonth.CELL_COUNT);
    private final List<JLabel> dayNameLabels = new ArrayList<>(CalendarMonth.DAYS_PER_WEEK);
    private final RowGrid gridPanel = new RowGrid();

    private CalendarMonth visibleMonth;
    private LocalDate today;
    private WorkSchedule workSchedule;
    private LocalDate selectedWeekStart;
    private LocalDate hoveredWeekStart;
    private LocalDate focusedWeekStart;
    private Consumer<LocalDate> weekSelectionListener = weekStart -> {
    };

    public CalendarPanel() {
        super(new BorderLayout(0, CELL_GAP));
        setBorder(BorderFactory.createEmptyBorder(0, 8, 8, 8));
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
    }

    /**
     * Shows a month in the grid. The selection is kept; the hover is cleared.
     *
     * @param month the month to show
     * @param today the current system date, highlighted when visible
     */
    public void showMonth(CalendarMonth month, LocalDate today) {
        visibleMonth = Objects.requireNonNull(month, "Month must not be null.");
        this.today = Objects.requireNonNull(today, "Today must not be null.");
        hoveredWeekStart = null;
        focusedWeekStart = isVisible(selectedWeekStart) ? selectedWeekStart : month.getWeekStart(0);
        refreshCells();
    }

    /**
     * Sets the cycle whose work modes color the calendar, or removes the colors.
     *
     * @param schedule the active cycle, or null when no cycle is active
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

    private void refreshCells() {
        List<LocalDate> dates = visibleMonth.getDates();
        for (int index = 0; index < CalendarMonth.CELL_COUNT; index++) {
            LocalDate date = dates.get(index);
            cells.get(index).showDate(date, visibleMonth.isInMonth(date), date.equals(today), workModeOf(date));
        }
        revalidate();
        repaint();
    }

    private WorkMode workModeOf(LocalDate date) {
        // The domain classifies every day by its week; weekends simply carry no work color.
        if (workSchedule == null || CalendarMonth.isWeekend(date)) {
            return null;
        }
        return workSchedule.getWorkMode(date);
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
     * Shows a week as selected, or clears the selection.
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

    /** Moves the keyboard focus to another row of the visible grid, without leaving it. */
    void moveFocus(int rowDelta) {
        if (visibleMonth == null) {
            return;
        }
        int currentRow = Math.max(0, visibleMonth.getWeekStarts().indexOf(focusedWeekStart));
        int targetRow = Math.clamp(currentRow + rowDelta, 0, CalendarMonth.WEEK_COUNT - 1);
        focusedWeekStart = visibleMonth.getWeekStart(targetRow);
        gridPanel.repaint();
    }

    /** Selects the week that currently has the keyboard focus. */
    void selectFocusedWeek() {
        if (focusedWeekStart != null) {
            selectWeek(focusedWeekStart);
        }
    }

    private void selectWeek(LocalDate weekStart) {
        if (weekStart.equals(selectedWeekStart)) {
            return;
        }
        selectedWeekStart = weekStart;
        gridPanel.repaint();
        weekSelectionListener.accept(weekStart);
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
        JPanel dayNamesPanel = new JPanel(new GridLayout(1, CalendarMonth.DAYS_PER_WEEK, CELL_GAP, 0));
        dayNamesPanel.setBorder(BorderFactory.createEmptyBorder(0, GRID_PADDING, 0, GRID_PADDING));
        for (int column = 0; column < CalendarMonth.DAYS_PER_WEEK; column++) {
            DayOfWeek dayOfWeek = DayOfWeek.SUNDAY.plus(column);
            JLabel label = new JLabel(dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.ENGLISH),
                    SwingConstants.CENTER);
            label.setFont(label.getFont().deriveFont(Font.BOLD, CalendarStyle.HEADER_FONT_SIZE));
            boolean weekend = dayOfWeek == DayOfWeek.SATURDAY || dayOfWeek == DayOfWeek.SUNDAY;
            label.setForeground(weekend ? CalendarStyle.NON_WORKING_DAY_TEXT : CalendarStyle.DAY_TEXT);
            label.setToolTipText(dayOfWeek.getDisplayName(TextStyle.FULL, Locale.ENGLISH)
                    + (weekend ? " — Non-working day" : ""));
            dayNameLabels.add(label);
            dayNamesPanel.add(label);
        }
        return dayNamesPanel;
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
        inputMap.put(KeyStroke.getKeyStroke(KeyEvent.VK_UP, 0), ACTION_PREVIOUS_WEEK);
        inputMap.put(KeyStroke.getKeyStroke(KeyEvent.VK_DOWN, 0), ACTION_NEXT_WEEK);
        inputMap.put(KeyStroke.getKeyStroke(KeyEvent.VK_ENTER, 0), ACTION_SELECT_WEEK);
        inputMap.put(KeyStroke.getKeyStroke(KeyEvent.VK_SPACE, 0), ACTION_SELECT_WEEK);

        ActionMap actionMap = gridPanel.getActionMap();
        actionMap.put(ACTION_PREVIOUS_WEEK, new AbstractAction() {
            @Override
            public void actionPerformed(ActionEvent event) {
                moveFocus(-1);
            }
        });
        actionMap.put(ACTION_NEXT_WEEK, new AbstractAction() {
            @Override
            public void actionPerformed(ActionEvent event) {
                moveFocus(1);
            }
        });
        actionMap.put(ACTION_SELECT_WEEK, new AbstractAction() {
            @Override
            public void actionPerformed(ActionEvent event) {
                selectFocusedWeek();
            }
        });
    }

    /** Returns the week under a point of the grid, or null when no month is laid out. */
    private LocalDate weekStartAt(Point gridPoint) {
        if (visibleMonth == null || gridPanel.getHeight() == 0) {
            return null;
        }
        // Each gap between two rows is split between them, so the pointer never falls "between" weeks.
        for (int row = CalendarMonth.WEEK_COUNT - 1; row > 0; row--) {
            int rowTop = cells.get(row * CalendarMonth.DAYS_PER_WEEK).getY();
            if (gridPoint.y >= rowTop - CELL_GAP / 2) {
                return visibleMonth.getWeekStart(row);
            }
        }
        return visibleMonth.getWeekStart(0);
    }

    private Rectangle rowBounds(LocalDate weekStart) {
        int row = visibleMonth.getWeekStarts().indexOf(weekStart);
        Rectangle bounds = cells.get(row * CalendarMonth.DAYS_PER_WEEK).getBounds();
        bounds.add(cells.get(row * CalendarMonth.DAYS_PER_WEEK + CalendarMonth.DAYS_PER_WEEK - 1).getBounds());
        bounds.grow(CELL_GAP / 2, CELL_GAP / 2);
        return bounds;
    }

    private void paintRowDecorations(Graphics2D graphics) {
        graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        if (isVisible(hoveredWeekStart) && !hoveredWeekStart.equals(selectedWeekStart)) {
            Rectangle bounds = rowBounds(hoveredWeekStart);
            graphics.setColor(CalendarStyle.ROW_HOVER_FILL);
            graphics.fillRoundRect(bounds.x, bounds.y, bounds.width, bounds.height, CORNER_ARC, CORNER_ARC);
        }
        if (isVisible(selectedWeekStart)) {
            Rectangle bounds = rowBounds(selectedWeekStart);
            graphics.setColor(CalendarStyle.ROW_SELECTION_FILL);
            graphics.fillRoundRect(bounds.x, bounds.y, bounds.width, bounds.height, CORNER_ARC, CORNER_ARC);
            graphics.setColor(CalendarStyle.ROW_SELECTION_BORDER);
            graphics.setStroke(new BasicStroke(SELECTION_BORDER_WIDTH));
            int half = SELECTION_BORDER_WIDTH / 2;
            graphics.drawRoundRect(bounds.x + half, bounds.y + half,
                    bounds.width - SELECTION_BORDER_WIDTH, bounds.height - SELECTION_BORDER_WIDTH,
                    CORNER_ARC, CORNER_ARC);
        }
        if (gridPanel.isFocusOwner() && isVisible(focusedWeekStart)) {
            Rectangle bounds = rowBounds(focusedWeekStart);
            bounds.grow(-FOCUS_INSET, -FOCUS_INSET);
            graphics.setColor(CalendarStyle.ROW_FOCUS_BORDER);
            graphics.setStroke(new BasicStroke(1f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER, 10f,
                    new float[] {3f, 3f}, 0f));
            graphics.drawRect(bounds.x, bounds.y, bounds.width - 1, bounds.height - 1);
        }
    }

    /** Grid of day cells with the row decorations painted on top of them. */
    private final class RowGrid extends JPanel {

        RowGrid() {
            super(new GridLayout(CalendarMonth.WEEK_COUNT, CalendarMonth.DAYS_PER_WEEK, CELL_GAP, CELL_GAP));
            setBorder(BorderFactory.createEmptyBorder(GRID_PADDING, GRID_PADDING, GRID_PADDING, GRID_PADDING));
            setFocusable(true);
            getAccessibleContext().setAccessibleName("Calendar weeks");
            getAccessibleContext().setAccessibleDescription(
                    "Use the Up and Down arrow keys to move between weeks and Enter or Space to select one.");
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
            setHoveredWeekStart(weekStartAt(toGrid(event)));
        }

        @Override
        public void mouseMoved(MouseEvent event) {
            setHoveredWeekStart(weekStartAt(toGrid(event)));
        }

        @Override
        public void mouseExited(MouseEvent event) {
            // Leaving a cell for its neighbor or for a gap keeps the pointer inside the grid:
            // only leaving the grid itself clears the hover.
            if (!gridPanel.contains(toGrid(event))) {
                setHoveredWeekStart(null);
            }
        }

        @Override
        public void mousePressed(MouseEvent event) {
            if (!SwingUtilities.isLeftMouseButton(event)) {
                return;
            }
            LocalDate weekStart = weekStartAt(toGrid(event));
            if (weekStart != null) {
                gridPanel.requestFocusInWindow();
                focusedWeekStart = weekStart;
                selectWeek(weekStart);
                gridPanel.repaint();
            }
        }

        private Point toGrid(MouseEvent event) {
            return SwingUtilities.convertPoint(event.getComponent(), event.getPoint(), gridPanel);
        }
    }
}
