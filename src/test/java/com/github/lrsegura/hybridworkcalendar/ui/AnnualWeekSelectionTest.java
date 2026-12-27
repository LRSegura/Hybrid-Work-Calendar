package com.github.lrsegura.hybridworkcalendar.ui;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static com.github.lrsegura.hybridworkcalendar.ui.SwingTestSupport.onEdt;
import static com.github.lrsegura.hybridworkcalendar.ui.SwingTestSupport.waitOnEdtUntil;

import java.awt.Color;
import java.awt.Component;
import java.awt.Container;
import java.awt.Dimension;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.event.ActionEvent;
import java.awt.event.KeyEvent;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.Year;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Predicate;
import java.util.stream.Stream;

import javax.swing.AbstractButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.KeyStroke;
import javax.swing.SwingUtilities;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;

import com.github.lrsegura.hybridworkcalendar.config.ApplicationConfigStore;
import com.github.lrsegura.hybridworkcalendar.config.ConfigLoadResult;
import com.github.lrsegura.hybridworkcalendar.domain.CalendarMonth;
import com.github.lrsegura.hybridworkcalendar.domain.Horizons;
import com.github.lrsegura.hybridworkcalendar.domain.ScheduleType;
import com.github.lrsegura.hybridworkcalendar.domain.WorkMode;
import com.github.lrsegura.hybridworkcalendar.domain.WorkSchedule;
import com.github.lrsegura.hybridworkcalendar.i18n.ApplicationLanguage;
import com.github.lrsegura.hybridworkcalendar.i18n.Messages;

/**
 * The reference week selected in the annual view (RF-19), with real mouse events and key bindings:
 * the dates it marks, the state it shares with the monthly view, and when it is not available.
 */
@ExtendWith(FlatLafExtension.class)
class AnnualWeekSelectionTest {

    private static final Clock CLOCK = Clock.fixed(Instant.parse("2027-01-01T12:00:00Z"), ZoneOffset.UTC);
    private static final String REST = "theme=LIGHT\nlanguage=ENGLISH\n";
    private static final String NO_CYCLE =
            "schemaVersion=3\nscheduleType=WEEKLY\nremoteWeeks=3\nonSiteWeeks=1\nreferenceWeekStart=\n" + REST;
    private static final String CYCLE = NO_CYCLE.replace("Start=", "Start=2027-01-17");
    private static final String REMOTE = "schemaVersion=3\nscheduleType=FULLY_REMOTE\n" + REST;
    private static final String LAST_HYBRID = "lastHybrid.scheduleType=WEEKLY\nlastHybrid.remoteWeeks=2\n"
            + "lastHybrid.onSiteWeeks=1\nlastHybrid.referenceWeekStart=2027-01-17\n";
    private static final WorkSchedule ACTIVE = new WorkSchedule(LocalDate.of(2027, 1, 17), 3, 1);
    private static final LocalDate JUNE_27 = LocalDate.of(2027, 6, 27);
    private static final LocalDate JULY_1 = LocalDate.of(2027, 7, 1);
    private static final LocalDate MARCH_10 = LocalDate.of(2027, 3, 10);
    private static final LocalDate MARCH_7 = LocalDate.of(2027, 3, 7);

    @TempDir
    Path temporaryDirectory;

    private final ManualExecutor executor = new ManualExecutor();
    private Clock clock = CLOCK;
    private MainPanel panel;
    private AnnualCalendarPanel annual;

    private Path configFile() {
        return temporaryDirectory.resolve("config.properties");
    }

    private String config() throws IOException {
        return Files.readString(configFile(), StandardCharsets.ISO_8859_1);
    }

    /** Opens the window with a configuration and shows Annual. */
    private void open(String content) throws IOException {
        open(content, ApplicationLanguage.ENGLISH);
    }

    private void open(String content, ApplicationLanguage language) throws IOException {
        Files.writeString(configFile(), content, StandardCharsets.ISO_8859_1);
        restart(language);
    }

    private void restart(ApplicationLanguage language) {
        ApplicationConfigStore store = new ApplicationConfigStore(configFile());
        ConfigLoadResult loaded = store.load();
        panel = onEdt(() -> new MainPanel(clock, store, loaded, executor, Messages.of(language)));
        annual = panel.getAnnualCalendarPanel();
        click(panel.getAnnualViewButton());
        layOut(698);
    }

    private void layOut(int height) {
        onEdt(() -> {
            invalidateTree(panel);
            panel.setSize(1000, height);
            for (int pass = 0; pass < 4; pass++) {
                layOutTree(panel);
            }
        });
    }

    private static void click(AbstractButton button) {
        onEdt(() -> button.doClick(0));
    }

    private CompactDayCell cell(LocalDate date) {
        return onEdt(() -> annual.getMonthPanels().get(date.getMonthValue() - 1).cellOf(date));
    }

    private static void send(JComponent target, int id, int button, Point point) {
        onEdt(() -> target.dispatchEvent(new MouseEvent(target, id, 0, 0, point.x, point.y, 1, false, button)));
    }

    private void press(LocalDate date) {
        send(cell(date), MouseEvent.MOUSE_PRESSED, MouseEvent.BUTTON1, new Point(3, 3));
    }

    private void enter(LocalDate date) {
        send(cell(date), MouseEvent.MOUSE_ENTERED, MouseEvent.NOBUTTON, new Point(3, 3));
    }

    private void key(int keyCode) {
        key(onEdt(annual::getMonthGrid), keyCode);
    }

    private static void key(JComponent grid, int keyCode) {
        onEdt(() -> grid.getActionMap().get(grid.getInputMap(JComponent.WHEN_FOCUSED)
                .get(KeyStroke.getKeyStroke(keyCode, 0))).actionPerformed(new ActionEvent(grid, 0, "")));
    }

