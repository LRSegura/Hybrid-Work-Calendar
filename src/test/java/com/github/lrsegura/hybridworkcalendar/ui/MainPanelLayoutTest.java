package com.github.lrsegura.hybridworkcalendar.ui;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static com.github.lrsegura.hybridworkcalendar.ui.SwingTestSupport.onEdt;
import static com.github.lrsegura.hybridworkcalendar.ui.SwingTestSupport.startPanel;
import static com.github.lrsegura.hybridworkcalendar.ui.SwingTestSupport.waitOnEdtUntil;

import java.awt.Component;
import java.awt.Container;
import java.awt.Font;
import java.awt.Insets;
import java.awt.Rectangle;
import java.nio.file.Path;
import java.time.Clock;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.stream.Stream;

import javax.swing.JButton;
import javax.swing.AbstractButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import com.formdev.flatlaf.FlatClientProperties;
import com.formdev.flatlaf.util.UIScale;

import com.github.lrsegura.hybridworkcalendar.config.ApplicationConfigStore;
import com.github.lrsegura.hybridworkcalendar.domain.CalendarMonth;
import com.github.lrsegura.hybridworkcalendar.domain.ScheduleType;
import com.github.lrsegura.hybridworkcalendar.i18n.ApplicationLanguage;
import com.github.lrsegura.hybridworkcalendar.i18n.Messages;

/**
 * Layout of the main panel with the application appearance: control sizes, the month toolbar,
 * wrapping at narrow widths and the calendar cells. It runs headless, laying out the panel at
 * given sizes without showing a window.
 */
@ExtendWith(FlatLafExtension.class)
class MainPanelLayoutTest {

    /** Friday, December 11, 2026, at noon UTC. */
    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-12-01T12:00:00Z"), ZoneOffset.UTC);
    private static final List<String> CAPTIONS =
            List.of("Schedule type", "Remote weeks", "On-site weeks", "First on-site week");
    private static final List<String> SINGLE_DAY_CAPTIONS = List.of("Schedule type", "On-site day", "Reference week");
    private static final List<String> CAPTIONS_ES =
            List.of("Tipo de modalidad", "Semanas remotas", "Semanas presenciales", "Primera semana presencial");
    /** The minimum width of the window before RF-24, at 100%. {@link AdaptiveLayoutTest} covers the narrower ones. */
    private static final int MINIMUM_WIDTH = 1000;

    @TempDir
    Path temporaryDirectory;

    private ExecutorService ioExecutor;
    private MainPanel panel;

    @BeforeEach
    void createPanel() {
        ioExecutor = Executors.newSingleThreadExecutor();
        ApplicationConfigStore store = new ApplicationConfigStore(temporaryDirectory.resolve("config.properties"));
        panel = startPanel(CLOCK, store, ioExecutor);
        waitOnEdtUntil(() -> !panel.isBusy(), "the configuration is loaded");
    }

    @AfterEach
    void stopExecutor() {
        ioExecutor.shutdownNow();
    }

    @Test
    @DisplayName("The field captions are in sentence case and there is no separate Calendar heading")
    void captionsAndHeadings() {
        List<String> texts = onEdt(() -> descendants(panel, JLabel.class).stream().map(JLabel::getText).toList());
        assertAll(
                () -> assertTrue(texts.containsAll(CAPTIONS), texts::toString),
                () -> assertFalse(texts.contains("Calendar"), texts::toString),
                () -> assertTrue(texts.stream().noneMatch(text -> text != null && text.contains("WEEK")), texts::toString));
    }

