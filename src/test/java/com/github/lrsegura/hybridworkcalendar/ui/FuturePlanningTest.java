package com.github.lrsegura.hybridworkcalendar.ui;

import static com.github.lrsegura.hybridworkcalendar.ui.SwingTestSupport.onEdt;
import static com.github.lrsegura.hybridworkcalendar.ui.SwingTestSupport.waitOnEdtUntil;
import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.event.ActionEvent;
import java.awt.event.KeyEvent;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.Month;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import javax.swing.AbstractButton;
import javax.swing.Icon;
import javax.swing.JComponent;
import javax.swing.KeyStroke;
import javax.swing.UIManager;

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
import com.github.lrsegura.hybridworkcalendar.domain.CalendarOverlay.DayStatus;
import com.github.lrsegura.hybridworkcalendar.domain.ScheduleType;
import com.github.lrsegura.hybridworkcalendar.domain.VacationObjective;
import com.github.lrsegura.hybridworkcalendar.domain.VacationRequest;
import com.github.lrsegura.hybridworkcalendar.domain.WorkMode;
import com.github.lrsegura.hybridworkcalendar.domain.WorkSchedule;
import com.github.lrsegura.hybridworkcalendar.export.CalendarExportRequest;
import com.github.lrsegura.hybridworkcalendar.export.EventCategory;
import com.github.lrsegura.hybridworkcalendar.export.ExportScope;
import com.github.lrsegura.hybridworkcalendar.i18n.ApplicationLanguage;
import com.github.lrsegura.hybridworkcalendar.i18n.Messages;
import com.github.lrsegura.hybridworkcalendar.ui.VacationSummaryPanel.Metric;

/**
 * Planning from the current date on (RF-25) in the window: what can be selected, shown and applied,
 * saved cycles and vacations that began before, and a day that ends while the window is open. The
 * clock is moved by the tests; June 15, 2027 is a Tuesday.
 */
@ExtendWith(FlatLafExtension.class)
class FuturePlanningTest {

    private static final String REST = "theme=LIGHT\nlanguage=ENGLISH\n";
    private static final String NO_CYCLE =
            "schemaVersion=3\nscheduleType=WEEKLY\nremoteWeeks=3\nonSiteWeeks=1\nreferenceWeekStart=\n" + REST;
    /** On-site from July 5 to 9. */
    private static final String JULY_4 = NO_CYCLE.replace("Start=", "Start=2027-07-04");
    private static final String REMOTE = "schemaVersion=3\nscheduleType=FULLY_REMOTE\n" + REST;
    private static final LocalDate JUNE_13 = LocalDate.of(2027, 6, 13);

    @TempDir
    Path temporaryDirectory;

    private final MutableClock clock = new MutableClock("2027-06-15T12:00", ZoneId.of("Europe/Madrid"));
    private final ManualExecutor executor = new ManualExecutor();
    private final ScriptedPlannerDialogs dialogs = new ScriptedPlannerDialogs();
    private MainPanel panel;
    private CalendarPanel monthly;
    private AnnualCalendarPanel annual;
    private VacationPlanner planner;

    private Path configFile() {
        return temporaryDirectory.resolve("config.properties");
    }

    private String config() throws IOException {
        return Files.readString(configFile(), StandardCharsets.ISO_8859_1);
    }

    private void open(String content) throws IOException {
        Files.writeString(configFile(), content, StandardCharsets.ISO_8859_1);
        ApplicationConfigStore store = new ApplicationConfigStore(configFile());
        ConfigLoadResult loaded = store.load();
        panel = onEdt(() -> new MainPanel(clock, store, loaded, executor, Messages.of(ApplicationLanguage.ENGLISH)));
        monthly = panel.getCalendarPanel();
        annual = panel.getAnnualCalendarPanel();
        planner = panel.getPlanner();
        planner.setDialogs(dialogs);
        layOut();
    }

    private void openPlanner(String content) throws IOException {
        open(content);
        show(PlanningMode.VACATION_PLANNER);
    }

    private void layOut() {
        onEdt(() -> LayoutChecks.show(panel, new Dimension(1100, 760)));
    }

    private void show(PlanningMode mode) {
        click(panel.getModeButton(mode));
    }

    private static void click(AbstractButton button) {
        onEdt(() -> button.doClick(0));
    }

    private void finish() {
        executor.runAll();
        waitOnEdtUntil(() -> !panel.isBusy() && !planner.isBusy(), "the file operation finishes");
    }

    private void generate() {
        click(panel.getGenerateButton());
        finish();
    }

    /** The cell of a date in the view shown. */
    private JComponent cell(LocalDate date) {
        return onEdt(() -> panel.getView() == CalendarView.ANNUAL
                ? annual.getMonthPanels().get(date.getMonthValue() - 1).cellOf(date)
                : monthly.getCells().stream().filter(cell -> cell.getDate().equals(date)).findFirst().orElseThrow());
    }

    private Rectangle boundsOf(LocalDate date) {
        JComponent cell = cell(date);
        return onEdt(() -> cell.getBounds());
    }

    private static void send(JComponent target, int id, int button) {
        onEdt(() -> target.dispatchEvent(new MouseEvent(target, id, 0, 0, 3, 3, 1, false, button)));
    }

    private void press(LocalDate date) {
        send(cell(date), MouseEvent.MOUSE_PRESSED, MouseEvent.BUTTON1);
    }

    private void enter(LocalDate date) {
        send(cell(date), MouseEvent.MOUSE_ENTERED, MouseEvent.NOBUTTON);
    }

    private void key(int keyCode) {
        JComponent grid = onEdt(() -> panel.getView() == CalendarView.ANNUAL ? annual.getMonthGrid() : monthly.getGrid());
        onEdt(() -> grid.getActionMap().get(grid.getInputMap(JComponent.WHEN_FOCUSED).get(KeyStroke.getKeyStroke(keyCode, 0)))
                .actionPerformed(new ActionEvent(grid, 0, "")));
    }

    private void showView(CalendarView view) {
        click(view == CalendarView.ANNUAL ? panel.getAnnualViewButton() : panel.getMonthlyViewButton());
        layOut();
    }

    private String status() {
        return onEdt(panel::getStatusText).strip();
    }

    private LocalDate selected() {
        return onEdt(panel::getSelectedWeekStart);
    }