    private void choose(ScheduleType type) {
        onEdt(() -> panel.getScheduleTypeComboBox().setSelectedItem(type));
    }

    private void finish() {
        executor.runAll();
        waitOnEdtUntil(() -> !panel.isBusy(), "the file operation finishes");
    }

    private void generate() {
        click(panel.getGenerateButton());
        finish();
    }

    private void goToYear(int year) {
        int years = year - onEdt(annual::getYear).getValue();
        for (int step = 0; step < Math.abs(years); step++) {
            click(years > 0 ? panel.getNextMonthButton() : panel.getPreviousMonthButton());
        }
        assertEquals(year, onEdt(annual::getYear).getValue());
    }

    private LocalDate selected() {
        return onEdt(panel::getSelectedWeekStart);
    }

    private String status() {
        return onEdt(panel::getStatusText).strip();
    }

    /** Every date of the year whose cell shows something; it also checks that no empty slot does. */
    private List<LocalDate> datesWith(Predicate<CompactDayCell.Highlight> shown) {
        return onEdt(() -> {
            List<LocalDate> dates = new ArrayList<>();
            for (CompactMonthPanel month : annual.getMonthPanels()) {
                for (CompactDayCell cell : month.getCells()) {
                    if (cell.isPlaceholder()) {
                        assertEquals(CompactDayCell.Highlight.NONE, cell.getHighlight(), "an empty slot");
                    } else if (shown.test(cell.getHighlight())) {
                        dates.add(cell.getDate());
                    }
                }
            }
            return dates;
        });
    }

    private List<LocalDate> outlined() {
        return datesWith(CompactDayCell.Highlight::inSelectedWeek);
    }

    private List<LocalDate> hovered() {
        return datesWith(CompactDayCell.Highlight::hovered);
    }

    private static List<LocalDate> dates(String first, String last) {
        return LocalDate.parse(first).datesUntil(LocalDate.parse(last).plusDays(1)).toList();
    }

    private void assertColors(WorkSchedule schedule) {
        onEdt(() -> annual.getMonthPanels().stream().flatMap(month -> month.getCells().stream())
                .filter(cell -> !cell.isPlaceholder()).forEach(cell -> {
                    LocalDate date = cell.getDate();
                    WorkMode expected = Horizons.expectedMode(date, schedule, LocalDate.now(CLOCK));
                    assertEquals(expected, cell.getWorkMode(), date::toString);
                }));
    }

    @Nested
    @DisplayName("Mouse")
    class Mouse {

        @ParameterizedTest(name = "{0} selects {1} and marks {2} to {3}")
        @CsvSource({
                "2027-03-10, 2027-03-07, 2027-03-07, 2027-03-13",
                "2027-03-07, 2027-03-07, 2027-03-07, 2027-03-13",
                "2027-03-13, 2027-03-07, 2027-03-07, 2027-03-13",
                "2027-06-30, 2027-06-27, 2027-06-27, 2027-07-03",
                "2027-07-01, 2027-06-27, 2027-06-27, 2027-07-03",
                "2027-12-31, 2027-12-26, 2027-12-26, 2027-12-31",
                "2027-01-01, 2026-12-27, 2027-01-01, 2027-01-02",
                "2028-02-29, 2028-02-27, 2028-02-27, 2028-03-04",
        })
        @DisplayName("A date selects its whole week, marked on every date of the year it has")
        void selectsTheWeek(LocalDate clicked, LocalDate weekStart, String first, String last) throws IOException {
            open(NO_CYCLE);
            goToYear(clicked.getYear());
            enter(clicked);
            assertEquals(dates(first, last), hovered());
            YearMonth cursor = onEdt(panel::getNavigationCursor);
            press(clicked);
            assertAll(
                    () -> assertEquals(weekStart, selected()),
                    () -> assertEquals(dates(first, last), outlined()),
                    () -> assertEquals(List.of(), hovered(), "the selected week shows no hover"),
                    () -> assertEquals(Messages.english().weekRange(weekStart), onEdt(panel::getSelectedWeekText)),
                    () -> assertEquals(CalendarView.ANNUAL, onEdt(panel::getView)),
                    () -> assertEquals(cursor, onEdt(panel::getNavigationCursor)),
                    () -> assertTrue(onEdt(panel.getGenerateButton()::isEnabled)),
                    () -> assertNull(onEdt(panel::getActiveSchedule)),
                    () -> assertEquals(0, executor.pendingCount()),
                    () -> assertEquals(NO_CYCLE, config()));
        }

        @Test
        @DisplayName("Every date of two years, none past, weekends included, selects the week of the domain")
        void everyDate() {
            for (int year : new int[] {2027, 2028}) {
                AnnualCalendarPanel alone = onEdt(AnnualCalendarPanel::new);
                List<LocalDate> reported = new ArrayList<>();
                onEdt(() -> {
                    alone.setWeekSelectable(true);
                    alone.setWeekSelectionListener(reported::add);
                    alone.showYear(Year.of(year), LocalDate.of(2027, 1, 1), null);
                    alone.setSize(1000, 700);
                    layOutTree(alone);
                    layOutTree(alone);
                    for (LocalDate date = LocalDate.of(year, 1, 1); date.getYear() == year; date = date.plusDays(1)) {
                        alone.setSelectedWeekStart(null);
                        CompactDayCell cell = alone.getMonthPanels().get(date.getMonthValue() - 1).cellOf(date);
                        cell.dispatchEvent(new MouseEvent(cell, MouseEvent.MOUSE_PRESSED, 0, 0, 2, 2, 1, false,
                                MouseEvent.BUTTON1));
                    }
                });
                assertEquals(LocalDate.of(year, 1, 1).datesUntil(LocalDate.of(year + 1, 1, 1))
                        .map(WorkSchedule::weekStartOf).toList(), reported);
            }
        }