    @Test
    @DisplayName("Spinners, buttons and the selected week field share one comfortable height")
    void controlsShareHeight() {
        onEdt(() -> {
            int expected = UIScale.scale(CalendarStyle.size(CalendarStyle.CONTROL_MINIMUM_HEIGHT))
                    + 2 * UIScale.scale(UIManager.getInt("Component.focusWidth"));
            JComponent selectedWeekField = (JComponent) captionedControl("First on-site week");
            List<JComponent> controls = List.of(panel.getScheduleTypeComboBox(), panel.getRemoteWeeksSpinner(),
                    panel.getOnSiteWeeksSpinner(), panel.getOnSiteDayComboBox(), selectedWeekField,
                    panel.getResetButton(), panel.getGenerateButton(), panel.getTodayButton(),
                    panel.getPreviousMonthButton(), panel.getNextMonthButton(), panel.getMonthlyViewButton(),
                    panel.getAnnualViewButton());
            for (JComponent control : controls) {
                assertEquals(expected, control.getPreferredSize().height, control::toString);
                // Sizes come from the look and feel: nothing is pinned to a fixed maximum.
                assertFalse(control.isMaximumSizeSet(), control::toString);
            }
        });
    }

    @Test
    @DisplayName("The selected week is read-only: a label, not an editable or focusable field")
    void selectedWeekIsReadOnly() {
        onEdt(() -> {
            Container field = (Container) ((Container) captionedControl("First on-site week")).getComponent(0);
            assertAll(
                    () -> assertEquals(CalendarStyle.STYLE_READ_ONLY_FIELD,
                            ((JComponent) field).getClientProperty(FlatClientProperties.STYLE_CLASS)),
                    () -> assertInstanceOf(JLabel.class, field.getComponent(0)),
                    () -> assertFalse(field.isFocusable()));
        });
    }

    @Test
    @DisplayName("The month arrows show chevron icons and keep their tooltips and accessible names")
    void monthArrowsUseChevrons() {
        onEdt(() -> {
            JButton previous = panel.getPreviousMonthButton();
            JButton next = panel.getNextMonthButton();
            assertAll(
                    () -> assertEquals(ChevronIcon.Direction.LEFT,
                            assertInstanceOf(ChevronIcon.class, previous.getIcon()).getDirection()),
                    () -> assertEquals(ChevronIcon.Direction.RIGHT,
                            assertInstanceOf(ChevronIcon.class, next.getIcon()).getDirection()),
                    () -> assertTrue(previous.getText().isEmpty()),
                    () -> assertTrue(next.getText().isEmpty()),
                    () -> assertEquals("The current month is the first one that can be shown", previous.getToolTipText()),
                    () -> assertEquals("Next month", next.getToolTipText()),
                    () -> assertEquals("Previous month", previous.getAccessibleContext().getAccessibleName()),
                    () -> assertEquals("Next month", next.getAccessibleContext().getAccessibleName()));
        });
    }

    @Test
    @DisplayName("The month stays centered and the arrows do not move between months")
    void monthStaysCentered() {
        Rectangle firstPrevious = null;
        Rectangle firstNext = null;
        for (int month = 0; month < 12; month++) {
            Rectangle[] bounds = onEdt(() -> {
                layOut(panel, 1000, 760);
                JLabel monthLabel = descendants(panel, JLabel.class).stream()
                        .filter(label -> panel.getMonthText().equals(label.getText())).findFirst().orElseThrow();
                return new Rectangle[] {boundsInPanel(panel.getPreviousMonthButton()),
                        boundsInPanel(panel.getNextMonthButton()), boundsInPanel(monthLabel)};
            });
            int monthCenter = bounds[2].x + bounds[2].width / 2;
            assertTrue(Math.abs(monthCenter - 500) <= 2, "month centered at " + monthCenter);
            if (firstPrevious == null) {
                firstPrevious = bounds[0];
                firstNext = bounds[1];
            } else {
                assertEquals(firstPrevious, bounds[0]);
                assertEquals(firstNext, bounds[1]);
            }
            onEdt(() -> panel.getNextMonthButton().doClick(0));
        }
    }