    private YearMonth cursor() {
        return onEdt(panel::getNavigationCursor);
    }

    private String value(Metric metric) {
        return onEdt(() -> planner.getSummary().getValue(metric));
    }

    private WorkMode modeOf(LocalDate date) {
        JComponent cell = cell(date);
        return onEdt(() -> cell instanceof CompactDayCell compact ? compact.getWorkMode() : ((DayCell) cell).getWorkMode());
    }

    private DayStatus statusOf(LocalDate date) {
        return onEdt(() -> monthly.getCells().stream().filter(cell -> cell.getDate().equals(date)).findFirst().orElseThrow()
                .getStatus());
    }

    // ---- Weeks -----------------------------------------------------------------------------

    @Nested
    @DisplayName("F02 and F03: the reference of a new cycle")
    class Reference {

        @ParameterizedTest(name = "{0}")
        @EnumSource(CalendarView.class)
        @DisplayName("Past dates select nothing and say why; today selects its week, from its true Sunday")
        void currentWeek(CalendarView view) throws IOException {
            open(NO_CYCLE);
            showView(view);
            for (LocalDate past : List.of(LocalDate.of(2027, 6, 9), JUNE_13, LocalDate.of(2027, 6, 14))) {
                enter(past);
                assertNull(onEdt(monthly::getHoveredWeekStart));
                press(past);
                assertAll(past.toString(),
                        () -> assertNull(selected()),
                        () -> assertEquals("Choose the current week with remaining workdays or a future week.", status()));
            }
            press(LocalDate.of(2027, 6, 15));
            assertAll(
                    () -> assertEquals(JUNE_13, selected()),
                    () -> assertEquals("Jun 13 – Jun 19, 2027", onEdt(panel::getSelectedWeekText)),
                    () -> assertEquals("Press Generate to apply the cycle.", status()),
                    () -> assertTrue(onEdt(panel.getGenerateButton()::isEnabled)));
            press(LocalDate.of(2027, 6, 14));
            assertEquals(JUNE_13, selected(), "a refused date leaves the selection");
            generate();
            assertAll(
                    () -> assertEquals(new WorkSchedule(JUNE_13, 3, 1), onEdt(panel::getActiveSchedule)),
                    () -> assertNull(modeOf(LocalDate.of(2027, 6, 14))),
                    () -> assertEquals(WorkMode.ON_SITE, modeOf(LocalDate.of(2027, 6, 15))),
                    () -> assertEquals(WorkMode.REMOTE, modeOf(LocalDate.of(2027, 6, 21))),
                    () -> assertTrue(config().contains("referenceWeekStart=2027-06-13")));
        }

        @ParameterizedTest(name = "{0}")
        @EnumSource(CalendarView.class)
        @DisplayName("On a Saturday the week is over, today included; the next one is the first")
        void saturday(CalendarView view) throws IOException {
            clock.set("2027-06-19T12:00");
            open(NO_CYCLE);
            showView(view);
            press(LocalDate.of(2027, 6, 19));
            assertNull(selected());
            press(LocalDate.of(2027, 6, 20));
            assertEquals(LocalDate.of(2027, 6, 20), selected());
        }

        @Test
        @DisplayName("On January 1 the week of December 27 is selected from its January dates, in a year that cannot be opened")
        void acrossYears() throws IOException {
            clock.set("2027-01-01T12:00");
            open(NO_CYCLE);
            press(LocalDate.of(2026, 12, 30));
            assertNull(selected());
            showView(CalendarView.ANNUAL);
            press(LocalDate.of(2027, 1, 1));
            assertAll(
                    () -> assertEquals(LocalDate.of(2026, 12, 27), selected()),
                    () -> assertFalse(onEdt(panel.getPreviousMonthButton()::isEnabled)));
        }

        @Test
        @DisplayName("The keyboard starts on the first week or date that can be selected and does not go before it")
        void keyboard() throws IOException {
            open(NO_CYCLE);
            assertEquals(JUNE_13, onEdt(monthly::getFocusedWeekStart));
            key(KeyEvent.VK_UP);
            assertEquals(JUNE_13, onEdt(monthly::getFocusedWeekStart));
            key(KeyEvent.VK_ENTER);
            assertEquals(JUNE_13, selected());
            showView(CalendarView.ANNUAL);
            LocalDate today = LocalDate.of(2027, 6, 15);
            assertEquals(today, onEdt(annual::getFocusedDate), "the first date of the selected week that selects it");
            key(KeyEvent.VK_LEFT);
            key(KeyEvent.VK_UP);
            assertEquals(today, onEdt(annual::getFocusedDate));
            key(KeyEvent.VK_DOWN);
            key(KeyEvent.VK_SPACE);
            assertEquals(LocalDate.of(2027, 6, 20), selected());
        }

        @Test
        @DisplayName("The highlight of a week that is partly over covers only the dates left")
        void partialHighlight() throws IOException {
            open(NO_CYCLE);
            press(LocalDate.of(2027, 6, 16));
            Rectangle row = onEdt(() -> monthly.rowBounds(JUNE_13));
            // The outline goes through the middle of the gaps between dates.
            Rectangle first = boundsOf(LocalDate.of(2027, 6, 15));
            int halfGap = (boundsOf(LocalDate.of(2027, 6, 16)).x - first.x - first.width) / 2;
            Rectangle left = first.union(boundsOf(LocalDate.of(2027, 6, 19)));
            left.grow(halfGap, halfGap);
            assertAll(
                    () -> assertEquals(left, row),
                    () -> assertNull(onEdt(() -> monthly.rowBounds(LocalDate.of(2027, 6, 6)))));
            showView(CalendarView.ANNUAL);
            assertEquals(LocalDate.of(2027, 6, 15).datesUntil(LocalDate.of(2027, 6, 20)).toList(), onEdt(() -> annualCells()
                    .filter(cell -> cell.getHighlight().inSelectedWeek()).map(CompactDayCell::getDate).toList()));
        }