        @Test
        @DisplayName("Another week replaces the selection; the same one again, other buttons, blanks and labels do nothing")
        void whatDoesNotSelect() throws IOException {
            open(NO_CYCLE + "holiday.2027-03-10=Sample\n");
            press(LocalDate.of(2027, 5, 5));
            press(MARCH_10);
            assertEquals(MARCH_7, selected(), "a holiday identifies its week too");
            List<LocalDate> reported = new ArrayList<>();
            onEdt(() -> annual.setWeekSelectionListener(reported::add));
            press(LocalDate.of(2027, 3, 12));
            CompactDayCell other = cell(LocalDate.of(2027, 8, 4));
            send(other, MouseEvent.MOUSE_PRESSED, MouseEvent.BUTTON2, new Point(3, 3));
            send(other, MouseEvent.MOUSE_PRESSED, MouseEvent.BUTTON3, new Point(3, 3));
            CompactMonthPanel january = onEdt(() -> annual.getMonthPanels().getFirst());
            CompactDayCell blank = onEdt(() -> january.getCells().getFirst());
            send(blank, MouseEvent.MOUSE_ENTERED, MouseEvent.NOBUTTON, new Point(3, 3));
            assertEquals(List.of(), hovered());
            for (JComponent target : List.of(blank, january.getDayNameLabels().getFirst(), january,
                    onEdt(annual::getMonthGrid))) {
                send(target, MouseEvent.MOUSE_PRESSED, MouseEvent.BUTTON1, new Point(1, 1));
            }
            assertAll(
                    () -> assertTrue(onEdt(blank::isPlaceholder)),
                    () -> assertEquals(List.of(), reported),
                    () -> assertEquals(dates("2027-03-07", "2027-03-13"), outlined()));
        }

        @Test
        @DisplayName("The hover does not go out between two dates of a week, and goes when the pointer leaves the dates")
        void hover() throws IOException {
            open(NO_CYCLE);
            CompactDayCell wednesday = cell(MARCH_10);
            enter(MARCH_10);
            List<LocalDate> week = dates("2027-03-07", "2027-03-13");
            // Out through the right side, into the gap before Thursday.
            send(wednesday, MouseEvent.MOUSE_EXITED, MouseEvent.NOBUTTON, new Point(wednesday.getWidth(), 3));
            assertEquals(week, hovered(), "in the gap");
            enter(LocalDate.of(2027, 3, 11));
            assertEquals(week, hovered());
            enter(LocalDate.of(2027, 3, 17));
            assertEquals(dates("2027-03-14", "2027-03-20"), hovered());
            send(cell(LocalDate.of(2027, 3, 17)), MouseEvent.MOUSE_EXITED, MouseEvent.NOBUTTON, new Point(-900, 3));
            assertEquals(List.of(), hovered());
        }

        @Test
        @DisplayName("No hover is left after another year, type, planning mode or view")
        void staleHover() throws IOException {
            open(CYCLE);
            List<Runnable> changes = List.of(
                    () -> click(panel.getNextMonthButton()),
                    () -> choose(ScheduleType.FULLY_REMOTE),
                    () -> click(panel.getModeButton(PlanningMode.VACATION_PLANNER)),
                    () -> click(panel.getMonthlyViewButton()));
            for (int index = 0; index < changes.size(); index++) {
                enter(LocalDate.of(onEdt(annual::getYear).getValue(), 3, 10));
                assertEquals(7, hovered().size(), "before change " + index);
                changes.get(index).run();
                assertEquals(List.of(), hovered(), "after change " + index);
                choose(ScheduleType.WEEKLY);
                click(panel.getModeButton(PlanningMode.WORK_SCHEDULE));
                click(panel.getAnnualViewButton());
                assertEquals(List.of(), hovered(), "back from change " + index);
            }
        }
    }

    @Nested
    @DisplayName("Keyboard and accessibility")
    class Keyboard {

        @Test
        @DisplayName("Arrows move a date through months and rows without selecting; Enter and Space select its week")
        void keys() throws IOException {
            open(NO_CYCLE);
            assertEquals(LocalDate.of(2027, 1, 1), onEdt(annual::getFocusedDate), "today");
            for (int day = 0; day < 12; day++) {
                key(KeyEvent.VK_RIGHT);
            }
            key(KeyEvent.VK_LEFT);
            key(KeyEvent.VK_DOWN);
            key(KeyEvent.VK_DOWN);
            key(KeyEvent.VK_DOWN);
            assertAll(
                    () -> assertEquals(LocalDate.of(2027, 2, 2), onEdt(annual::getFocusedDate)),
                    () -> assertNull(selected()));
            key(KeyEvent.VK_ENTER);
            assertEquals(LocalDate.of(2027, 1, 31), selected());
            key(KeyEvent.VK_UP);
            key(KeyEvent.VK_RIGHT);
            assertEquals(LocalDate.of(2027, 1, 31), selected(), "moving selects nothing");
            key(KeyEvent.VK_SPACE);
            assertAll(
                    () -> assertEquals(LocalDate.of(2027, 1, 24), selected()),
                    () -> assertEquals(LocalDate.of(2027, 1, 27), onEdt(annual::getFocusedDate), "stays on its date"),
                    () -> assertEquals(CalendarView.ANNUAL, onEdt(panel::getView)));
        }

