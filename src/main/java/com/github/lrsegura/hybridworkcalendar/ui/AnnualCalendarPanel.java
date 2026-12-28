package com.github.lrsegura.hybridworkcalendar.ui;

import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Container;
import java.awt.Dimension;
import java.awt.Insets;
import java.awt.LayoutManager;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.event.ActionEvent;
import java.awt.event.FocusEvent;
import java.awt.event.FocusListener;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.time.LocalDate;
import java.time.Month;
import java.time.Year;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.IntConsumer;
import java.util.function.Predicate;

import javax.swing.AbstractAction;
import javax.swing.BorderFactory;
import javax.swing.JComponent;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JViewport;
import javax.swing.KeyStroke;
import javax.swing.Scrollable;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;

import com.github.lrsegura.hybridworkcalendar.domain.CalendarMonth;
import com.github.lrsegura.hybridworkcalendar.domain.PlanningHorizon;
import com.github.lrsegura.hybridworkcalendar.domain.WorkSchedule;
import com.github.lrsegura.hybridworkcalendar.i18n.Messages;

/**
 * Annual overview: the twelve months of one year, January to December, as miniature calendars in
 * chronological, row-major order. Up to four months share a row; fewer when the months would not
 * fit side by side, and the area scrolls vertically when the months do not fit in its height.
 *
 * <p>It is a view of the state {@link MainPanel} owns: it receives the year, the current date and
 * the active schedule, and reports the month the user opens and what the user selects. It reads and
 * writes no file and keeps no schedule of its own.
 *
 * <p>What a date does depends on the state it is given: in the vacation planner (RF-17) it can start
 * the vacation; otherwise, while the chosen schedule type has a reference week (RF-19), it selects
 * its whole week, Sunday to Saturday, as a row of the monthly calendar does. A week is identified by
 * its Sunday, and shown on its dates of the year, in whichever months they are. While something can
 * be chosen, the grid of months is one Tab stop, before the month headings, whose arrow keys move a
 * focused date through the year. Past dates can only be read (RF-25): they select nothing, the
 * focus does not reach them, and no week is highlighted on them.
 */
final class AnnualCalendarPanel extends JPanel {

    /** Most months side by side: four columns by three rows at the usual window size. */
    static final int MAX_COLUMNS = 4;
    // Unscaled pixels, scaled when the layout is created. The horizontal gap is visible to tests.
    static final int MONTH_HORIZONTAL_GAP = 20;
    private static final int MONTH_VERTICAL_GAP = 10;
    private static final int SCROLL_UNIT = 16;

    private final List<CompactMonthPanel> monthPanels = new ArrayList<>(Month.values().length);
    private final MonthGrid monthGrid = new MonthGrid();
    private final JScrollPane scrollPane = new JScrollPane(monthGrid,
            JScrollPane.VERTICAL_SCROLLBAR_AS_NEEDED, JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);

    private Year year;
    private Messages messages = Messages.english();
    private PlanningHorizon horizon;
    private WorkSchedule workSchedule;
    private Consumer<YearMonth> monthOpenedListener = yearMonth -> {
    };
    private CalendarPlan plan = CalendarPlan.NONE;
    private LocalDate hoveredDate;
    private LocalDate focusedDate;
    private Consumer<LocalDate> dateListener = date -> {
    };
    private boolean weekSelectable;
    private LocalDate selectedWeekStart;
    private Consumer<LocalDate> weekSelectionListener = weekStart -> {
    };
    private Predicate<LocalDate> dateCheck = date -> horizon.canSelectWeekOf(date);
    private IntConsumer wheelListener = step -> {
    };
    private final WheelNavigation wheelNavigation;

    AnnualCalendarPanel() {
        super(new BorderLayout());
        setBorder(CalendarStyle.padding(0, 8, 6, 8));
        for (Month month : Month.values()) {
            CompactMonthPanel monthPanel = new CompactMonthPanel(month, yearMonth -> monthOpenedListener.accept(yearMonth));
            monthPanels.add(monthPanel);
            monthGrid.add(monthPanel);
        }
        installDateInteraction();
        scrollPane.setBorder(BorderFactory.createEmptyBorder());
        scrollPane.setViewportBorder(null);
        scrollPane.getViewport().setOpaque(false);
        scrollPane.setOpaque(false);
        add(scrollPane, BorderLayout.CENTER);
        // The viewport takes the wheel over the months before the scroll pane, which still scrolls
        // with the wheel over its scroll bar.
        wheelNavigation = WheelNavigation.install(this, scrollPane.getViewport(), step -> wheelListener.accept(step));
    }