    @Test
    @DisplayName("Switching to Annual keeps the title centered and the arrows, Today and the view selector in place")
    void annualTitleStaysCentered() {
        Rectangle[] monthly = onEdt(this::toolbarBounds);
        onEdt(() -> panel.getAnnualViewButton().doClick(0));
        for (int year = 0; year < 3; year++) {
            Rectangle[] annual = onEdt(this::toolbarBounds);
            int titleCenter = annual[2].x + annual[2].width / 2;
            assertAll(
                    () -> assertTrue(Math.abs(titleCenter - 500) <= 2, "year centered at " + titleCenter),
                    () -> assertEquals(monthly[0], annual[0], "previous"),
                    () -> assertEquals(monthly[1], annual[1], "next"),
                    () -> assertEquals(monthly[3], annual[3], "Today"),
                    () -> assertEquals(monthly[4], annual[4], "view selector"),
                    () -> assertFalse(annual[4].intersects(annual[0]), "the selector does not reach the arrows"));
            onEdt(() -> panel.getNextMonthButton().doClick(0));
        }
    }

    @Test
    @DisplayName("At the initial window size, Annual shows all twelve months, four by three, without scrolling")
    void annualFitsAtInitialSize() {
        onEdt(() -> {
            panel.getAnnualViewButton().doClick(0);
            layOut(panel, 1100, 738); // the initial size, without a typical title bar and the menu bar
            AnnualCalendarPanel annual = panel.getAnnualCalendarPanel();
            assertEquals(4, annual.getColumnCount());
            assertFalse(annual.getScrollPane().getVerticalScrollBar().isVisible(), "no scroll bar");
            Rectangle viewport = boundsInPanel(annual.getScrollPane().getViewport());
            for (CompactMonthPanel month : annual.getMonthPanels()) {
                assertTrue(viewport.contains(boundsInPanel(month)), month.getMonth() + " is fully visible");
            }
            assertOutsideScrolling(annual);
        });
    }

    @Test
    @DisplayName("At the minimum size, Annual scrolls vertically; settings, toolbar and legend stay outside the scroll pane")
    void annualScrollsAtMinimumSize() {
        onEdt(() -> {
            panel.getAnnualViewButton().doClick(0);
            layOut(panel, MINIMUM_WIDTH, 560 - 37);
            AnnualCalendarPanel annual = panel.getAnnualCalendarPanel();
            // Three in a wide font, beside the statistics.
            assertTrue(annual.getColumnCount() >= 3, "columns: " + annual.getColumnCount());
            assertTrue(annual.getScrollPane().getVerticalScrollBar().isVisible(), "scroll bar");
            assertOutsideScrolling(annual);
            // Every month can be scrolled into view, December included.
            annual.scrollToMonth(java.time.Month.DECEMBER);
            layOut(panel, MINIMUM_WIDTH, 560 - 37);
            Rectangle visible = annual.getScrollPane().getViewport().getViewRect();
            CompactMonthPanel december = annual.getMonthPanels().getLast();
            Rectangle decemberBounds = SwingUtilities.convertRectangle(december.getParent(), december.getBounds(),
                    annual.getScrollPane().getViewport().getView());
            assertTrue(visible.contains(decemberBounds), visible + " contains " + decemberBounds);
            for (CompactMonthPanel month : annual.getMonthPanels()) {
                for (CompactDayCell cell : month.getCells()) {
                    assertTrue(cell.getHeight() >= cell.getFontMetrics(cell.getFont()).getAscent(), "legible cell");
                }
            }
        });
    }

    @ParameterizedTest(name = "{0}x{1}")
    @CsvSource({"1000, 698", "1000, 523", "1853, 986"})
    @DisplayName("In Annual both themes share the same layout")
    void annualThemesShareTheLayout(int width, int height) {
        onEdt(() -> panel.getAnnualViewButton().doClick(0));
        themesShareTheLayout(width, height);
    }