        @Test
        @DisplayName("The arrows stop at both ends of the year")
        void yearBoundaries() throws IOException {
            open(NO_CYCLE);
            press(LocalDate.of(2027, 1, 1));
            key(KeyEvent.VK_LEFT);
            key(KeyEvent.VK_UP);
            assertEquals(LocalDate.of(2027, 1, 1), onEdt(annual::getFocusedDate));
            press(LocalDate.of(2027, 12, 31));
            key(KeyEvent.VK_RIGHT);
            key(KeyEvent.VK_DOWN);
            assertAll(
                    () -> assertEquals(LocalDate.of(2027, 12, 31), onEdt(annual::getFocusedDate)),
                    () -> assertEquals(Year.of(2027), onEdt(annual::getYear)));
        }

        @Test
        @DisplayName("The focus starts on the selected week, or its part in the year, else today, else January 1")
        void initialFocus() throws IOException {
            open(NO_CYCLE);
            press(LocalDate.of(2027, 1, 2));
            click(panel.getNextMonthButton());
            assertEquals(LocalDate.of(2028, 1, 1), onEdt(annual::getFocusedDate), "neither the week nor today");
            click(panel.getPreviousMonthButton());
            assertEquals(LocalDate.of(2027, 1, 1), onEdt(annual::getFocusedDate), "the second part of the week");
            press(LocalDate.of(2027, 3, 10));
            click(panel.getNextMonthButton());
            click(panel.getPreviousMonthButton());
            assertEquals(LocalDate.of(2027, 3, 7), onEdt(annual::getFocusedDate), "its Sunday");
        }

        @Test
        @DisplayName("One Tab stop for the dates and one for each heading, only while weeks can be selected")
        void tabStops() throws IOException {
            open(NO_CYCLE);
            assertAll(
                    () -> assertTrue(onEdt(annual.getMonthGrid()::isFocusable)),
                    () -> assertTrue(onEdt(() -> annual.getMonthPanels().stream()
                            .flatMap(month -> month.getCells().stream()).noneMatch(Component::isFocusable))),
                    () -> assertTrue(onEdt(() -> annual.getMonthPanels().stream()
                            .allMatch(month -> month.getHeadingButton().isFocusable()))));
            choose(ScheduleType.FULLY_REMOTE);
            LocalDate focused = onEdt(annual::getFocusedDate);
            key(KeyEvent.VK_RIGHT);
            key(KeyEvent.VK_ENTER);
            press(MARCH_10);
            enter(MARCH_10);
            assertAll(
                    () -> assertFalse(onEdt(annual.getMonthGrid()::isFocusable)),
                    () -> assertEquals(focused, onEdt(annual::getFocusedDate)),
                    () -> assertNull(selected()),
                    () -> assertEquals(List.of(), hovered()),
                    () -> assertEquals("The chosen schedule type has no reference week, so there is no week to select.",
                            onEdt(() -> annual.getMonthGrid().getAccessibleContext().getAccessibleDescription())));
        }

        @Test
        @DisplayName("Moving to a date out of sight scrolls to it; a theme change or navigation of nothing does not scroll")
        void scrolls() throws IOException {
            open(NO_CYCLE);
            layOut(523);
            JComponent grid = onEdt(annual::getMonthGrid);
            assertTrue(onEdt(() -> grid.getHeight() > grid.getVisibleRect().height), "the year does not fit");
            for (int week = 0; week < 49; week++) {
                key(KeyEvent.VK_DOWN);
                assertTrue(onEdt(() -> {
                    CompactDayCell cell = annual.getMonthPanels().get(annual.getFocusedDate().getMonthValue() - 1)
                            .cellOf(annual.getFocusedDate());
                    return cell.getVisibleRect().getSize().equals(cell.getSize());
                }));
            }
            Rectangle visible = onEdt(grid::getVisibleRect);
            assertTrue(visible.y > 0);
            YearMonth cursor = onEdt(panel::getNavigationCursor);
            key(KeyEvent.VK_ENTER);
            onEdt(() -> panel.applyLanguage(Messages.of(ApplicationLanguage.SPANISH)));
            onEdt(panel::refreshTheme);
            assertAll(
                    () -> assertEquals(visible, onEdt(grid::getVisibleRect)),
                    () -> assertEquals(cursor, onEdt(panel::getNavigationCursor)),
                    () -> assertEquals(LocalDate.of(2027, 12, 10), onEdt(annual::getFocusedDate)));
        }

        @Test
        @DisplayName("The description names the date, its week and the keys, in the language shown")
        void descriptions() throws IOException {
            open(NO_CYCLE);
            press(LocalDate.of(2027, 6, 30));
            JComponent grid = onEdt(annual::getMonthGrid);
            assertAll(
                    () -> assertEquals("Annual calendar, 2027", onEdt(() -> grid.getAccessibleContext().getAccessibleName())),
                    () -> assertEquals("Wednesday, June 30, 2027 — No active cycle. Week: "
                            + Messages.english().weekRange(JUNE_27)
                            + ". Use the arrow keys to move between dates, then Enter or Space to select the week.",
                            onEdt(() -> grid.getAccessibleContext().getAccessibleDescription())));
            Messages spanish = Messages.of(ApplicationLanguage.SPANISH);
            onEdt(() -> panel.applyLanguage(spanish));
            String description = onEdt(() -> grid.getAccessibleContext().getAccessibleDescription());
            assertAll(
                    () -> assertTrue(description.contains("Semana: " + spanish.weekRange(JUNE_27)), description),
                    () -> assertTrue(description.endsWith("pulsa Intro o Espacio para seleccionar la semana."), description),
                    () -> assertEquals(dates("2027-06-27", "2027-07-03"), outlined()));
        }
    }

    @Nested
    @DisplayName("State shared with the monthly view")
    class SharedState {

