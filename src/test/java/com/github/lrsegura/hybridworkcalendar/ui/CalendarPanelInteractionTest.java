package com.github.lrsegura.hybridworkcalendar.ui;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static com.github.lrsegura.hybridworkcalendar.ui.SwingTestSupport.onEdt;

import java.awt.Component;
import java.awt.Container;
import java.awt.Point;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.awt.event.MouseEvent;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;

import javax.swing.Action;
import javax.swing.JComponent;
import javax.swing.KeyStroke;
import javax.swing.SwingUtilities;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import com.github.lrsegura.hybridworkcalendar.domain.CalendarMonth;

/**
 * Headless checks of week hover, selection and keyboard interaction, driven by synthetic events.
 * Visual distinction of the states is verified manually.
 */
@ExtendWith(FlatLafExtension.class)
class CalendarPanelInteractionTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 12, 11);
    private static final CalendarMonth DECEMBER_2026 = new CalendarMonth(YearMonth.of(2026, 12));

    /** Row 2 of December 2026: Sunday, December 13 to Saturday, December 19. */
    private static final LocalDate WEEK_OF_DECEMBER_13 = LocalDate.of(2026, 12, 13);
    private static final int ROW_OF_DECEMBER_13 = 2;

    private CalendarPanel panel;
    private List<LocalDate> notifiedSelections;

    @BeforeEach
    void createPanel() {
        notifiedSelections = new ArrayList<>();
        panel = onEdt(() -> {
            CalendarPanel calendarPanel = new CalendarPanel();
            calendarPanel.setWeekSelectionListener(notifiedSelections::add);
            calendarPanel.showMonth(DECEMBER_2026, TODAY);
            calendarPanel.setSize(840, 600);
            layOut(calendarPanel);
            return calendarPanel;
        });
    }

    @Test
    @DisplayName("T21 pressing Monday, Saturday or Sunday of a row selects the same Sunday")
    void anyDayOfRowSelectsSameWeek() {
        for (int column : new int[] {1, 6, 0, 3}) {
            onEdt(() -> panel.setSelectedWeekStart(null));
            press(cell(ROW_OF_DECEMBER_13, column));
            assertEquals(WEEK_OF_DECEMBER_13, onEdt(panel::getSelectedWeekStart), "Column " + column);
        }
    }

    @Test
    @DisplayName("T21 pressing the day number label (a child component) selects its row")
    void childLabelDelegatesSelection() {
        press(cell(ROW_OF_DECEMBER_13, 6).getDayLabel());
        assertAll(
                () -> assertEquals(WEEK_OF_DECEMBER_13, onEdt(panel::getSelectedWeekStart)),
                () -> assertEquals(List.of(WEEK_OF_DECEMBER_13), notifiedSelections));
    }

    @Test
    @DisplayName("T21 a week that spans two months is selected by its real Sunday")
    void adjacentMonthDaysSelectTheirOwnWeek() {
        press(cell(0, 0));
        assertEquals(LocalDate.of(2026, 11, 29), onEdt(panel::getSelectedWeekStart));
        press(cell(5, 6));
        assertEquals(LocalDate.of(2027, 1, 3), onEdt(panel::getSelectedWeekStart));
    }

    @Test
    @DisplayName("Only the left mouse button selects a week")
    void otherButtonsDoNotSelect() {
        DayCell target = cell(ROW_OF_DECEMBER_13, 2);
        dispatch(target, MouseEvent.MOUSE_PRESSED, center(target), InputEvent.BUTTON3_DOWN_MASK, MouseEvent.BUTTON3);
        assertNull(onEdt(panel::getSelectedWeekStart));
    }

    @Test
    @DisplayName("T22 the hover stays on the row while moving between its cells, labels and gaps")
    void hoverIsStableWithinRow() {
        List<LocalDate> observedHover = new ArrayList<>();
        DayCell sunday = cell(ROW_OF_DECEMBER_13, 0);
        DayCell monday = cell(ROW_OF_DECEMBER_13, 1);

        dispatch(sunday, MouseEvent.MOUSE_ENTERED, center(sunday));
        observedHover.add(onEdt(panel::getHoveredWeekStart));
        dispatch(sunday.getDayLabel(), MouseEvent.MOUSE_ENTERED, new Point(1, 1));
        observedHover.add(onEdt(panel::getHoveredWeekStart));
        dispatch(sunday.getDayLabel(), MouseEvent.MOUSE_EXITED, new Point(-1, 1));
        observedHover.add(onEdt(panel::getHoveredWeekStart));
        // Leave Sunday through its right edge, into the gap before Monday.
        dispatch(sunday, MouseEvent.MOUSE_EXITED, new Point(sunday.getWidth() + 1, sunday.getHeight() / 2));
        observedHover.add(onEdt(panel::getHoveredWeekStart));
        JComponent grid = onEdt(panel::getGrid);
        Point gapInGrid = SwingUtilities.convertPoint(sunday,
                new Point(sunday.getWidth() + 1, sunday.getHeight() / 2), grid);
        dispatch(grid, MouseEvent.MOUSE_MOVED, gapInGrid);
        observedHover.add(onEdt(panel::getHoveredWeekStart));
        dispatch(monday, MouseEvent.MOUSE_ENTERED, center(monday));
        observedHover.add(onEdt(panel::getHoveredWeekStart));
        dispatch(monday, MouseEvent.MOUSE_MOVED, new Point(2, 2));
        observedHover.add(onEdt(panel::getHoveredWeekStart));

        assertTrue(observedHover.stream().allMatch(WEEK_OF_DECEMBER_13::equals), observedHover::toString);
    }

    @Test
    @DisplayName("T22 the hover follows the pointer to another row and clears when it leaves the grid")
    void hoverChangesRowAndClearsOnExit() {
        DayCell first = cell(ROW_OF_DECEMBER_13, 3);
        DayCell below = cell(ROW_OF_DECEMBER_13 + 1, 3);
        dispatch(first, MouseEvent.MOUSE_ENTERED, center(first));
        dispatch(below, MouseEvent.MOUSE_ENTERED, center(below));
        assertEquals(WEEK_OF_DECEMBER_13.plusWeeks(1), onEdt(panel::getHoveredWeekStart));

        JComponent grid = onEdt(panel::getGrid);
        dispatch(grid, MouseEvent.MOUSE_EXITED, new Point(grid.getWidth() + 5, 10));
        assertNull(onEdt(panel::getHoveredWeekStart));
    }

    @Test
    @DisplayName("T22 hover never clears the selection, and a press on another row replaces it")
    void hoverAndSelectionAreIndependent() {
        press(cell(ROW_OF_DECEMBER_13, 2));
        DayCell other = cell(4, 5);
        dispatch(other, MouseEvent.MOUSE_ENTERED, center(other));
        JComponent grid = onEdt(panel::getGrid);
        dispatch(grid, MouseEvent.MOUSE_EXITED, new Point(-10, -10));
        assertAll(
                () -> assertEquals(WEEK_OF_DECEMBER_13, onEdt(panel::getSelectedWeekStart)),
                () -> assertNull(onEdt(panel::getHoveredWeekStart)));

        press(other);
        assertAll(
                () -> assertEquals(LocalDate.of(2026, 12, 27), onEdt(panel::getSelectedWeekStart)),
                () -> assertEquals(List.of(WEEK_OF_DECEMBER_13, LocalDate.of(2026, 12, 27)), notifiedSelections));
    }

    @Test
    @DisplayName("Pressing the selected row again keeps it and does not notify again")
    void reselectingSameWeekIsIgnored() {
        press(cell(ROW_OF_DECEMBER_13, 1));
        press(cell(ROW_OF_DECEMBER_13, 5));
        assertEquals(List.of(WEEK_OF_DECEMBER_13), notifiedSelections);
    }

    @Test
    @DisplayName("T23 a selection crossing a year boundary keeps its identity across navigation")
    void selectionSurvivesNavigation() {
        LocalDate weekOfDecember27 = LocalDate.of(2026, 12, 27);
        press(cell(4, 3));
        assertEquals(weekOfDecember27, onEdt(panel::getSelectedWeekStart));

        CalendarMonth january = DECEMBER_2026.next();
        onEdt(() -> panel.showMonth(january, TODAY));
        assertAll(
                () -> assertEquals(weekOfDecember27, onEdt(panel::getSelectedWeekStart)),
                () -> assertEquals(weekOfDecember27, january.getWeekStart(0)));

        CalendarMonth march = new CalendarMonth(YearMonth.of(2027, 3));
        onEdt(() -> panel.showMonth(march, TODAY));
        assertAll(
                () -> assertEquals(weekOfDecember27, onEdt(panel::getSelectedWeekStart)),
                () -> assertTrue(!march.containsWeek(weekOfDecember27)));

        onEdt(() -> panel.showMonth(january, TODAY));
        assertEquals(weekOfDecember27, onEdt(panel::getSelectedWeekStart));
        assertEquals(List.of(weekOfDecember27), notifiedSelections);
    }

    @Test
    @DisplayName("T23 showing another month clears only the hover")
    void navigationClearsHover() {
        press(cell(ROW_OF_DECEMBER_13, 1));
        DayCell hovered = cell(1, 1);
        dispatch(hovered, MouseEvent.MOUSE_ENTERED, center(hovered));
        assertEquals(LocalDate.of(2026, 12, 6), onEdt(panel::getHoveredWeekStart));

        onEdt(() -> panel.showMonth(DECEMBER_2026.next(), TODAY));
        assertAll(
                () -> assertNull(onEdt(panel::getHoveredWeekStart)),
                () -> assertEquals(WEEK_OF_DECEMBER_13, onEdt(panel::getSelectedWeekStart)));
    }

    @Test
    @DisplayName("Arrow keys move the focused row and Enter or Space select it")
    void keyboardSelection() {
        JComponent grid = onEdt(panel::getGrid);
        assertEquals(LocalDate.of(2026, 11, 29), onEdt(panel::getFocusedWeekStart));

        pressKey(grid, KeyEvent.VK_DOWN);
        pressKey(grid, KeyEvent.VK_DOWN);
        assertEquals(WEEK_OF_DECEMBER_13, onEdt(panel::getFocusedWeekStart));
        assertNull(onEdt(panel::getSelectedWeekStart));

        pressKey(grid, KeyEvent.VK_ENTER);
        assertEquals(WEEK_OF_DECEMBER_13, onEdt(panel::getSelectedWeekStart));

        pressKey(grid, KeyEvent.VK_UP);
        pressKey(grid, KeyEvent.VK_SPACE);
        assertEquals(LocalDate.of(2026, 12, 6), onEdt(panel::getSelectedWeekStart));
        assertEquals(List.of(WEEK_OF_DECEMBER_13, LocalDate.of(2026, 12, 6)), notifiedSelections);
    }

    @Test
    @DisplayName("A hidden calendar selects nothing with the keyboard or the mouse, but shows the week it is given")
    void hiddenCalendarSelectsNothing() {
        JComponent grid = onEdt(panel::getGrid);
        press(cell(ROW_OF_DECEMBER_13, 1));
        pressKey(grid, KeyEvent.VK_DOWN);
        LocalDate focused = onEdt(panel::getFocusedWeekStart);
        assertEquals(WEEK_OF_DECEMBER_13.plusWeeks(1), focused, "another week than the selected one");

        onEdt(() -> panel.setVisible(false));
        pressKey(grid, KeyEvent.VK_ENTER);
        pressKey(grid, KeyEvent.VK_SPACE);
        press(cell(4, 3));
        press(cell(4, 3).getDayLabel());
        assertAll(
                () -> assertEquals(WEEK_OF_DECEMBER_13, onEdt(panel::getSelectedWeekStart)),
                () -> assertEquals(focused, onEdt(panel::getFocusedWeekStart), "a press does not move the focus either"),
                () -> assertEquals(List.of(WEEK_OF_DECEMBER_13), notifiedSelections));

        LocalDate given = LocalDate.of(2026, 12, 6);
        onEdt(() -> panel.setSelectedWeekStart(given));
        assertAll(
                () -> assertEquals(given, onEdt(panel::getSelectedWeekStart)),
                () -> assertEquals(List.of(WEEK_OF_DECEMBER_13), notifiedSelections));

        onEdt(() -> panel.setVisible(true));
        pressKey(grid, KeyEvent.VK_ENTER);
        press(cell(4, 3));
        assertEquals(List.of(WEEK_OF_DECEMBER_13, focused, LocalDate.of(2026, 12, 27)), notifiedSelections);
    }

    @Test
    @DisplayName("Keyboard focus stays within the six visible rows")
    void keyboardFocusIsClamped() {
        JComponent grid = onEdt(panel::getGrid);
        pressKey(grid, KeyEvent.VK_UP);
        assertEquals(LocalDate.of(2026, 11, 29), onEdt(panel::getFocusedWeekStart));
        for (int step = 0; step < 10; step++) {
            pressKey(grid, KeyEvent.VK_DOWN);
        }
        assertEquals(LocalDate.of(2027, 1, 3), onEdt(panel::getFocusedWeekStart));
    }

    @Test
    @DisplayName("A visible selection receives the keyboard focus after navigation")
    void focusStartsOnVisibleSelection() {
        press(cell(4, 1));
        onEdt(() -> panel.showMonth(DECEMBER_2026.next(), TODAY));
        assertEquals(LocalDate.of(2026, 12, 27), onEdt(panel::getFocusedWeekStart));
    }

    @Test
    @DisplayName("Programmatic selection does not notify the listener and accepts only Sundays")
    void programmaticSelection() {
        onEdt(() -> panel.setSelectedWeekStart(WEEK_OF_DECEMBER_13));
        assertAll(
                () -> assertEquals(WEEK_OF_DECEMBER_13, onEdt(panel::getSelectedWeekStart)),
                () -> assertTrue(notifiedSelections.isEmpty()),
                () -> assertThrows(IllegalArgumentException.class,
                        () -> onEdt(() -> panel.setSelectedWeekStart(LocalDate.of(2026, 12, 14)))));
        onEdt(() -> panel.setSelectedWeekStart(null));
        assertNull(onEdt(panel::getSelectedWeekStart));
    }

    @Test
    @DisplayName("Weekend cells stay enabled so they take part in row interaction")
    void weekendCellsStayEnabled() {
        assertAll(
                () -> assertTrue(cell(ROW_OF_DECEMBER_13, 0).isEnabled()),
                () -> assertTrue(cell(ROW_OF_DECEMBER_13, 6).isEnabled()));
    }

    private DayCell cell(int row, int column) {
        return onEdt(panel::getCells).get(row * CalendarMonth.DAYS_PER_WEEK + column);
    }

    private static Point center(Component component) {
        return new Point(component.getWidth() / 2, component.getHeight() / 2);
    }

    private static void press(Component component) {
        Point point = component instanceof DayCell ? center(component) : new Point(1, 1);
        dispatch(component, MouseEvent.MOUSE_PRESSED, point, InputEvent.BUTTON1_DOWN_MASK, MouseEvent.BUTTON1);
        dispatch(component, MouseEvent.MOUSE_RELEASED, point, 0, MouseEvent.BUTTON1);
    }

    private static void dispatch(Component component, int id, Point point) {
        dispatch(component, id, point, 0, MouseEvent.NOBUTTON);
    }

    private static void dispatch(Component component, int id, Point point, int modifiers, int button) {
        onEdt(() -> component.dispatchEvent(new MouseEvent(component, id, System.currentTimeMillis(),
                modifiers, point.x, point.y, 1, false, button)));
    }

    /**
     * Runs the action bound to a key in the grid's focused input map. Headless tests have no focus
     * owner, so a dispatched key event would never reach the key bindings.
     */
    private static void pressKey(JComponent component, int keyCode) {
        onEdt(() -> {
            KeyStroke keyStroke = KeyStroke.getKeyStroke(keyCode, 0);
            Object actionKey = component.getInputMap(JComponent.WHEN_FOCUSED).get(keyStroke);
            assertNotNull(actionKey, () -> "No binding for " + keyStroke);
            Action action = component.getActionMap().get(actionKey);
            assertNotNull(action, () -> "No action for " + actionKey);
            KeyEvent event = new KeyEvent(component, KeyEvent.KEY_PRESSED, System.currentTimeMillis(), 0,
                    keyCode, KeyEvent.CHAR_UNDEFINED);
            assertTrue(SwingUtilities.notifyAction(action, keyStroke, event, component, 0));
        });
    }

    private static void layOut(Component component) {
        if (component instanceof Container container) {
            container.doLayout();
            for (Component child : container.getComponents()) {
                layOut(child);
            }
        }
    }
}