    /** The settings, toolbar and legend are laid out above and below the annual scroll pane. */
    private void assertOutsideScrolling(AnnualCalendarPanel annual) {
        Rectangle scrollPane = boundsInPanel(annual.getScrollPane());
        Rectangle toolbar = boundsInPanel(panel.getTodayButton());
        Rectangle legend = boundsInPanel(panel.getLegendEntries().getFirst());
        Rectangle generate = boundsInPanel(panel.getGenerateButton());
        assertAll(
                () -> assertTrue(toolbar.y + toolbar.height <= scrollPane.y, "toolbar above"),
                () -> assertTrue(generate.y + generate.height <= scrollPane.y, "settings above"),
                () -> assertTrue(legend.y >= scrollPane.y + scrollPane.height, "legend below"),
                () -> assertFalse(SwingUtilities.isDescendingFrom(panel.getTodayButton(), annual)),
                () -> assertFalse(SwingUtilities.isDescendingFrom(panel.getLegendEntries().getFirst(), annual)));
    }

    /** Previous, next, the title, Today and the view selector, laid out at the initial size. */
    private Rectangle[] toolbarBounds() {
        layOut(panel, 1000, 760);
        JLabel title = descendants(panel, JLabel.class).stream()
                .filter(label -> panel.getMonthText().equals(label.getText())).findFirst().orElseThrow();
        return new Rectangle[] {boundsInPanel(panel.getPreviousMonthButton()), boundsInPanel(panel.getNextMonthButton()),
                boundsInPanel(title), boundsInPanel(panel.getTodayButton()),
                boundsInPanel(panel.getMonthlyViewButton()).union(boundsInPanel(panel.getAnnualViewButton()))};
    }

    @Test
    @DisplayName("The weekly settings fit on one row at the minimum width and wrap without overlapping when narrower")
    void settingsWrap() {
        assertSettingsWrap(CAPTIONS);
    }

    @Test
    @DisplayName("The single-day settings fit on one row at the minimum width and wrap without overlapping when narrower")
    void singleDaySettingsWrap() {
        onEdt(() -> panel.getScheduleTypeComboBox().setSelectedItem(ScheduleType.SINGLE_DAY_EVERY_FOUR_WEEKS));
        assertSettingsWrap(SINGLE_DAY_CAPTIONS);
    }

    @Test
    @DisplayName("With the longer single-day summary active, the weekly settings still fit on one row")
    void weeklySettingsFitWithSingleDaySummary() {
        onEdt(() -> {
            panel.getScheduleTypeComboBox().setSelectedItem(ScheduleType.SINGLE_DAY_EVERY_FOUR_WEEKS);
            panel.getOnSiteDayComboBox().setSelectedItem(DayOfWeek.WEDNESDAY);
            CalendarPanel calendar = panel.getCalendarPanel();
            calendar.moveFocus(CalendarMonth.WEEK_COUNT);
            calendar.selectFocusedWeek();
            panel.getGenerateButton().doClick(0);
        });
        waitOnEdtUntil(() -> panel.getActiveSchedule() != null && !panel.isBusy(), "the schedule is saved");
        assertEquals(ScheduleType.SINGLE_DAY_EVERY_FOUR_WEEKS, onEdt(panel::getActiveSchedule).getType());
        assertOnOneRow(SINGLE_DAY_CAPTIONS);
        onEdt(() -> panel.getScheduleTypeComboBox().setSelectedItem(ScheduleType.WEEKLY));
        assertOnOneRow(CAPTIONS);
    }