        @Test
        @DisplayName("A week selected in either view is the selection of both, also when its month is not shown")
        void bothViews() throws IOException {
            open(NO_CYCLE);
            press(JULY_1);
            assertEquals(JUNE_27, onEdt(panel.getCalendarPanel()::getSelectedWeekStart));
            click(panel.getMonthlyViewButton());
            assertEquals(YearMonth.of(2027, 1), onEdt(panel::getNavigationCursor));
            onEdt(() -> {
                CalendarPanel monthly = panel.getCalendarPanel();
                layOutTree(panel);
                DayCell friday = monthly.getCells().get(12);
                friday.dispatchEvent(new MouseEvent(friday, MouseEvent.MOUSE_PRESSED, 0, 0, 3, 3, 1, false, MouseEvent.BUTTON1));
            });
            LocalDate weekStart = selected();
            assertNotEquals(JUNE_27, weekStart);
            click(panel.getAnnualViewButton());
            assertEquals(weekStart.datesUntil(weekStart.plusDays(7)).toList(), outlined());
            goToYear(2028);
            assertAll(() -> assertEquals(List.of(), outlined()), () -> assertEquals(weekStart, selected()));
            goToYear(2027);
            assertEquals(7, outlined().size());
        }

        @ParameterizedTest(name = "{0}")
        @EnumSource(value = ScheduleType.class, names = {"WEEKLY", "SINGLE_DAY_EVERY_FOUR_WEEKS"})
        @DisplayName("While Annual is shown the hidden monthly view follows its week and selects none; shown again, it does")
        void hiddenMonthly(ScheduleType type) throws IOException {
            open(CYCLE);
            choose(type);
            press(JULY_1);
            CalendarPanel monthly = onEdt(panel::getCalendarPanel);
            LocalDate focused = onEdt(monthly::getFocusedWeekStart);
            assertNotEquals(JUNE_27, focused, "the attempts are about another week");
            assertEquals(JUNE_27, onEdt(monthly::getSelectedWeekStart), "the hidden view follows");

            JComponent grid = onEdt(monthly::getGrid);
            key(grid, KeyEvent.VK_ENTER);
            key(grid, KeyEvent.VK_SPACE);
            DayCell friday = onEdt(monthly::getCells).get(12);
            send(friday, MouseEvent.MOUSE_PRESSED, MouseEvent.BUTTON1, new Point(3, 3));
            assertAll(
                    () -> assertEquals(JUNE_27, selected()),
                    () -> assertEquals(JUNE_27, onEdt(monthly::getSelectedWeekStart)),
                    () -> assertEquals(dates("2027-06-27", "2027-07-03"), outlined()),
                    () -> assertEquals(focused, onEdt(monthly::getFocusedWeekStart)),
                    () -> assertEquals(ACTIVE, onEdt(panel::getActiveSchedule)),
                    () -> assertColors(ACTIVE),
                    () -> assertEquals(CYCLE, config()));

            click(panel.getMonthlyViewButton());
            assertEquals(JUNE_27, onEdt(monthly::getSelectedWeekStart));
            key(grid, KeyEvent.VK_ENTER);
            assertEquals(focused, selected());
            layOut(698);
            send(friday, MouseEvent.MOUSE_PRESSED, MouseEvent.BUTTON1, new Point(3, 3));
            LocalDate week = onEdt(() -> WorkSchedule.weekStartOf(friday.getDate()));
            assertAll(
                    () -> assertNotEquals(focused, week),
                    () -> assertEquals(week, selected()));
            click(panel.getAnnualViewButton());
            assertEquals(week.datesUntil(week.plusDays(7)).toList(), outlined());
        }

        @Test
        @DisplayName("A hidden monthly view chooses no vacation start either")
        void hiddenMonthlyInThePlanner() throws IOException {
            open(CYCLE);
            click(panel.getModeButton(PlanningMode.VACATION_PLANNER));
            LocalDate start = LocalDate.of(2027, 8, 4);
            press(start);
            CalendarPanel monthly = onEdt(panel::getCalendarPanel);
            assertNotEquals(start, onEdt(monthly::getFocusedDate));
            key(onEdt(monthly::getGrid), KeyEvent.VK_ENTER);
            send(onEdt(monthly::getCells).get(12), MouseEvent.MOUSE_PRESSED, MouseEvent.BUTTON1, new Point(3, 3));
            assertEquals(start, onEdt(() -> panel.getPlanner().getState().getDraftStart()));
        }

        @Test
        @DisplayName("Opening a month keeps the reference and shows its row there")
        void openingAMonth() throws IOException {
            open(NO_CYCLE);
            press(JULY_1);
            click(onEdt(() -> annual.getMonthPanels().get(6).getHeadingButton()));
            assertAll(
                    () -> assertEquals(CalendarView.MONTHLY, onEdt(panel::getView)),
                    () -> assertEquals(YearMonth.of(2027, 7), onEdt(panel::getNavigationCursor)),
                    () -> assertEquals(JUNE_27, onEdt(panel.getCalendarPanel()::getSelectedWeekStart)),
                    () -> assertNull(onEdt(panel::getActiveSchedule)));
            onEdt(() -> annual.chooseFocusedDate());
            assertEquals(JUNE_27, selected(), "a hidden view selects nothing");
        }

        @Test
        @DisplayName("Showing a week does not report it, and only a Sunday identifies one")
        void programmatic() {
            AnnualCalendarPanel alone = onEdt(AnnualCalendarPanel::new);
            List<LocalDate> reported = new ArrayList<>();
            onEdt(() -> {
                alone.setWeekSelectionListener(reported::add);
                alone.setWeekSelectable(true);
                alone.setSelectedWeekStart(MARCH_7);
                alone.showYear(Year.of(2027), MARCH_10, null);
                alone.setSelectedWeekStart(JUNE_27);
                alone.setSelectedWeekStart(null);
            });
            assertAll(
                    () -> assertEquals(List.of(), reported),
                    () -> assertThrows(IllegalArgumentException.class, () -> onEdt(() -> alone.setSelectedWeekStart(MARCH_10))));
        }