    /**
     * Shows the twelve months of a year. Nothing is redone when the year, the current date and the
     * schedule are those already shown.
     *
     * @param year     the year to show
     * @param today    the current system date, outlined when it belongs to the year
     * @param schedule the active schedule, or null when no cycle is active
     */
    void showYear(Year year, LocalDate today, WorkSchedule schedule) {
        Objects.requireNonNull(year, "Year must not be null.");
        PlanningHorizon current = new PlanningHorizon(today);
        if (year.equals(this.year) && current.equals(horizon) && Objects.equals(schedule, workSchedule)) {
            return;
        }
        boolean yearChanged = !year.equals(this.year);
        boolean datesChanged = yearChanged || !current.equals(horizon);
        this.year = year;
        this.horizon = current;
        this.workSchedule = schedule;
        for (CompactMonthPanel monthPanel : monthPanels) {
            monthPanel.showMonth(new CalendarMonth(year.atMonth(monthPanel.getMonth())), today, schedule);
            monthPanel.showOverlay(plan.overlay());
        }
        if (datesChanged) {
            hoveredDate = null;
            if (yearChanged || !horizon.includes(focusedDate)) {
                focusedDate = initialFocusedDate();
            }
        }
        refreshHighlights();
        applyAccessibleName();
        revalidate();
        repaint();
    }

    /**
     * Marks the holidays and the vacation, and allows choosing a date or not. The year, the
     * schedule and the scroll position are kept.
     */
    void setPlan(CalendarPlan plan) {
        Objects.requireNonNull(plan, "Plan must not be null.");
        if (plan.equals(this.plan)) {
            return;
        }
        boolean modeChanged = plan.selectable() != this.plan.selectable();
        this.plan = plan;
        updateFocusable();
        if (year == null) {
            return;
        }
        if (modeChanged) {
            hoveredDate = null;
            focusedDate = initialFocusedDate();
        }
        for (CompactMonthPanel monthPanel : monthPanels) {
            monthPanel.showOverlay(plan.overlay());
        }
        refreshHighlights();
        applyAccessibleName();
    }

    /** One month: the others are reached by scrolling. */
    @Override
    public Dimension getMinimumSize() {
        Insets insets = getInsets();
        Dimension month = MonthGridLayout.monthSize(monthGrid);
        return new Dimension(month.width + scrollPane.getVerticalScrollBar().getPreferredSize().width
                + insets.left + insets.right, month.height + insets.top + insets.bottom);
    }

    /** Sets the listener told which date the user chooses in the vacation planner. */
    void setDateListener(Consumer<LocalDate> listener) {
        dateListener = Objects.requireNonNull(listener, "Listener must not be null.");
    }

    /**
     * Allows or refuses the selection of weeks, outside the vacation planner. While it is refused
     * no week is shown as selected or hovered. It may be called before a year is shown.
     */
    void setWeekSelectable(boolean selectable) {
        if (selectable == weekSelectable) {
            return;
        }
        weekSelectable = selectable;
        updateFocusable();
        if (year != null && !plan.selectable()) {
            hoveredDate = null;
            focusedDate = initialFocusedDate();
            refreshHighlights();
            applyAccessibleName();
        }
    }

    /**
     * Shows a week as selected, or none, without notifying the listener. The week does not need to
     * have dates in the year shown.
     *
     * @param weekStart the Sunday of the week, or null for none
     * @throws IllegalArgumentException if {@code weekStart} is not a Sunday
     */
    void setSelectedWeekStart(LocalDate weekStart) {
        if (weekStart != null && weekStart.getDayOfWeek() != WorkSchedule.WEEK_START) {
            throw new IllegalArgumentException("Week start must be a Sunday, but was " + weekStart + ".");
        }
        if (Objects.equals(weekStart, selectedWeekStart)) {
            return;
        }
        selectedWeekStart = weekStart;
        if (year != null) {
            if (isSelectingWeeks() && !monthGrid.isFocusOwner()) {
                focusedDate = initialFocusedDate();
                applyAccessibleName();
            }
            refreshHighlights();
        }
    }