        @ParameterizedTest(name = "the day first: {0}")
        @CsvSource({"true", "false"})
        @DisplayName("Single day: Monday of this week is over, so Generate waits for another day or week, chosen in either order")
        void singleDay(boolean dayFirst) throws IOException {
            open(NO_CYCLE);
            onEdt(() -> panel.getScheduleTypeComboBox().setSelectedItem(ScheduleType.SINGLE_DAY_EVERY_FOUR_WEEKS));
            Runnable day = () -> onEdt(() -> panel.getOnSiteDayComboBox().setSelectedItem(DayOfWeek.MONDAY));
            Runnable week = () -> press(LocalDate.of(2027, 6, 16));
            (dayFirst ? day : week).run();
            (dayFirst ? week : day).run();
            String problem = "The selected on-site day has already passed. Choose another day or a later week.";
            assertAll(
                    () -> assertEquals(problem, status()),
                    () -> assertFalse(onEdt(panel.getGenerateButton()::isEnabled)),
                    () -> assertEquals(problem, onEdt(() -> panel.getGenerateButton().getToolTipText())),
                    () -> assertEquals(DayOfWeek.MONDAY, onEdt(panel.getOnSiteDayComboBox()::getSelectedItem), "not changed"),
                    () -> assertEquals(JUNE_13, selected(), "not moved"));
            onEdt(() -> panel.getOnSiteDayComboBox().setSelectedItem(DayOfWeek.WEDNESDAY));
            assertTrue(onEdt(panel.getGenerateButton()::isEnabled));
            generate();
            assertAll(
                    () -> assertEquals(WorkMode.ON_SITE, modeOf(LocalDate.of(2027, 6, 16))),
                    () -> assertEquals(WorkMode.REMOTE, modeOf(LocalDate.of(2027, 6, 23))));
            click(panel.getNextMonthButton());
            assertEquals(WorkMode.ON_SITE, modeOf(LocalDate.of(2027, 7, 14)), "28 days later");
        }
    }

    private Stream<CompactDayCell> annualCells() {
        return annual.getMonthPanels().stream().flatMap(month -> month.getCells().stream()).filter(cell -> !cell.isPlaceholder());
    }

    // ---- Periods ---------------------------------------------------------------------------

    @Nested
    @DisplayName("F04: periods")
    class Periods {

        @Test
        @DisplayName("Nothing goes before the current month or year; going back to the current year skips the months over")
        void bounds() throws IOException {
            open(JULY_4);
            assertAll(
                    () -> assertFalse(onEdt(panel.getPreviousMonthButton()::isEnabled)),
                    () -> assertEquals("The current month is the first one that can be shown",
                            onEdt(() -> panel.getPreviousMonthButton().getToolTipText())));
            for (int month = 0; month < 9; month++) {
                click(panel.getNextMonthButton());
            }
            assertEquals(YearMonth.of(2028, 3), cursor());
            assertTrue(onEdt(panel.getPreviousMonthButton()::isEnabled));
            showView(CalendarView.ANNUAL);
            click(panel.getPreviousMonthButton());
            assertAll(
                    () -> assertEquals(YearMonth.of(2027, 6), cursor(), "March 2027 is over"),
                    () -> assertEquals("2027", onEdt(panel::getMonthText)),
                    () -> assertFalse(onEdt(panel.getPreviousMonthButton()::isEnabled)),
                    () -> assertEquals("The current year is the first one that can be shown",
                            onEdt(() -> panel.getPreviousMonthButton().getToolTipText())));
            showView(CalendarView.MONTHLY);
            assertEquals("June 2027", onEdt(panel::getMonthText));
        }

        @Test
        @DisplayName("The arrow of the direction that is not available is painted as disabled")
        void disabledArrow() throws IOException {
            open(NO_CYCLE);
            onEdt(() -> {
                Color disabled = UIManager.getColor("Button.disabledText");
                assertEquals(Set.of(disabled), arrowColors(panel.getPreviousMonthButton()));
                assertFalse(arrowColors(panel.getNextMonthButton()).contains(disabled));
            });
        }

        /** The opaque colors the icon of a button paints. */
        private static Set<Color> arrowColors(AbstractButton button) {
            Icon icon = button.getIcon();
            BufferedImage image = new BufferedImage(icon.getIconWidth() * 8, icon.getIconHeight() * 8, BufferedImage.TYPE_INT_ARGB);
            Graphics2D graphics = image.createGraphics();
            graphics.scale(8, 8);
            icon.paintIcon(button, graphics, 0, 0);
            graphics.dispose();
            return Arrays.stream(image.getRGB(0, 0, image.getWidth(), image.getHeight(), null, 0, image.getWidth()))
                    .filter(rgb -> rgb >>> 24 == 255).mapToObj(Color::new).collect(Collectors.toSet());
        }

        @Test
        @DisplayName("The months of the current year that are over can be read but not opened")
        void elapsedMonths() throws IOException {
            open(JULY_4);
            showView(CalendarView.ANNUAL);
            for (Month month : Month.values()) {
                AbstractButton heading = onEdt(() -> annual.getMonthPanels().get(month.ordinal()).getHeadingButton());
                boolean open = month.compareTo(Month.JUNE) >= 0;
                assertAll(month.toString(),
                        () -> assertEquals(open, onEdt(heading::isEnabled)),
                        () -> assertEquals(open, onEdt(heading::getIcon) != null, "the chevron says that it opens"),
                        () -> assertTrue(onEdt(heading::getText).equalsIgnoreCase(month.toString())));
            }
            AbstractButton march = onEdt(() -> annual.getMonthPanels().get(2).getHeadingButton());
            assertEquals("March 2027 is over and cannot be opened", onEdt(() -> march.getToolTipText()));
            click(march);
            assertEquals(CalendarView.ANNUAL, onEdt(panel::getView));
            assertEquals(365, onEdt(() -> annualCells().count()), "every date of the year stays");
            click(onEdt(() -> annual.getMonthPanels().get(5).getHeadingButton()));
            assertAll(() -> assertEquals(CalendarView.MONTHLY, onEdt(panel::getView)), () -> assertEquals(YearMonth.of(2027, 6), cursor()));
        }
    }

    // ---- What dates show -------------------------------------------------------------------