        @Test
        @DisplayName("The planner still chooses dates; its start and the reference do not change each other")
        void planner() throws IOException {
            open(CYCLE);
            press(MARCH_10);
            click(panel.getModeButton(PlanningMode.VACATION_PLANNER));
            assertAll(
                    () -> assertEquals(List.of(), outlined()),
                    () -> assertFalse(onEdt(() -> legend("Selected week").isVisible())));
            press(LocalDate.of(2027, 8, 4));
            press(LocalDate.of(2027, 8, 8));
            assertAll(
                    () -> assertEquals(LocalDate.of(2027, 8, 4), onEdt(() -> panel.getPlanner().getState().getDraftStart())),
                    () -> assertEquals(List.of(LocalDate.of(2027, 8, 4)), datesWith(CompactDayCell.Highlight::selected)),
                    () -> assertEquals(MARCH_7, selected()));
            click(panel.getModeButton(PlanningMode.WORK_SCHEDULE));
            assertEquals(dates("2027-03-07", "2027-03-13"), outlined());
            press(LocalDate.of(2027, 5, 5));
            assertAll(
                    () -> assertEquals(LocalDate.of(2027, 8, 4), onEdt(() -> panel.getPlanner().getState().getDraftStart())),
                    () -> assertEquals(List.of(), datesWith(CompactDayCell.Highlight::selected)),
                    () -> assertTrue(onEdt(() -> legend("Selected week").isVisible())));
        }

        private JLabel legend(String text) {
            return panel.getLegendEntries().stream().filter(entry -> text.equals(entry.getText())).findFirst().orElseThrow();
        }
    }

    @Nested
    @DisplayName("Applying the week")
    class Applying {

        @Test
        @DisplayName("3x1 from July 1, 2027: nothing changes until Generate, which keeps the year; the next block is July 25")
        void weekly() throws IOException {
            open(CYCLE);
            press(JULY_1);
            assertAll(
                    () -> assertEquals(ACTIVE, onEdt(panel::getActiveSchedule)),
                    () -> assertColors(ACTIVE),
                    () -> assertEquals(ACTIVE, onEdt(panel::exportRequest).orElseThrow().getSchedule().orElseThrow(), "a pending week is not exported"),
                    () -> assertEquals("Press Generate to apply the cycle.", status()),
                    () -> assertEquals(CYCLE, config()));
            click(panel.getGenerateButton());
            assertEquals(ACTIVE, onEdt(panel::exportRequest).orElseThrow().getSchedule().orElseThrow(), "not while it is being saved");
            finish();
            WorkSchedule applied = new WorkSchedule(JUNE_27, 3, 1);
            assertAll(
                    () -> assertEquals(applied, onEdt(panel::getActiveSchedule)),
                    () -> assertColors(applied),
                    () -> assertEquals(applied, onEdt(panel::exportRequest).orElseThrow().getSchedule().orElseThrow()),
                    () -> assertEquals(CalendarView.ANNUAL, onEdt(panel::getView)),
                    () -> assertEquals(YearMonth.of(2027, 1), onEdt(panel::getNavigationCursor)),
                    () -> assertEquals(dates("2027-06-27", "2027-07-03"), outlined()),
                    () -> assertTrue(config().contains("referenceWeekStart=2027-06-27")));
            // Counted by hand: one week on-site, three remote, then on-site again.
            assertAll(
                    () -> assertEquals(WorkMode.ON_SITE, cell(LocalDate.of(2027, 6, 28)).getWorkMode()),
                    () -> assertEquals(WorkMode.ON_SITE, cell(LocalDate.of(2027, 7, 2)).getWorkMode()),
                    () -> assertEquals(WorkMode.REMOTE, cell(LocalDate.of(2027, 7, 5)).getWorkMode()),
                    () -> assertEquals(WorkMode.REMOTE, cell(LocalDate.of(2027, 7, 23)).getWorkMode()),
                    () -> assertEquals(WorkMode.ON_SITE, cell(LocalDate.of(2027, 7, 26)).getWorkMode()));
        }

        @ParameterizedTest(name = "the day first: {0}")
        @CsvSource({"true", "false"})
        @DisplayName("Single day: the clicked date gives the week only, in either order; Wednesdays every 28 days")
        void singleDay(boolean dayFirst) throws IOException {
            open(NO_CYCLE);
            choose(ScheduleType.SINGLE_DAY_EVERY_FOUR_WEEKS);
            Runnable day = () -> onEdt(() -> panel.getOnSiteDayComboBox().setSelectedItem(DayOfWeek.WEDNESDAY));
            Runnable week = () -> press(LocalDate.of(2027, 7, 2));
            (dayFirst ? day : week).run();
            assertFalse(onEdt(panel.getGenerateButton()::isEnabled));
            (dayFirst ? week : day).run();
            assertAll(
                    () -> assertEquals(DayOfWeek.WEDNESDAY, onEdt(panel.getOnSiteDayComboBox()::getSelectedItem)),
                    () -> assertEquals(JUNE_27, selected()));
            generate();
            List<LocalDate> onSite = onEdt(() -> annual.getMonthPanels().stream().flatMap(month -> month.getCells().stream())
                    .filter(cell -> cell.getWorkMode() == WorkMode.ON_SITE).map(CompactDayCell::getDate).toList());
            assertAll(
                    () -> assertTrue(onSite.containsAll(List.of(LocalDate.of(2027, 6, 30), LocalDate.of(2027, 7, 28),
                            LocalDate.of(2027, 8, 25)))),
                    () -> assertEquals(7, onSite.size(), "June 30 to December 15, none before the reference"),
                    () -> assertTrue(onSite.stream().allMatch(date -> date.getDayOfWeek() == DayOfWeek.WEDNESDAY)));
        }