    /**
     * Sets the listener notified when the user selects another week with the mouse or the keyboard.
     *
     * @param listener receives the Sunday of the selected week
     */
    void setWeekSelectionListener(Consumer<LocalDate> listener) {
        weekSelectionListener = Objects.requireNonNull(listener, "Listener must not be null.");
    }

    /**
     * Sets who decides whether the date the user acted on, with the mouse or the keyboard, selects
     * its week, before anything changes. The day may have changed since the calendar was drawn, so
     * the check may show another date or year here first; it is given the date the user acted on.
     */
    void setWeekCheck(Predicate<LocalDate> ofDate) {
        dateCheck = Objects.requireNonNull(ofDate, "Check must not be null.");
    }

    /** Whether a date selects its week. The vacation planner always goes first. */
    private boolean isSelectingWeeks() {
        return weekSelectable && !plan.selectable();
    }

    /** The grid is a Tab stop only while something in it can be chosen; if it had the focus, it passes on. */
    private void updateFocusable() {
        monthGrid.setFocusable(weekSelectable || plan.selectable());
    }

    /**
     * Sets the listener told when the wheel asks for another year.
     *
     * @param listener receives -1 for the previous year or 1 for the next one
     */
    void setWheelListener(IntConsumer listener) {
        wheelListener = Objects.requireNonNull(listener, "Listener must not be null.");
    }

    /**
     * Neither the hover nor an unfinished movement of the wheel outlives the view: a hidden
     * component is not told that the pointer left it.
     */
    @Override
    public void setVisible(boolean visible) {
        super.setVisible(visible);
        wheelNavigation.reset();
        if (!visible) {
            setHoveredDate(null);
        }
    }

    /**
     * The vacation start, or the first date that selects the selected week, if it is in the year;
     * else today, or the first date after it that selects a week; else January 1.
     */
    private LocalDate initialFocusedDate() {
        if (plan.selectedStart() != null && isShown(plan.selectedStart())) {
            return plan.selectedStart();
        }
        LocalDate today = horizon.asOf();
        if (isSelectingWeeks()) {
            LocalDate ofSelectedWeek = selectedWeekStart == null ? null : firstSelecting(selectedWeekStart);
            if (ofSelectedWeek != null && WorkSchedule.weekStartOf(ofSelectedWeek).equals(selectedWeekStart)) {
                return ofSelectedWeek;
            }
            LocalDate fromToday = isShown(today) ? firstSelecting(today) : null;
            if (fromToday != null) {
                return fromToday;
            }
        }
        return isShown(today) ? today : year.atDay(1);
    }

    /** The first of a date and the six after it that is in the year and selects its week, or null. */
    private LocalDate firstSelecting(LocalDate from) {
        for (int days = 0; days < CalendarMonth.DAYS_PER_WEEK; days++) {
            LocalDate date = from.plusDays(days);
            if (isShown(date) && horizon.canSelectWeekOf(date)) {
                return date;
            }
        }
        return null;
    }

    private boolean isShown(LocalDate date) {
        return date != null && year != null && date.getYear() == year.getValue();
    }

    private CompactDayCell cellOf(LocalDate date) {
        return monthPanels.get(date.getMonth().ordinal()).cellOf(date);
    }

    /** Shows the hover, the vacation start or selected week, and the focus on their cells, and on no other. */
    private void refreshHighlights() {
        for (CompactMonthPanel monthPanel : monthPanels) {
            for (CompactDayCell cell : monthPanel.getCells()) {
                cell.setHighlight(highlightOf(cell.getDate()));
            }
        }
    }