    @Test
    @DisplayName("F05, F06: both views show nothing on past dates and nothing of the cycle before its reference, in words too")
    void dates() throws IOException {
        open(JULY_4 + "holiday.2027-06-10=Over\nholiday.2027-06-24=Sample\n");
        for (CalendarView view : CalendarView.values()) {
            showView(view);
            JComponent past = cell(LocalDate.of(2027, 6, 10));
            JComponent today = cell(LocalDate.of(2027, 6, 15));
            JComponent holiday = cell(LocalDate.of(2027, 6, 24));
            assertAll(view.toString(),
                    () -> assertEquals("Thursday, June 10, 2027 — Past date, unavailable for planning", onEdt(() -> past.getToolTipText())),
                    () -> assertEquals(CalendarStyle.color(CalendarStyle.PAST_DAY_BACKGROUND), onEdt(past::getBackground)),
                    () -> assertEquals("Tuesday, June 15, 2027 — Work cycle has not started (Today)", onEdt(() -> today.getToolTipText())),
                    () -> assertEquals(CalendarStyle.color(CalendarStyle.WORKING_DAY_BACKGROUND), onEdt(today::getBackground)),
                    () -> assertTrue(onEdt(() -> holiday.getToolTipText()).contains("Public holiday: Sample")),
                    () -> assertNull(modeOf(LocalDate.of(2027, 6, 24))));
        }
        assertEquals(LocalDate.of(2027, 7, 5), onEdt(() -> annualCells().filter(cell -> cell.getWorkMode() != null)
                .map(CompactDayCell::getDate).min(LocalDate::compareTo).orElseThrow()));
        assertEquals(DayStatus.NONE, statusOf(LocalDate.of(2027, 6, 10)));
    }

    // ---- Saved cycles ----------------------------------------------------------------------

    @Nested
    @DisplayName("F07: saved cycles")
    class SavedCycles {

        @Test
        @DisplayName("An old cycle is restored with its phase and can be applied again, but not changed with its old reference")
        void oldReference() throws IOException {
            String old = JULY_4.replace("2027-07-04", "2025-01-05");
            open(old);
            WorkSchedule saved = new WorkSchedule(LocalDate.of(2025, 1, 5), 3, 1);
            assertAll(
                    () -> assertEquals(saved, onEdt(panel::getActiveSchedule)),
                    () -> assertEquals(old, config()),
                    () -> assertEquals(saved.getWorkMode(LocalDate.of(2027, 6, 16)), modeOf(LocalDate.of(2027, 6, 16))),
                    () -> assertTrue(onEdt(panel.getGenerateButton()::isEnabled), "unchanged, it is not a new cycle"));
            generate();
            assertEquals(saved, onEdt(panel::getActiveSchedule));

            onEdt(() -> panel.getRemoteWeeksSpinner().setValue(2));
            assertAll(
                    () -> assertFalse(onEdt(panel.getGenerateButton()::isEnabled)),
                    () -> assertTrue(status().startsWith("The selected week is over."), status()),
                    () -> assertEquals("Jan 5 – Jan 11, 2025", onEdt(panel::getSelectedWeekText), "still shown"));
            onEdt(() -> panel.getRemoteWeeksSpinner().setValue(3));
            assertTrue(onEdt(panel.getGenerateButton()::isEnabled));
            onEdt(() -> panel.getRemoteWeeksSpinner().setValue(2));
            press(LocalDate.of(2027, 6, 23));
            generate();
            assertEquals(new WorkSchedule(LocalDate.of(2027, 6, 20), 2, 1), onEdt(panel::getActiveSchedule));
        }

        @Test
        @DisplayName("The last hybrid cycle can be applied again although its reference is past, and only unchanged")
        void lastHybrid() throws IOException {
            open(REMOTE + "lastHybrid.scheduleType=WEEKLY\nlastHybrid.remoteWeeks=2\nlastHybrid.onSiteWeeks=1\n"
                    + "lastHybrid.referenceWeekStart=2026-11-01\n");
            onEdt(() -> panel.getScheduleTypeComboBox().setSelectedItem(ScheduleType.WEEKLY));
            assertTrue(onEdt(panel.getGenerateButton()::isEnabled));
            onEdt(() -> panel.getOnSiteWeeksSpinner().setValue(2));
            assertFalse(onEdt(panel.getGenerateButton()::isEnabled));
            onEdt(() -> panel.getOnSiteWeeksSpinner().setValue(1));
            generate();
            assertEquals(new WorkSchedule(LocalDate.of(2026, 11, 1), 2, 1), onEdt(panel::getActiveSchedule));
        }

        @Test
        @DisplayName("A cycle that starts later takes the work modes of the days before it away, once it is saved")
        void laterCycle() throws IOException {
            open(JULY_4.replace("2027-07-04", "2027-06-06"));
            LocalDate june23 = LocalDate.of(2027, 6, 23);
            press(LocalDate.of(2027, 6, 30));
            click(panel.getGenerateButton());
            assertEquals(WorkMode.REMOTE, modeOf(june23), "not before it is saved");
            Files.delete(configFile());
            Files.createDirectories(configFile().resolve("inside"));
            finish();
            assertEquals(WorkMode.REMOTE, modeOf(june23), "nor if it cannot be saved");
            Files.delete(configFile().resolve("inside"));
            Files.delete(configFile());
            generate();
            assertAll(() -> assertNull(modeOf(june23)), () -> assertEquals(WorkMode.ON_SITE, modeOf(LocalDate.of(2027, 6, 28))));
        }
    }

    // ---- Vacations -------------------------------------------------------------------------

    @Nested
    @DisplayName("F08 to F10: vacations")
    class Vacations {

        /** Ten days from Monday June 7 to Friday the 18th. */
        private static final String ONGOING = "vacation.start=2027-06-07\nvacation.days=10\n";

        @ParameterizedTest(name = "{0}")
        @EnumSource(CalendarView.class)
        @DisplayName("A past date is refused with a reason and leaves the start chosen before; today is accepted")
        void starts(CalendarView view) throws IOException {
            openPlanner(NO_CYCLE);
            showView(view);
            press(LocalDate.of(2027, 6, 15));
            assertEquals("Tue, Jun 15, 2027", value(Metric.START));
            enter(LocalDate.of(2027, 6, 14));
            assertNull(onEdt(monthly::getHoveredDate));
            press(LocalDate.of(2027, 6, 14));
            assertAll(
                    () -> assertEquals("A vacation cannot start before today.", status()),
                    () -> assertEquals(LocalDate.of(2027, 6, 15), onEdt(() -> planner.getState().getDraftStart())),
                    () -> assertEquals(LocalDate.of(2027, 6, 15), onEdt(monthly::getFocusedDate)));
            key(KeyEvent.VK_LEFT);
            key(KeyEvent.VK_ENTER);
            assertEquals(LocalDate.of(2027, 6, 15), onEdt(() -> planner.getState().getDraftStart()));
        }