        @Test
        @DisplayName("A week selected during a save stays pending, and the captured one is applied")
        void duringASave() throws IOException {
            open(CYCLE);
            press(MARCH_10);
            click(panel.getGenerateButton());
            press(JULY_1);
            finish();
            assertAll(
                    () -> assertEquals(new WorkSchedule(MARCH_7, 3, 1), onEdt(panel::getActiveSchedule)),
                    () -> assertEquals(JUNE_27, selected()),
                    () -> assertEquals(dates("2027-06-27", "2027-07-03"), outlined()),
                    () -> assertTrue(config().contains("referenceWeekStart=2027-03-07")));
        }

        @Test
        @DisplayName("A failed save keeps the active cycle and the selected week, and can be tried again")
        void failure() throws IOException {
            open(CYCLE);
            press(MARCH_10);
            // A directory in the place of the file makes the save fail.
            Files.move(configFile(), temporaryDirectory.resolve("saved"));
            Files.createDirectories(configFile().resolve("content"));
            generate();
            assertAll(
                    () -> assertEquals(ACTIVE, onEdt(panel::getActiveSchedule)),
                    () -> assertColors(ACTIVE),
                    () -> assertEquals(dates("2027-03-07", "2027-03-13"), outlined()),
                    () -> assertEquals(CalendarView.ANNUAL, onEdt(panel::getView)));
            Files.delete(configFile().resolve("content"));
            Files.delete(configFile());
            Files.move(temporaryDirectory.resolve("saved"), configFile());
            generate();
            assertEquals(new WorkSchedule(MARCH_7, 3, 1), onEdt(panel::getActiveSchedule));
        }

        @Test
        @DisplayName("Restart restores the applied week, not a pending one; Reset leaves nothing in any year")
        void restartAndReset() throws IOException {
            open(CYCLE);
            press(JULY_1);
            restart(ApplicationLanguage.ENGLISH);
            assertEquals(dates("2027-01-17", "2027-01-23"), outlined());
            press(LocalDate.of(2027, 1, 1));
            enter(MARCH_10);
            click(panel.getResetButton());
            finish();
            assertAll(() -> assertEquals(CalendarView.MONTHLY, onEdt(panel::getView)), () -> assertNull(selected()));
            click(panel.getAnnualViewButton());
            for (int year : new int[] {2027, 2028}) {
                goToYear(year);
                assertAll(
                        () -> assertEquals(List.of(), outlined()),
                        () -> assertEquals(List.of(), hovered()),
                        () -> assertColors(null));
            }
        }
    }

    @Nested
    @DisplayName("Work that is not hybrid")
    class NotHybrid {

        @Test
        @DisplayName("Choosing it hides the week and keeps the active colors; a hybrid type brings the week back")
        void pending() throws IOException {
            open(CYCLE);
            press(MARCH_10);
            choose(ScheduleType.FULLY_REMOTE);
            assertAll(
                    () -> assertEquals(List.of(), outlined()),
                    () -> assertColors(ACTIVE),
                    () -> assertFalse(onEdt(annual::isWeekSelectable)));
            choose(ScheduleType.WEEKLY);
            assertAll(
                    () -> assertEquals(dates("2027-03-07", "2027-03-13"), outlined()),
                    () -> assertTrue(onEdt(annual::isWeekSelectable)));
        }

        @Test
        @DisplayName("Going back to a cycle: its week is chosen in Annual, neutral until Generate, with or without a kept cycle")
        void backToHybrid() throws IOException {
            for (boolean kept : new boolean[] {false, true}) {
                open(REMOTE + (kept ? LAST_HYBRID : ""));
                assertTrue(onEdt(() -> panel.getModeButton(PlanningMode.VACATION_PLANNER).isSelected()));
                choose(ScheduleType.WEEKLY);
                assertAll(
                        () -> assertTrue(onEdt(() -> panel.getModeButton(PlanningMode.WORK_SCHEDULE).isSelected())),
                        () -> assertEquals(CalendarView.ANNUAL, onEdt(panel::getView)),
                        () -> assertEquals(kept ? dates("2027-01-17", "2027-01-23") : List.of(), outlined()));
                press(JULY_1);
                assertAll(
                        () -> assertEquals(dates("2027-06-27", "2027-07-03"), outlined()),
                        () -> assertColors(null),
                        () -> assertEquals(Optional.empty(), onEdt(panel::exportRequest)),
                        () -> assertEquals(ScheduleType.FULLY_REMOTE, onEdt(panel::getActiveSchedule).getType()));
                generate();
                WorkSchedule expected = new WorkSchedule(JUNE_27, kept ? 2 : 3, 1);
                assertAll(
                        () -> assertEquals(expected, onEdt(panel::getActiveSchedule)),
                        () -> assertColors(expected));
            }
        }
    }

    @Nested
    @DisplayName("Presentation")
    class Presentation {