    private CompactDayCell.Highlight highlightOf(LocalDate date) {
        if (date == null || !weekSelectable && !plan.selectable()) {
            return CompactDayCell.Highlight.NONE;
        }
        boolean focused = monthGrid.isFocusOwner() && date.equals(focusedDate);
        if (plan.selectable()) {
            return new CompactDayCell.Highlight(date.equals(hoveredDate), date.equals(plan.selectedStart()), false, focused);
        }
        if (!horizon.canSelectWeekOf(date)) {
            return new CompactDayCell.Highlight(false, false, false, focused);
        }
        LocalDate weekStart = WorkSchedule.weekStartOf(date);
        boolean selected = weekStart.equals(selectedWeekStart);
        // As in the monthly view, the selected week shows no hover.
        boolean hovered = !selected && hoveredDate != null && weekStart.equals(WorkSchedule.weekStartOf(hoveredDate));
        return new CompactDayCell.Highlight(hovered, false, selected, focused);
    }

    private void installDateInteraction() {
        monthGrid.setFocusable(false);
        monthGrid.addFocusListener(new FocusListener() {
            @Override
            public void focusGained(FocusEvent event) {
                refreshHighlights();
                // Not when the window gets the focus back, which is no reason to scroll.
                if (event.getCause() == FocusEvent.Cause.TRAVERSAL_FORWARD
                        || event.getCause() == FocusEvent.Cause.TRAVERSAL_BACKWARD) {
                    scrollToFocusedDate();
                }
            }

            @Override
            public void focusLost(FocusEvent event) {
                refreshHighlights();
            }
        });
        MouseAdapter mouse = new MouseAdapter() {
            @Override
            public void mouseEntered(MouseEvent event) {
                hover(event);
            }

            @Override
            public void mouseMoved(MouseEvent event) {
                hover(event);
            }

            private void hover(MouseEvent event) {
                LocalDate date = dateUnder(event);
                setHoveredDate(date != null && (isSelectingWeeks() ? horizon.canSelectWeekOf(date)
                        : horizon.includes(date) && plan.canStartOn(date)) ? date : null);
            }

            @Override
            public void mouseExited(MouseEvent event) {
                // Between two dates of a month the pointer is still on a week; it is not once it has
                // left the visible part of the month.
                if (isSelectingWeeks() && cellsPanelOf(event).getVisibleRect().contains(pointOf(event))) {
                    hover(event);
                } else {
                    setHoveredDate(null);
                }
            }

            @Override
            public void mousePressed(MouseEvent event) {
                LocalDate date = dateUnder(event);
                // A press that reaches a hidden view does nothing.
                if (date == null || !isVisible() || !SwingUtilities.isLeftMouseButton(event)
                        || !weekSelectable && !plan.selectable()) {
                    return;
                }
                // The focus does not move to a date that cannot be chosen; who is asked tells why.
                if (isSelectingWeeks()) {
                    if (dateCheck.test(date)) {
                        monthGrid.requestFocusInWindow(FocusEvent.Cause.MOUSE_EVENT);
                        selectWeekOf(date);
                    }
                    return;
                }
                if (horizon.includes(date)) {
                    monthGrid.requestFocusInWindow(FocusEvent.Cause.MOUSE_EVENT);
                    focusDate(date);
                }
                dateListener.accept(date);
            }

            /** A vacation starts on the date of a cell; a week also takes the gaps between its dates. */
            private LocalDate dateUnder(MouseEvent event) {
                if (isSelectingWeeks()) {
                    return monthPanelOf(event).dateAt(pointOf(event));
                }
                return event.getComponent() instanceof CompactDayCell cell ? cell.getDate() : null;
            }

            private Point pointOf(MouseEvent event) {
                return SwingUtilities.convertPoint(event.getComponent(), event.getPoint(), cellsPanelOf(event));
            }

            private JComponent cellsPanelOf(MouseEvent event) {
                return monthPanelOf(event).getCellsPanel();
            }

            private CompactMonthPanel monthPanelOf(MouseEvent event) {
                return (CompactMonthPanel) SwingUtilities.getAncestorOfClass(CompactMonthPanel.class, event.getComponent());
            }
        };
        for (CompactMonthPanel monthPanel : monthPanels) {
            List<JComponent> sources = new ArrayList<>(monthPanel.getCells());
            sources.add(monthPanel.getCellsPanel());
            for (JComponent source : sources) {
                source.addMouseListener(mouse);
                source.addMouseMotionListener(mouse);
            }
        }
        bind(KeyEvent.VK_LEFT, () -> moveDateFocus(-1));
        bind(KeyEvent.VK_RIGHT, () -> moveDateFocus(1));
        bind(KeyEvent.VK_UP, () -> moveDateFocus(-CalendarMonth.DAYS_PER_WEEK));
        bind(KeyEvent.VK_DOWN, () -> moveDateFocus(CalendarMonth.DAYS_PER_WEEK));
        bind(KeyEvent.VK_ENTER, this::chooseFocusedDate);
        bind(KeyEvent.VK_SPACE, this::chooseFocusedDate);
    }