    @Test
    @DisplayName("With the longest weekly summary active, the settings of either type still fit on one row")
    void settingsFitWithLongestWeeklySummary() {
        onEdt(() -> {
            panel.getRemoteWeeksSpinner().setValue(52);
            panel.getOnSiteWeeksSpinner().setValue(52);
            CalendarPanel calendar = panel.getCalendarPanel();
            calendar.moveFocus(CalendarMonth.WEEK_COUNT);
            calendar.selectFocusedWeek();
            panel.getGenerateButton().doClick(0);
        });
        waitOnEdtUntil(() -> panel.getActiveSchedule() != null && !panel.isBusy(), "the cycle is saved");
        assertEquals("Active: 52 remote + 52 on-site", onEdt(panel::getActiveCycleSummaryText));
        assertOnOneRow(CAPTIONS);
        onEdt(() -> panel.getScheduleTypeComboBox().setSelectedItem(ScheduleType.SINGLE_DAY_EVERY_FOUR_WEEKS));
        assertOnOneRow(SINGLE_DAY_CAPTIONS);
    }

    private void assertOnOneRow(List<String> captions) {
        List<Rectangle> wide = onEdt(() -> {
            layOut(panel, MINIMUM_WIDTH, 560);
            return captions.stream().map(caption -> boundsInPanel(captionedControl(caption).getParent())).toList();
        });
        assertTrue(wide.stream().allMatch(bounds -> bounds.y == wide.getFirst().y), wide::toString);
        // Nothing is pushed past the actions: the last field ends before Reset starts.
        Rectangle reset = onEdt(() -> boundsInPanel(panel.getResetButton()));
        assertTrue(wide.getLast().x + wide.getLast().width <= reset.x, wide.getLast() + " overlaps " + reset);
    }

    private void assertSettingsWrap(List<String> captions) {
        assertOnOneRow(captions);

        List<Rectangle> narrow = onEdt(() -> {
            layOut(panel, 420, 560);
            return captions.stream().map(caption -> boundsInPanel(captionedControl(caption).getParent())).toList();
        });
        assertNotEquals(narrow.getFirst().y, narrow.getLast().y, "the fields use more than one row");
        for (int first = 0; first < narrow.size(); first++) {
            for (int second = first + 1; second < narrow.size(); second++) {
                assertFalse(narrow.get(first).intersects(narrow.get(second)), narrow::toString);
            }
        }
        // The section grows with its rows: the last field stays inside it.
        Rectangle section = onEdt(() -> boundsInPanel(sectionOf(captionedControl(captions.getLast()))));
        assertTrue(section.contains(narrow.getLast()), section + " does not contain " + narrow.getLast());
    }

    // Spanish texts are longer. With some fonts the settings still fit on one row at the minimum
    // width; with wider ones (DejaVu Sans, for example) they wrap, as English does at larger
    // scales. Both are acceptable; cut or overlapping text is not, nor are the one-row guarantees
    // whenever the row fits.

    @Test
    @DisplayName("In Spanish, the settings of either type are laid out cleanly at the minimum width, with the longest summary")
    void spanishSettingsAreLaidOutCleanly() {
        onEdt(() -> showSpanish(panel));
        List<String> weekly = List.of("Tipo de modalidad", "Semanas remotas", "Semanas presenciales",
                "Primera semana presencial");
        List<String> singleDay = List.of("Tipo de modalidad", "Día presencial", "Semana de referencia");
        assertLaidOutCleanly(weekly);
        onEdt(() -> {
            panel.getRemoteWeeksSpinner().setValue(52);
            panel.getOnSiteWeeksSpinner().setValue(52);
            CalendarPanel calendar = panel.getCalendarPanel();
            calendar.moveFocus(CalendarMonth.WEEK_COUNT);
            calendar.selectFocusedWeek();
            panel.getGenerateButton().doClick(0);
        });
        waitOnEdtUntil(() -> panel.getActiveSchedule() != null && !panel.isBusy(), "the cycle is saved");
        assertEquals("Activo: 52 remotas + 52 presenciales", onEdt(panel::getActiveCycleSummaryText));
        assertLaidOutCleanly(weekly);
        onEdt(() -> {
            panel.getScheduleTypeComboBox().setSelectedItem(ScheduleType.SINGLE_DAY_EVERY_FOUR_WEEKS);
            panel.getOnSiteDayComboBox().setSelectedItem(DayOfWeek.WEDNESDAY);
        });
        assertLaidOutCleanly(singleDay);
    }