        @Test
        @DisplayName("A saved vacation that goes on keeps its dates, shows only what is left, and cannot be saved changed")
        void ongoing() throws IOException {
            String content = JULY_4 + ONGOING;
            openPlanner(content);
            assertAll(
                    () -> assertEquals("Vacation in progress", onEdt(planner.getSummary()::getStateText)),
                    () -> assertEquals("Mon, Jun 7, 2027", value(Metric.START)),
                    () -> assertEquals("Fri, Jun 18, 2027", value(Metric.END)),
                    () -> assertEquals("Mon, Jun 21, 2027", value(Metric.RETURN)),
                    () -> assertEquals("10", value(Metric.USED)),
                    () -> assertEquals("Unavailable", value(Metric.ON_SITE)),
                    () -> assertEquals(DayStatus.NONE, statusOf(LocalDate.of(2027, 6, 14))),
                    () -> assertTrue(statusOf(LocalDate.of(2027, 6, 15)).vacation() != DayStatus.NONE.vacation()),
                    () -> assertEquals(content, config()));
            onEdt(() -> planner.getDaysSpinner().setValue(12));
            assertAll(
                    () -> assertFalse(onEdt(planner.getSaveButton()::isEnabled)),
                    () -> assertTrue(onEdt(planner.getSummary()::getMessageText).contains("has already passed"),
                            onEdt(planner.getSummary()::getMessageText)));
            onEdt(() -> planner.getDaysSpinner().setValue(10));
            assertEquals("Vacation in progress", onEdt(planner.getSummary()::getStateText));
        }

        @Test
        @DisplayName("A completed vacation is told apart, marks and exports nothing, and stays until it is deleted")
        void completed() throws IOException {
            clock.set("2027-06-21T08:00");
            openPlanner(NO_CYCLE + ONGOING);
            assertAll(
                    () -> assertEquals("Saved vacation completed", onEdt(planner.getSummary()::getStateText)),
                    () -> assertEquals("Fri, Jun 18, 2027", value(Metric.END)),
                    () -> assertTrue(onEdt(() -> monthly.getCells().stream().allMatch(cell -> cell.getStatus().equals(DayStatus.NONE)))),
                    () -> assertEquals(Optional.empty(), onEdt(panel::exportRequest)),
                    () -> assertEquals(Optional.empty(), onEdt(panel::exportSnapshot)),
                    () -> assertTrue(config().contains(ONGOING)));
            dialogs.confirm = true;
            click(planner.getDeleteItem());
            finish();
            assertFalse(config().contains("vacation."));
        }

        @Test
        @DisplayName("Before the cycle a vacation has every measure but the work modes, and the tooltip says why")
        void uncovered() throws IOException {
            openPlanner(JULY_4);
            onEdt(() -> planner.getDaysSpinner().setValue(10));
            press(LocalDate.of(2027, 6, 21));
            assertAll(
                    () -> assertEquals("Fri, Jul 2, 2027", value(Metric.END)),
                    () -> assertEquals("Unavailable", value(Metric.ON_SITE)),
                    () -> assertEquals("Unavailable", value(Metric.REMOTE)));
            onEdt(() -> planner.chooseDate(LocalDate.of(2027, 7, 5)));
            assertAll(
                    () -> assertEquals("5", value(Metric.ON_SITE)),
                    () -> assertEquals("5", value(Metric.REMOTE)));
        }

        @Test
        @DisplayName("The search starts today, and one whose range is past by the time it is used is refused")
        void search() throws IOException {
            openPlanner(JULY_4);
            onEdt(() -> planner.getDaysSpinner().setValue(5));
            dialogs.search = shown -> {
                assertEquals(LocalDate.of(2027, 6, 15), shown.first());
                assertEquals(LocalDate.of(2027, 6, 30), shown.last());
                VacationSearchPanel[] search = new VacationSearchPanel[1];
                VacationRequest[] used = new VacationRequest[1];
                search[0] = new VacationSearchPanel(Messages.english(), shown.days(), shown.first(), shown.last(), shown.inputs(),
                        request -> used[0] = request, () -> { });
                search[0].getSearchButton().doClick(0);
                assertTrue(search[0].getMessageText().startsWith("No start of the range has all its vacation days within the work cycle."),
                        search[0].getMessageText());
                search[0].getObjectiveComboBox().setSelectedItem(VacationObjective.CONTINUOUS_DAYS_OFF);
                search[0].getSearchButton().doClick(0);
                assertTrue(search[0].getResults().stream().noneMatch(result -> result.start().isBefore(shown.first())));
                clock.set("2027-06-16T00:01");
                search[0].getUseButton().doClick(0);
                assertNull(used[0]);
                assertEquals("The search range cannot start before today.", search[0].getMessageText());
                // As if the day had changed after the dialog accepted it.
                return Optional.of(new VacationRequest(LocalDate.of(2027, 6, 15), 5));
            };
            click(planner.getFindButton());
            assertAll(
                    () -> assertNull(onEdt(() -> planner.getState().getDraftStart())),
                    () -> assertEquals("A vacation cannot start before today.", status()));
        }
    }

    // ---- F11 -------------------------------------------------------------------------------

    @Nested
    @DisplayName("F11: the day ends while the window is open")
    class DateChange {

        private void changeTo(String dateTime) {
            clock.set(dateTime);
            onEdt(panel::refreshDate);
        }