    /** The grid only has the focus while something can be chosen, and the actions check it too. */
    private void bind(int keyCode, Runnable action) {
        KeyStroke key = KeyStroke.getKeyStroke(keyCode, 0);
        monthGrid.getInputMap(JComponent.WHEN_FOCUSED).put(key, key);
        monthGrid.getActionMap().put(key, new AbstractAction() {
            @Override
            public void actionPerformed(ActionEvent event) {
                action.run();
            }
        });
    }

    private void setHoveredDate(LocalDate date) {
        if (!Objects.equals(date, hoveredDate)) {
            hoveredDate = date;
            refreshHighlights();
        }
    }

    /** Moves the keyboard focus by days within the year, not to a past date, scrolling to keep the date in sight. */
    void moveDateFocus(int days) {
        if (!weekSelectable && !plan.selectable() || focusedDate == null || !isShown(focusedDate.plusDays(days))
                || !horizon.includes(focusedDate.plusDays(days))) {
            return;
        }
        focusDate(focusedDate.plusDays(days));
        scrollToFocusedDate();
    }

    private void focusDate(LocalDate date) {
        focusedDate = date;
        refreshHighlights();
        applyAccessibleName();
    }

    private void scrollToFocusedDate() {
        if (focusedDate != null) {
            Reveal.show(cellOf(focusedDate));
        }
    }

    /** Reports the date that has the keyboard focus, or selects its week. Nothing is chosen in a hidden view. */
    void chooseFocusedDate() {
        if (focusedDate == null || !isVisible()) {
            return;
        }
        if (plan.selectable()) {
            dateListener.accept(focusedDate);
        } else if (weekSelectable) {
            LocalDate date = focusedDate;
            if (dateCheck.test(date)) {
                selectWeekOf(date);
            }
        }
    }

    /** Selects the week of a date for the user, once it has been accepted, and gives the date the keyboard focus. */
    private void selectWeekOf(LocalDate date) {
        LocalDate weekStart = WorkSchedule.weekStartOf(date);
        boolean another = !weekStart.equals(selectedWeekStart);
        selectedWeekStart = weekStart;
        focusDate(date);
        if (another) {
            weekSelectionListener.accept(weekStart);
        }
    }

    /**
     * Shows the texts in another language, keeping the year, the schedule and the scroll position.
     * It is applied while the view is hidden too, since it changes no dates.
     */
    void applyLanguage(Messages messages) {
        this.messages = Objects.requireNonNull(messages, "Messages must not be null.");
        for (CompactMonthPanel monthPanel : monthPanels) {
            monthPanel.applyLanguage(messages);
        }
        applyAccessibleName();
        revalidate();
        repaint();
    }

    private void applyAccessibleName() {
        if (year != null) {
            monthGrid.getAccessibleContext().setAccessibleName(
                    messages.format("annual.accessibleName", messages.year(year.getValue())));
            monthGrid.getAccessibleContext().setAccessibleDescription(accessibleDescription());
        }
    }

    /** The focused date first: it is what changes while the arrow keys move the focus. */
    private String accessibleDescription() {
        if (plan.selectable()) {
            return cellOf(focusedDate).getToolTipText() + ". " + messages.text("calendar.days.accessibleDescription");
        }
        return weekSelectable
                ? messages.format("annual.weeks.accessibleDescription", cellOf(focusedDate).getToolTipText(),
                        messages.weekRange(WorkSchedule.weekStartOf(focusedDate)))
                : messages.text("calendar.weeks.notNeeded");
    }