    /**
     * At the minimum width the fields are on one row before Reset, or wrap without overlapping
     * each other or the actions and stay inside their section; narrower, they always wrap.
     */
    private void assertLaidOutCleanly(List<String> captions) {
        onEdt(() -> invalidateTree(panel));
        if (settingsFitOnOneRow(captions)) {
            assertSettingsWrap(captions);
            return;
        }
        onEdt(() -> {
            layOut(panel, MINIMUM_WIDTH, 560);
            List<Rectangle> fields = captions.stream()
                    .map(caption -> boundsInPanel(captionedControl(caption).getParent())).toList();
            Rectangle actions = boundsInPanel(panel.getResetButton().getParent().getParent());
            Rectangle section = boundsInPanel(sectionOf(captionedControl(captions.getLast())));
            for (int first = 0; first < fields.size(); first++) {
                assertFalse(fields.get(first).intersects(actions), fields.get(first) + " overlaps " + actions);
                assertTrue(section.contains(fields.get(first)), section + " does not contain " + fields.get(first));
                for (int second = first + 1; second < fields.size(); second++) {
                    assertFalse(fields.get(first).intersects(fields.get(second)), fields::toString);
                }
            }
        });
    }

    /** Whether the fields are on one row before Reset at the minimum width. */
    private boolean settingsFitOnOneRow(List<String> captions) {
        return onEdt(() -> {
            layOut(panel, MINIMUM_WIDTH, 560);
            List<Rectangle> fields = captions.stream()
                    .map(caption -> boundsInPanel(captionedControl(caption).getParent())).toList();
            Rectangle reset = boundsInPanel(panel.getResetButton());
            return fields.stream().allMatch(bounds -> bounds.y == fields.getFirst().y)
                    && fields.getLast().x + fields.getLast().width <= reset.x;
        });
    }

    @Test
    @DisplayName("In Spanish, all six weeks show the day number and the work mode at the initial size, and at the minimum size when the settings fit on one row")
    void spanishCellsFit() {
        onEdt(() -> showSpanish(panel));
        assertCellsFit(1000, 698);
        if (settingsFitOnOneRow(CAPTIONS_ES)) {
            assertCellsFit(MINIMUM_WIDTH, 560 - 37);
        }
    }

    @ParameterizedTest(name = "{0} {1}x{2}")
    @CsvSource({"MONTHLY, 1000, 523", "MONTHLY, 1000, 698", "ANNUAL, 1000, 523", "ANNUAL, 1000, 698"})
    @DisplayName("In Spanish, no text of the window is cut at the minimum and initial sizes")
    void spanishTextsAreNotCut(CalendarView view, int width, int height) {
        onEdt(() -> showSpanish(panel));
        boolean oneRow = settingsFitOnOneRow(CAPTIONS_ES);
        onEdt(() -> {
            if (view == CalendarView.ANNUAL) {
                panel.getAnnualViewButton().doClick(0);
            }
            invalidateTree(panel);
            layOut(panel, width, height);
            List<String> cut = new ArrayList<>();
            for (JComponent component : descendants(panel, JComponent.class)) {
                String text = component instanceof JLabel label ? label.getText()
                        : component instanceof AbstractButton button ? button.getText() : null;
                if (text == null || text.isEmpty() || !isShowingIn(component, panel)) {
                    continue;
                }
                if (component.getParent() instanceof DayCell && component.getWidth() == 0) {
                    // Left out on purpose where the date has one line, never cut (RF-24).
                    continue;
                }
                if (component.getWidth() < component.getPreferredSize().width) {
                    cut.add(text + ": " + component.getWidth() + " < " + component.getPreferredSize().width);
                }
            }
            assertEquals(List.of(), cut);
            AnnualCalendarPanel annual = panel.getAnnualCalendarPanel();
            if (view == CalendarView.ANNUAL) {
                assertFalse(annual.getScrollPane().getHorizontalScrollBar().isVisible(), "no horizontal scrolling");
                if (oneRow && height == 698) {
                    assertEquals(4, annual.getColumnCount(), "four by three, as in English");
                    assertFalse(annual.getScrollPane().getVerticalScrollBar().isVisible());
                }
            }
        });
    }