        @Test
        @DisplayName("Midnight moves today and the first month; the cycle, its reference and the file stay")
        void midnight() throws IOException {
            clock.set("2027-06-30T23:59");
            open(JULY_4);
            FileTime written = Files.getLastModifiedTime(configFile());
            changeTo("2027-06-30T23:59:59");
            assertEquals("June 2027", onEdt(panel::getMonthText));
            changeTo("2027-07-01T00:00");
            assertAll(
                    () -> assertEquals("July 2027", onEdt(panel::getMonthText)),
                    () -> assertFalse(onEdt(panel.getPreviousMonthButton()::isEnabled)),
                    () -> assertEquals(List.of(LocalDate.of(2027, 7, 1)), onEdt(() -> monthly.getCells().stream()
                            .filter(DayCell::isToday).map(DayCell::getDate).toList())),
                    () -> assertEquals(new WorkSchedule(LocalDate.of(2027, 7, 4), 3, 1), onEdt(panel::getActiveSchedule)),
                    () -> assertEquals(0, executor.pendingCount()),
                    () -> assertEquals(JULY_4, config()),
                    () -> assertEquals(written, Files.getLastModifiedTime(configFile())));
            changeTo("2027-07-14T09:00");
            assertAll(
                    () -> assertNull(modeOf(LocalDate.of(2027, 7, 13))),
                    () -> assertEquals(WorkMode.REMOTE, modeOf(LocalDate.of(2027, 7, 14))));
        }

        @Test
        @DisplayName("A new year moves Annual on, and leaves a later year where it is")
        void newYear() throws IOException {
            clock.set("2027-12-31T23:00");
            open(JULY_4);
            showView(CalendarView.ANNUAL);
            changeTo("2028-01-01T00:30");
            assertAll(
                    () -> assertEquals("2028", onEdt(panel::getMonthText)),
                    () -> assertEquals(YearMonth.of(2028, 1), cursor()));
            click(panel.getNextMonthButton());
            changeTo("2028-05-02T00:30");
            assertEquals(YearMonth.of(2029, 1), cursor());
        }

        @Test
        @DisplayName("The local date counts, also on the days the clocks change")
        void localDate() throws IOException {
            // In Madrid the clocks go forward on March 28, 2027, and midnight is 23:00 in UTC before it.
            clock.set("2027-03-27T23:59");
            open(NO_CYCLE);
            changeTo("2027-03-28T00:01");
            assertEquals(LocalDate.of(2027, 3, 28), onEdt(() -> planner.getState().getHorizon().asOf()));
            changeTo("2027-03-29T00:01");
            assertEquals(LocalDate.of(2027, 3, 29), onEdt(() -> planner.getState().getHorizon().asOf()));
        }

        @Test
        @DisplayName("A pending week that ends stays selected but cannot be applied, also if the click comes first")
        void pendingWeek() throws IOException {
            clock.set("2027-06-18T23:59");
            open(NO_CYCLE);
            press(LocalDate.of(2027, 6, 18));
            assertTrue(onEdt(panel.getGenerateButton()::isEnabled));
            clock.set("2027-06-19T00:00");
            click(panel.getGenerateButton());
            assertAll(
                    () -> assertEquals(0, executor.pendingCount()),
                    () -> assertNull(onEdt(panel::getActiveSchedule)),
                    () -> assertEquals(JUNE_13, selected(), "not moved to another week"),
                    () -> assertTrue(status().startsWith("The selected week is over."), status()),
                    () -> assertFalse(onEdt(panel.getGenerateButton()::isEnabled)));
        }

        @Test
        @DisplayName("A simulation whose start passes stays with its reason, cannot be saved, and is not a vacation that goes on")
        void simulation() throws IOException {
            openPlanner(NO_CYCLE + "vacation.start=2027-08-02\nvacation.days=5\n");
            press(LocalDate.of(2027, 6, 15));
            dialogs.confirm = true;
            clock.set("2027-06-16T00:00");
            click(planner.getSaveButton());
            assertAll(
                    () -> assertEquals(0, executor.pendingCount()),
                    () -> assertEquals(List.of(), dialogs.asked, "nothing to ask"),
                    () -> assertEquals(LocalDate.of(2027, 6, 15), onEdt(() -> planner.getState().getDraftStart())),
                    () -> assertEquals("The vacation starts on Tuesday, Jun 15, 2027, which has already passed. Choose another start.",
                            onEdt(planner.getSummary()::getMessageText)),
                    () -> assertFalse(onEdt(planner.getSaveButton()::isEnabled)),
                    () -> assertEquals(Optional.empty(), onEdt(panel::exportRequest)),
                    () -> assertTrue(config().contains("vacation.start=2027-08-02")));
        }

        @Test
        @DisplayName("A save accepted before midnight is finished after it")
        void acceptedSave() throws IOException {
            openPlanner(NO_CYCLE);
            onEdt(() -> planner.getDaysSpinner().setValue(5));
            press(LocalDate.of(2027, 6, 15));
            click(planner.getSaveButton());
            changeTo("2027-06-16T00:01");
            finish();
            assertAll(
                    () -> assertTrue(config().contains("vacation.start=2027-06-15")),
                    () -> assertEquals("Vacation in progress", onEdt(planner.getSummary()::getStateText)));
        }

        @Test
        @DisplayName("The date is checked only while the panel is in a window")
        void timer() throws IOException {
            open(NO_CYCLE);
            assertFalse(onEdt(panel::isCheckingDate));
            onEdt(panel::addNotify);
            assertTrue(onEdt(panel::isCheckingDate));
            onEdt(panel::removeNotify);
            assertFalse(onEdt(panel::isCheckingDate));
        }
    }

    /**
     * The day changes and the user acts on a calendar drawn before it, which nothing has refreshed:
     * neither the timer nor the focus of the window. What counts is the date they acted on.
     */
    @Nested
    @DisplayName("F11: a choice in a calendar drawn before the day changed")
    class StaleChoice {

        private static final String UNAVAILABLE = "Choose the current week with remaining workdays or a future week.";
        private static final LocalDate JUNE_15 = LocalDate.of(2027, 6, 15);
        private static final LocalDate JUNE_16 = LocalDate.of(2027, 6, 16);

        private void openAt(String dateTime, String content, CalendarView view) throws IOException {
            clock.set(dateTime);
            open(content);
            showView(view);
        }

        private void assertRefused(LocalDate today, LocalDate pending, String content) {
            assertAll(
                    () -> assertEquals(today, onEdt(() -> planner.getState().getHorizon().asOf())),
                    () -> assertEquals(pending, selected()),
                    () -> assertEquals(pending, onEdt(monthly::getSelectedWeekStart)),
                    () -> assertEquals(pending, onEdt(annual::getSelectedWeekStart)),
                    () -> assertEquals(UNAVAILABLE, status()),
                    () -> assertEquals(0, executor.pendingCount()),
                    () -> assertEquals(content, config()));
        }