    /**
     * Sets the listener notified when the user opens a month from its heading.
     *
     * @param listener receives the year and month to open
     */
    void setMonthOpenedListener(Consumer<YearMonth> listener) {
        monthOpenedListener = Objects.requireNonNull(listener, "Listener must not be null.");
    }

    /** Scrolls, if the months do not all fit, so that the given month is entirely visible. */
    void scrollToMonth(Month month) {
        CompactMonthPanel monthPanel = monthPanels.get(month.ordinal());
        // The panel may not be laid out yet right after the view was switched.
        scrollPane.validate();
        monthPanel.scrollRectToVisible(new Rectangle(0, 0, monthPanel.getWidth(), monthPanel.getHeight()));
    }

    /**
     * Takes the colors of the installed theme after a theme change, keeping the year, the schedule
     * and the scroll position.
     */
    void refreshTheme() {
        for (CompactMonthPanel monthPanel : monthPanels) {
            monthPanel.refreshTheme();
        }
        revalidate();
        repaint();
    }

    // ---- Accessors for tests ---------------------------------------------------------------

    /** The year shown, or null before {@link #showYear} is first called. */
    Year getYear() {
        return year;
    }

    WorkSchedule getWorkSchedule() {
        return workSchedule;
    }

    LocalDate getSelectedWeekStart() {
        return selectedWeekStart;
    }

    boolean isWeekSelectable() {
        return weekSelectable;
    }

    LocalDate getHoveredDate() {
        return hoveredDate;
    }

    LocalDate getFocusedDate() {
        return focusedDate;
    }

    JComponent getMonthGrid() {
        return monthGrid;
    }

    /** The twelve months, January first. */
    List<CompactMonthPanel> getMonthPanels() {
        return List.copyOf(monthPanels);
    }

    JScrollPane getScrollPane() {
        return scrollPane;
    }

    /** Number of months side by side in the current layout. */
    int getColumnCount() {
        return MonthGridLayout.columns(monthGrid, monthGrid.getWidth());
    }

    // ---- Nested types ----------------------------------------------------------------------

    /**
     * The months, laid out by {@link MonthGridLayout}. It always takes the width of the scroll
     * pane, so it never scrolls sideways, and takes its height too while the months fit in it.
     */
    private final class MonthGrid extends JPanel implements Scrollable, Reveal.FocusedPart {

        MonthGrid() {
            super(new MonthGridLayout());
            setOpaque(false);
        }

        /** The date the arrow keys move from. */
        @Override
        public Rectangle getFocusedPart() {
            CompactDayCell cell = focusedDate == null ? null : cellOf(focusedDate);
            return cell == null ? null : SwingUtilities.convertRectangle(cell.getParent(), cell.getBounds(), this);
        }

        @Override
        public Dimension getPreferredScrollableViewportSize() {
            return getPreferredSize();
        }

        @Override
        public int getScrollableUnitIncrement(Rectangle visibleRect, int orientation, int direction) {
            return CalendarStyle.scale(SCROLL_UNIT);
        }

        @Override
        public int getScrollableBlockIncrement(Rectangle visibleRect, int orientation, int direction) {
            int extent = orientation == SwingConstants.VERTICAL ? visibleRect.height : visibleRect.width;
            return Math.max(CalendarStyle.scale(SCROLL_UNIT), extent - CalendarStyle.scale(SCROLL_UNIT));
        }

        @Override
        public boolean getScrollableTracksViewportWidth() {
            return true;
        }

        @Override
        public boolean getScrollableTracksViewportHeight() {
            return getParent() instanceof JViewport viewport && viewport.getHeight() >= getPreferredSize().height;
        }
    }

    /**
     * Places the twelve months in as many columns as fit at their preferred width, at most
     * {@value #MAX_COLUMNS}, in row-major order. Every month gets the same size: the preferred
     * one, or more when the container has room to spare, so the months grow with the window.
     *
     * <p>The number of rows, and so the preferred height, depends on the width. A container learns
     * its new width only when it is laid out, so the layout asks for one more pass when the number
     * of columns changes, as {@link WrapLayout} does.
     */
    private static final class MonthGridLayout implements LayoutManager {