    /**
     * Shows the panel in Spanish and forgets every size measured in English. Headless, the panel is
     * never validated, so a text change does not invalidate its containers as it would in a window,
     * and a layout manager would keep sizes measured for the English texts.
     */
    private static void showSpanish(MainPanel panel) {
        panel.applyLanguage(Messages.of(ApplicationLanguage.SPANISH));
        invalidateTree(panel);
    }

    private static void invalidateTree(Container container) {
        container.invalidate();
        for (Component child : container.getComponents()) {
            if (child instanceof Container nested) {
                invalidateTree(nested);
            } else {
                child.invalidate();
            }
        }
    }

    /** Whether the component and its ancestors up to the root are visible: headless, nothing is showing. */
    private static boolean isShowingIn(Component component, Container root) {
        for (Component current = component; current != null && current != root; current = current.getParent()) {
            if (!current.isVisible()) {
                return false;
            }
        }
        return true;
    }

    @Test
    @DisplayName("At the minimum size, all six weeks show both the day number and the work mode")
    void cellsFitAtMinimumSize() {
        assertCellsFit(MINIMUM_WIDTH, 560 - 37); // the window minimum, without a typical title bar
    }

    private void assertCellsFit(int width, int height) {
        onEdt(() -> {
            layOut(panel, width, height);
            for (DayCell cell : panel.getCalendarPanel().getCells()) {
                Insets insets = cell.getInsets();
                int needed = insets.top + cell.getDayLabel().getPreferredSize().height
                        + cell.getModeLabel().getPreferredSize().height + insets.bottom;
                assertTrue(cell.getHeight() >= needed, cell.getDate() + ": " + cell.getHeight() + " < " + needed);
            }
        });
    }

    @ParameterizedTest(name = "{0}x{1}")
    @CsvSource({"1000, 698", "1000, 523", "1853, 986"})
    @DisplayName("Both themes share the same layout: every component keeps its bounds and padding across theme changes")
    void themesShareTheLayout(int width, int height) {
        List<String> light = onEdt(() -> geometry(width, height));
        FlatLafExtension.changeTheme(ApplicationTheme.DARK, panel, panel::refreshTheme);
        List<String> dark = onEdt(() -> geometry(width, height));
        FlatLafExtension.changeTheme(ApplicationTheme.LIGHT, panel, panel::refreshTheme);
        List<String> lightAgain = onEdt(() -> geometry(width, height));
        assertAll(
                () -> assertEquals(light, dark, "Dark differs from Light"),
                () -> assertEquals(light, lightAgain, "Light differs after a round trip"));
    }

    @Test
    @DisplayName("In single-day mode both themes share the same layout")
    void singleDayThemesShareTheLayout() {
        onEdt(() -> panel.getScheduleTypeComboBox().setSelectedItem(ScheduleType.SINGLE_DAY_EVERY_FOUR_WEEKS));
        themesShareTheLayout(MINIMUM_WIDTH, 523);
    }

    @Test
    @DisplayName("After a theme change, all six weeks still show the work mode at the minimum size")
    void cellsFitAtMinimumSizeInDarkTheme() {
        FlatLafExtension.changeTheme(ApplicationTheme.DARK, panel, panel::refreshTheme);
        cellsFitAtMinimumSize();
    }