        @ParameterizedTest(name = "{0}")
        @EnumSource(CalendarView.class)
        @DisplayName("A click on yesterday selects nothing although its week goes on; one on today then selects it")
        void yesterday(CalendarView view) throws IOException {
            openAt("2027-06-15T23:59", NO_CYCLE, view);
            clock.set("2027-06-16T00:00");
            press(JUNE_15);
            assertRefused(JUNE_16, null, NO_CYCLE);
            assertFalse(onEdt(panel.getGenerateButton()::isEnabled));
            press(JUNE_16);
            assertAll(
                    () -> assertEquals(JUNE_13, selected()),
                    () -> assertEquals("Press Generate to apply the cycle.", status()),
                    () -> assertTrue(onEdt(panel.getGenerateButton()::isEnabled)));
        }

        @ParameterizedTest(name = "{0}")
        @EnumSource(CalendarView.class)
        @DisplayName("The keyboard acts on a date in Annual, which is over, and on a week in Monthly, which is not")
        void keyboard(CalendarView view) throws IOException {
            openAt("2027-06-15T23:59", NO_CYCLE, view);
            clock.set("2027-06-16T00:00");
            if (view == CalendarView.ANNUAL) {
                assertEquals(JUNE_15, onEdt(annual::getFocusedDate));
                key(KeyEvent.VK_ENTER);
                assertRefused(JUNE_16, null, NO_CYCLE);
                assertEquals(JUNE_16, onEdt(annual::getFocusedDate), "the focus goes on, but chooses nothing by itself");
                key(KeyEvent.VK_SPACE);
            } else {
                assertEquals(JUNE_13, onEdt(monthly::getFocusedWeekStart));
                key(KeyEvent.VK_ENTER);
            }
            assertEquals(JUNE_13, selected());
        }

        @Test
        @DisplayName("In Annual the keyboard selects the week of a date that is still ahead, and the focus stays on it")
        void keyboardAhead() throws IOException {
            openAt("2027-06-15T23:59", NO_CYCLE, CalendarView.ANNUAL);
            key(KeyEvent.VK_RIGHT);
            key(KeyEvent.VK_RIGHT);
            clock.set("2027-06-16T00:00");
            key(KeyEvent.VK_ENTER);
            assertAll(
                    () -> assertEquals(JUNE_13, selected()),
                    () -> assertEquals(LocalDate.of(2027, 6, 17), onEdt(annual::getFocusedDate)),
                    () -> assertTrue(onEdt(() -> annual.getMonthGrid().getAccessibleContext().getAccessibleDescription())
                            .startsWith("Thursday, June 17, 2027")));
        }

        @ParameterizedTest(name = "{0}")
        @EnumSource(CalendarView.class)
        @DisplayName("A refused date keeps the week chosen before in both views; its own week can still be chosen")
        void earlierChoice(CalendarView view) throws IOException {
            openAt("2027-06-15T23:59", JULY_4, view);
            LocalDate june20 = LocalDate.of(2027, 6, 20);
            press(LocalDate.of(2027, 6, 23));
            clock.set("2027-06-16T00:00");
            press(JUNE_15);
            assertRefused(JUNE_16, june20, JULY_4);
            assertAll(
                    () -> assertEquals("Jun 20 – Jun 26, 2027", onEdt(panel::getSelectedWeekText)),
                    () -> assertTrue(onEdt(panel.getGenerateButton()::isEnabled), "for the week chosen before"),
                    () -> assertEquals(new WorkSchedule(LocalDate.of(2027, 7, 4), 3, 1), onEdt(panel::getActiveSchedule)));
            press(LocalDate.of(2027, 6, 23));
            assertEquals("Press Generate to apply the cycle.", status(), "the same week again takes the refusal away");
            press(LocalDate.of(2027, 6, 18));
            assertEquals(JUNE_13, selected());
        }

        @ParameterizedTest(name = "{0}")
        @EnumSource(CalendarView.class)
        @DisplayName("Friday to Saturday: the week is over for a date and for a row; the next one can be chosen")
        void endOfTheWeek(CalendarView view) throws IOException {
            openAt("2027-06-18T23:59", NO_CYCLE, view);
            clock.set("2027-06-19T00:00");
            key(KeyEvent.VK_ENTER);
            assertRefused(LocalDate.of(2027, 6, 19), null, NO_CYCLE);
            press(LocalDate.of(2027, 6, 19));
            assertNull(selected(), "today is Saturday");
            key(KeyEvent.VK_ENTER);
            assertEquals(LocalDate.of(2027, 6, 20), selected());

            openAt("2027-06-18T23:59", NO_CYCLE, view);
            clock.set("2027-06-19T00:00");
            press(LocalDate.of(2027, 6, 18));
            assertRefused(LocalDate.of(2027, 6, 19), null, NO_CYCLE);
        }

        @ParameterizedTest(name = "{0}")
        @EnumSource(CalendarView.class)
        @DisplayName("A new year moves the calendar while a date of the old one is clicked: that date counts, not its place")
        void newYear(CalendarView view) throws IOException {
            openAt("2026-12-31T23:59", NO_CYCLE, view);
            clock.set("2027-01-01T00:00");
            press(LocalDate.of(2026, 12, 31));
            assertRefused(LocalDate.of(2027, 1, 1), null, NO_CYCLE);
            assertEquals(YearMonth.of(2027, 1), cursor());
            press(LocalDate.of(2027, 1, 1));
            assertEquals(LocalDate.of(2026, 12, 27), selected(), "its Sunday is in the year before");
        }

        @Test
        @DisplayName("A date of the next month, clicked as that month begins, selects its week in the month now shown")
        void adjacentDate() throws IOException {
            openAt("2026-12-31T23:59", NO_CYCLE, CalendarView.MONTHLY);
            clock.set("2027-01-01T00:00");
            press(LocalDate.of(2027, 1, 5));
            assertAll(
                    () -> assertEquals(YearMonth.of(2027, 1), cursor()),
                    () -> assertEquals(LocalDate.of(2027, 1, 3), selected()),
                    () -> assertEquals(LocalDate.of(2027, 1, 3), onEdt(monthly::getFocusedWeekStart)));
        }