        private int lastColumns = -1;

        @Override
        public void addLayoutComponent(String name, Component component) {
        }

        @Override
        public void removeLayoutComponent(Component component) {
        }

        @Override
        public Dimension preferredLayoutSize(Container target) {
            synchronized (target.getTreeLock()) {
                return layoutSize(target, availableWidth(target));
            }
        }

        @Override
        public Dimension minimumLayoutSize(Container target) {
            synchronized (target.getTreeLock()) {
                // One column: the narrowest arrangement that still shows every month whole.
                return layoutSize(target, 0);
            }
        }

        @Override
        public void layoutContainer(Container target) {
            synchronized (target.getTreeLock()) {
                Insets insets = target.getInsets();
                int width = target.getWidth() - insets.left - insets.right;
                int height = target.getHeight() - insets.top - insets.bottom;
                int columns = columns(target, target.getWidth());
                int rows = rows(target, columns);
                int horizontalGap = CalendarStyle.scale(MONTH_HORIZONTAL_GAP);
                int verticalGap = CalendarStyle.scale(MONTH_VERTICAL_GAP);
                Dimension month = monthSize(target);
                int monthWidth = Math.max(month.width, (width - (columns - 1) * horizontalGap) / columns);
                int monthHeight = Math.max(month.height, (height - (rows - 1) * verticalGap) / Math.max(1, rows));

                Component[] months = target.getComponents();
                for (int index = 0; index < months.length; index++) {
                    int column = index % columns;
                    int row = index / columns;
                    months[index].setBounds(insets.left + column * (monthWidth + horizontalGap),
                            insets.top + row * (monthHeight + verticalGap), monthWidth, monthHeight);
                }
                if (lastColumns >= 0 && columns != lastColumns) {
                    SwingUtilities.invokeLater(target::revalidate);
                }
                lastColumns = columns;
            }
        }

        private static Dimension layoutSize(Container target, int availableWidth) {
            int columns = columns(target, availableWidth);
            int rows = rows(target, columns);
            Dimension month = monthSize(target);
            Insets insets = target.getInsets();
            return new Dimension(
                    columns * month.width + (columns - 1) * CalendarStyle.scale(MONTH_HORIZONTAL_GAP)
                            + insets.left + insets.right,
                    rows * month.height + Math.max(0, rows - 1) * CalendarStyle.scale(MONTH_VERTICAL_GAP)
                            + insets.top + insets.bottom);
        }

        /** Number of columns that fit in a width, from 1 to {@value AnnualCalendarPanel#MAX_COLUMNS}. */
        static int columns(Container target, int width) {
            Insets insets = target.getInsets();
            int available = width - insets.left - insets.right;
            int horizontalGap = CalendarStyle.scale(MONTH_HORIZONTAL_GAP);
            long fitting = ((long) available + horizontalGap) / (monthSize(target).width + horizontalGap);
            return Math.clamp(fitting, 1, MAX_COLUMNS);
        }

        private static int rows(Container target, int columns) {
            return (target.getComponentCount() + columns - 1) / columns;
        }

        /** The largest preferred size of the months; they all have the same one in practice. */
        private static Dimension monthSize(Container target) {
            Dimension size = new Dimension(1, 1);
            for (Component month : target.getComponents()) {
                Dimension preferred = month.getPreferredSize();
                size.width = Math.max(size.width, preferred.width);
                size.height = Math.max(size.height, preferred.height);
            }
            return size;
        }

        /**
         * Width the months may use: that of the viewport showing them, which is known before the
         * grid itself is resized, or the grid's own width; before any layout, four columns.
         */
        private static int availableWidth(Container target) {
            if (target.getParent() instanceof JViewport viewport && viewport.getWidth() > 0) {
                return viewport.getWidth();
            }
            if (target.getWidth() > 0) {
                return target.getWidth();
            }
            return Integer.MAX_VALUE;
        }
    }
}