        @ParameterizedTest(name = "{0}")
        @EnumSource(ApplicationTheme.class)
        @DisplayName("The outline goes around both parts of a week; today, holiday and vacation marks and sizes stay")
        void outline(ApplicationTheme theme) throws IOException {
            clock = Clock.fixed(Instant.parse("2027-01-13T12:00:00Z"), ZoneOffset.UTC);
            open(CYCLE + "holiday.2027-01-15=Sample\nvacation.start=2027-01-11\nvacation.days=4\n");
            if (theme != ApplicationTheme.LIGHT) {
                FlatLafExtension.changeTheme(theme, panel, panel::refreshTheme);
                layOut(698);
            }
            LocalDate today = LocalDate.of(2027, 1, 13);
            CompactDayCell todayCell = cell(today);
            Dimension size = onEdt(() -> todayCell.getSize());
            Color outline = onEdt(() -> CalendarStyle.color(CalendarStyle.WEEK_SELECTION_OUTLINE));
            Color todayColor = onEdt(() -> CalendarStyle.color(CalendarStyle.TODAY_OUTLINE));
            press(MARCH_10);
            BufferedImage before = paint(0);
            int todayBefore = count(before, cell(today), todayColor);
            press(today);
            BufferedImage after = paint(0);
            assertAll(
                    () -> assertEquals(0, count(before, monthCells(0), outline)),
                    () -> assertTrue(count(after, monthCells(0), outline) > 60),
                    () -> assertTrue(todayBefore > 20),
                    () -> assertEquals(todayBefore, count(after, cell(today), todayColor), "today keeps its outline"),
                    () -> assertEquals(size, onEdt(() -> todayCell.getSize())));
            for (LocalDate date : dates("2027-01-13", "2027-01-16")) {
                Rectangle inside = inside(cell(date));
                assertEquals(pixels(before, inside), pixels(after, inside), () -> date + " keeps its marks and color");
            }
            press(JULY_1);
            assertAll(
                    () -> assertEquals(0, count(paint(0), monthCells(0), outline), "nothing is left of the previous week"),
                    () -> assertTrue(count(paint(5), monthCells(5), outline) > 50),
                    () -> assertTrue(count(paint(6), monthCells(6), outline) > 50));
        }

        private JComponent monthCells(int month) {
            return onEdt(() -> annual.getMonthPanels().get(month).getCellsPanel());
        }

        private BufferedImage paint(int month) {
            JComponent cells = monthCells(month);
            return onEdt(() -> {
                BufferedImage image = new BufferedImage(cells.getWidth(), cells.getHeight(), BufferedImage.TYPE_INT_RGB);
                Graphics2D graphics = image.createGraphics();
                cells.paint(graphics);
                graphics.dispose();
                return image;
            });
        }

        /** What an outline of two pixels, the first of them in the gap, leaves of a cell. */
        private Rectangle inside(JComponent cell) {
            Rectangle bounds = onEdt(() -> cell.getBounds());
            bounds.grow(-3, -2);
            return bounds;
        }

        private int count(BufferedImage image, JComponent component, Color color) {
            Rectangle area = component instanceof CompactDayCell ? onEdt(() -> component.getBounds())
                    : new Rectangle(image.getWidth(), image.getHeight());
            return (int) pixels(image, area).stream().filter(pixel -> pixel == (color.getRGB() & 0xFFFFFF)).count();
        }

        private List<Integer> pixels(BufferedImage image, Rectangle area) {
            List<Integer> pixels = new ArrayList<>();
            for (int y = area.y; y < area.y + area.height; y++) {
                for (int x = area.x; x < area.x + area.width; x++) {
                    pixels.add(image.getRGB(x, y) & 0xFFFFFF);
                }
            }
            return pixels;
        }

        @ParameterizedTest(name = "{0}")
        @EnumSource(ApplicationLanguage.class)
        @DisplayName("At the initial and minimum sizes, with the legend entry and the guidance, no text is cut")
        void layout(ApplicationLanguage language) throws IOException {
            open(NO_CYCLE + "holiday.2027-01-15=\nvacation.start=2027-01-11\nvacation.days=4\n", language);
            for (ScheduleType type : List.of(ScheduleType.WEEKLY, ScheduleType.SINGLE_DAY_EVERY_FOUR_WEEKS)) {
                choose(type);
                for (int height : new int[] {698, 523}) {
                    layOut(height);
                    List<String> cut = new ArrayList<>();
                    onEdt(() -> collectCut(panel, cut));
                    assertEquals(List.of(), cut, type + " " + height);
                }
            }
        }

        @Test
        @DisplayName("Guidance and tooltips are about the calendar shown, the same for both views")
        void guidance() throws IOException {
            open(NO_CYCLE, ApplicationLanguage.SPANISH);
            String tooltip = onEdt(() -> panel.getGenerateButton().getToolTipText());
            assertEquals("Selecciona la primera semana presencial en el calendario.", status());
            click(panel.getMonthlyViewButton());
            assertAll(
                    () -> assertEquals(tooltip, onEdt(() -> panel.getGenerateButton().getToolTipText())),
                    () -> assertEquals("", status()));
        }
    }

    private static void collectCut(Container root, List<String> cut) {
        for (Component child : root.getComponents()) {
            if (!child.isVisible()) {
                continue;
            }
            String text = child instanceof JLabel label ? label.getText()
                    : child instanceof AbstractButton button ? button.getText() : null;
            if (text != null && !text.isEmpty() && child.getWidth() > 0
                    && (child.getWidth() < child.getPreferredSize().width
                    || child.getHeight() < child.getPreferredSize().height)) {
                cut.add(text + ": " + child.getSize() + " < " + child.getPreferredSize());
            }
            if (child instanceof Container container) {
                collectCut(container, cut);
            }
        }
    }

    private static void invalidateTree(Component component) {
        component.invalidate();
        if (component instanceof Container container) {
            Stream.of(container.getComponents()).forEach(AnnualWeekSelectionTest::invalidateTree);
        }
    }

    private static void layOutTree(Container container) {
        container.doLayout();
        for (Component child : container.getComponents()) {
            if (child instanceof Container nested) {
                layOutTree(nested);
            }
        }
    }
}