        @ParameterizedTest(name = "{0}")
        @EnumSource(CalendarView.class)
        @DisplayName("After the clock goes back, a date still drawn as past can be chosen")
        void clockGoesBack(CalendarView view) throws IOException {
            openAt("2027-06-16T00:01", NO_CYCLE, view);
            clock.set("2027-06-15T23:59");
            press(JUNE_15);
            assertAll(
                    () -> assertEquals(JUNE_15, onEdt(() -> planner.getState().getHorizon().asOf())),
                    () -> assertEquals(JUNE_13, selected()),
                    () -> assertEquals("Press Generate to apply the cycle.", status()));
        }

        @Test
        @DisplayName("Single day: a refused date changes neither week nor day, and a day that is over still prevents Generate")
        void singleDay() throws IOException {
            openAt("2027-06-15T23:59", NO_CYCLE, CalendarView.MONTHLY);
            onEdt(() -> panel.getScheduleTypeComboBox().setSelectedItem(ScheduleType.SINGLE_DAY_EVERY_FOUR_WEEKS));
            onEdt(() -> panel.getOnSiteDayComboBox().setSelectedItem(DayOfWeek.TUESDAY));
            clock.set("2027-06-16T00:00");
            press(JUNE_15);
            assertRefused(JUNE_16, null, NO_CYCLE);
            press(JUNE_16);
            assertAll(
                    () -> assertEquals(JUNE_13, selected()),
                    () -> assertEquals("The selected on-site day has already passed. Choose another day or a later week.", status()),
                    () -> assertFalse(onEdt(panel.getGenerateButton()::isEnabled)));
            onEdt(() -> panel.getOnSiteDayComboBox().setSelectedItem(DayOfWeek.THURSDAY));
            assertTrue(onEdt(panel.getGenerateButton()::isEnabled));
        }

        @ParameterizedTest(name = "{0}")
        @EnumSource(CalendarView.class)
        @DisplayName("A saved cycle with an old reference stays as it is and can still be applied after a refused date")
        void oldReference(CalendarView view) throws IOException {
            String old = JULY_4.replace("2027-07-04", "2025-01-05");
            openAt("2027-06-15T23:59", old, view);
            clock.set("2027-06-16T00:00");
            press(JUNE_15);
            assertRefused(JUNE_16, LocalDate.of(2025, 1, 5), old);
            assertAll(
                    () -> assertEquals(new WorkSchedule(LocalDate.of(2025, 1, 5), 3, 1), onEdt(panel::getActiveSchedule)),
                    () -> assertTrue(onEdt(panel.getGenerateButton()::isEnabled)));
        }

        @ParameterizedTest(name = "{0}")
        @EnumSource(CalendarView.class)
        @DisplayName("Vacations: yesterday is refused as a start and the saved vacation that goes on is kept")
        void vacationStart(CalendarView view) throws IOException {
            String content = NO_CYCLE + "vacation.start=2027-06-14\nvacation.days=5\n";
            clock.set("2027-06-15T23:59");
            openPlanner(content);
            showView(view);
            clock.set("2027-06-16T00:00");
            press(JUNE_15);
            assertAll(
                    () -> assertEquals("A vacation cannot start before today.", status()),
                    () -> assertEquals(LocalDate.of(2027, 6, 14), onEdt(() -> planner.getState().getDraftStart())),
                    () -> assertEquals("Vacation in progress", onEdt(planner.getSummary()::getStateText)),
                    () -> assertEquals(content, config()));
        }
    }

    // ---- F12 -------------------------------------------------------------------------------

    @Nested
    @DisplayName("F12: what can be exported")
    class Exports {

        @Test
        @DisplayName("Before the cycle there is nothing for a PDF of the month; its year and later months have work")
        void beforeTheCycle() throws IOException {
            open(JULY_4);
            ICalendarExportAction.Snapshot june = onEdt(panel::exportSnapshot).orElseThrow();
            assertAll(
                    () -> assertEquals(Optional.empty(), onEdt(panel::exportRequest)),
                    () -> assertFalse(june.isAvailable(EventCategory.WORK_SCHEDULE, ExportScope.MONTH)),
                    () -> assertTrue(june.isAvailable(EventCategory.WORK_SCHEDULE, ExportScope.YEAR)));
            ICalendarOptionsPanel options = onEdt(() -> new ICalendarOptionsPanel(june, june.defaultOptions(), chosen -> { }, () -> { }));
            onEdt(() -> {
                assertFalse(options.getCategoryButton(EventCategory.WORK_SCHEDULE).isEnabled());
                assertEquals("The period has no current or future workdays of the cycle",
                        options.getCategoryButton(EventCategory.WORK_SCHEDULE).getToolTipText());
                options.getPeriodButton(ExportScope.YEAR).setSelected(true);
                assertTrue(options.getCategoryButton(EventCategory.WORK_SCHEDULE).isSelected(), "wanted for the year");
                options.getPeriodButton(ExportScope.MONTH).setSelected(true);
                assertFalse(options.getCategoryButton(EventCategory.WORK_SCHEDULE).isSelected());
            });
            showView(CalendarView.ANNUAL);
            assertTrue(onEdt(panel::exportRequest).isPresent());
            showView(CalendarView.MONTHLY);
            click(panel.getNextMonthButton());
            assertTrue(onEdt(panel::exportRequest).isPresent());
        }

        @Test
        @DisplayName("Past holidays export nothing, one from today on does; the day of the request stays that of its start")
        void holidays() throws IOException {
            open(NO_CYCLE + "holiday.2027-06-10=Over\n");
            assertAll(
                    () -> assertEquals(Optional.empty(), onEdt(panel::exportRequest)),
                    () -> assertEquals(Optional.empty(), onEdt(panel::exportSnapshot)));
            open(NO_CYCLE + "holiday.2027-06-15=Today\n");
            CalendarExportRequest request = onEdt(panel::exportRequest).orElseThrow();
            clock.set("2027-06-16T10:00");
            assertAll(
                    () -> assertEquals(Optional.empty(), onEdt(panel::exportRequest)),
                    () -> assertEquals(LocalDate.of(2027, 6, 15), request.getHorizon().asOf()),
                    () -> assertTrue(request.hasContent()),
                    () -> assertNotNull(request.getDefaultFileName()));
        }
    }
}