    @Test
    @DisplayName("Marking today makes the number bold without moving the cell content")
    void todayKeepsCellLayout() {
        onEdt(() -> {
            List<DayCell> cells = panel.getCalendarPanel().getCells();
            DayCell today = cells.stream().filter(DayCell::isToday).findFirst().orElseThrow();
            DayCell other = cells.stream().filter(cell -> !cell.isToday()).findFirst().orElseThrow();
            Font todayFont = today.getDayLabel().getFont();
            Font regularFont = other.getDayLabel().getFont();
            assertAll(
                    () -> assertEquals(other.getInsets(), today.getInsets()),
                    () -> assertTrue(todayFont.isBold()),
                    () -> assertFalse(regularFont.isBold()),
                    () -> assertEquals(regularFont.getSize(), todayFont.getSize()),
                    // The day number is larger than the text of the interface.
                    () -> assertTrue(regularFont.getSize() > UIManager.getFont("Label.font").getSize()));
        });
    }

    // ---- Helpers ------------------------------------------------------------------------

    /** Bounds and insets of every component of the laid-out panel, in tree order. */
    private List<String> geometry(int width, int height) {
        layOut(panel, width, height);
        List<String> geometry = new ArrayList<>();
        collectGeometry(panel, "", geometry);
        return geometry;
    }

    private static void collectGeometry(Container container, String path, List<String> geometry) {
        Component[] children = container.getComponents();
        for (int index = 0; index < children.length; index++) {
            Component child = children[index];
            String childPath = path + "/" + index + ":" + child.getClass().getSimpleName();
            Rectangle bounds = child.getBounds();
            Insets insets = child instanceof JComponent component ? component.getInsets() : new Insets(0, 0, 0, 0);
            geometry.add(childPath + " " + bounds.x + "," + bounds.y + " " + bounds.width + "x" + bounds.height
                    + " insets " + insets.top + "," + insets.left + "," + insets.bottom + "," + insets.right);
            // The internals of spinners, combo boxes and scroll bars belong to the look and feel: a
            // theme change recreates them (the arrow button of a combo box, or the hidden arrow
            // buttons of a scroll bar, get other insets, not other bounds).
            if (child instanceof Container childContainer && !(child instanceof javax.swing.JSpinner)
                    && !(child instanceof javax.swing.JComboBox) && !(child instanceof javax.swing.JScrollBar)) {
                collectGeometry(childContainer, childPath, geometry);
            }
        }
    }

    /** Lays out the whole panel at a size; wrapping layouts need a few passes to settle. */
    private static void layOut(Container root, int width, int height) {
        root.setSize(width, height);
        for (int pass = 0; pass < 3; pass++) {
            layOutTree(root);
        }
    }

    private static void layOutTree(Container container) {
        container.doLayout();
        for (Component child : container.getComponents()) {
            if (child instanceof Container childContainer) {
                layOutTree(childContainer);
            }
        }
    }

    private Rectangle boundsInPanel(Component component) {
        return SwingUtilities.convertRectangle(component.getParent(), component.getBounds(), panel);
    }

    /** The control below a caption: the component the caption's panel holds in its center. */
    private Component captionedControl(String caption) {
        JLabel label = descendants(panel, JLabel.class).stream()
                .filter(candidate -> caption.equals(candidate.getText())).findFirst().orElseThrow();
        Container field = label.getParent();
        return Stream.of(field.getComponents()).filter(component -> component != label).findFirst().orElseThrow();
    }

    private static Container sectionOf(Component component) {
        Container parent = component.getParent();
        while (parent != null && !(parent instanceof JComponent styled
                && CalendarStyle.STYLE_SECTION.equals(styled.getClientProperty(FlatClientProperties.STYLE_CLASS)))) {
            parent = parent.getParent();
        }
        return parent;
    }

    private static <T extends Component> List<T> descendants(Container root, Class<T> type) {
        List<T> found = new ArrayList<>();
        for (Component child : root.getComponents()) {
            if (type.isInstance(child)) {
                found.add(type.cast(child));
            }
            if (child instanceof Container container) {
                found.addAll(descendants(container, type));
            }
        }
        return found;
    }
}
