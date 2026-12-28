package com.github.lrsegura.hybridworkcalendar.ui;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static com.github.lrsegura.hybridworkcalendar.ui.SwingTestSupport.onEdt;
import static com.github.lrsegura.hybridworkcalendar.ui.SwingTestSupport.startPanel;
import static com.github.lrsegura.hybridworkcalendar.ui.SwingTestSupport.waitOnEdtUntil;

import java.awt.Color;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.time.Clock;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;
import java.util.stream.Stream;

import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JFormattedTextField;
import javax.swing.JLabel;
import javax.swing.JSpinner;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import com.formdev.flatlaf.FlatLightLaf;
import com.formdev.flatlaf.ui.FlatLineBorder;

import com.github.lrsegura.hybridworkcalendar.config.ApplicationConfigStore;
import com.github.lrsegura.hybridworkcalendar.domain.CalendarMonth;
import com.github.lrsegura.hybridworkcalendar.domain.Horizons;
import com.github.lrsegura.hybridworkcalendar.domain.ScheduleType;
import com.github.lrsegura.hybridworkcalendar.domain.WorkMode;
import com.github.lrsegura.hybridworkcalendar.domain.WorkSchedule;
import com.github.lrsegura.hybridworkcalendar.ui.Appearance.ThemeChangeException;
import com.github.lrsegura.hybridworkcalendar.ui.MainPanel.StatusSeverity;

/**
 * Theme changes on a running panel: every application component takes the colors of the new
 * theme, and no state, file or operation is affected. The configuration file lives in a
 * temporary directory.
 */
@ExtendWith(FlatLafExtension.class)
class ThemeSwitchTest {

    /** Friday, December 11, 2026, at noon UTC. */
    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-12-01T12:00:00Z"), ZoneOffset.UTC);
    private static final LocalDate TODAY = LocalDate.of(2026, 12, 1);
    private static final LocalDate WEEK_OF_DECEMBER_13 = LocalDate.of(2026, 12, 13);

    @TempDir
    Path temporaryDirectory;

    private ExecutorService ioExecutor;
    private MainPanel panel;

    @BeforeEach
    void createPanel() {
        ioExecutor = Executors.newSingleThreadExecutor();
        panel = startPanel(CLOCK, new ApplicationConfigStore(configFile()), ioExecutor);
        waitUntilIdle(panel);
    }

    @AfterEach
    void stopExecutor() {
        ioExecutor.shutdownNow();
    }

    @Nested
    @DisplayName("Components take the colors of the new theme")
    class Components {

        @ParameterizedTest(name = "{0}")
        @EnumSource(ApplicationTheme.class)
        @DisplayName("Day cells take their backgrounds, outlines and text colors from the theme")
        void dayCells(ApplicationTheme theme) {
            generateTwoByTwo();
            switchTo(ApplicationTheme.DARK);
            if (theme == ApplicationTheme.LIGHT) {
                switchTo(ApplicationTheme.LIGHT);
            }
            assertEquals(Optional.of(theme), onEdt(Appearance::activeTheme));
            onEdt(() -> {
                for (DayCell cell : panel.getCalendarPanel().getCells()) {
                    assertCellUsesInstalledTheme(cell);
                }
            });
        }

        @Test
        @DisplayName("The dark theme really changes the cells, and Light brings the light colors back")
        void cellsChangeColors() {
            generateTwoByTwo();
            DayCell onSiteCell = onEdt(() -> cellOf(LocalDate.of(2026, 12, 14)));
            assertEquals(new Color(0xFFE7C2), onEdt(onSiteCell::getBackground));
            switchTo(ApplicationTheme.DARK);
            assertEquals(new Color(0x503C26), onEdt(onSiteCell::getBackground));
            switchTo(ApplicationTheme.LIGHT);
            assertEquals(new Color(0xFFE7C2), onEdt(onSiteCell::getBackground));
        }

        @Test
        @DisplayName("Today keeps its own outline, in the color of the new theme")
        void todayOutline() {
            switchTo(ApplicationTheme.DARK);
            FlatLineBorder border = onEdt(() -> (FlatLineBorder) cellOf(TODAY).getBorder());
            FlatLineBorder regular = onEdt(() -> (FlatLineBorder) cellOf(TODAY.plusDays(3)).getBorder());
            assertAll(
                    () -> assertEquals(new Color(0xF87171), border.getLineColor()),
                    () -> assertEquals(2f, border.getLineThickness()),
                    () -> assertEquals(CalendarStyle.color(CalendarStyle.CELL_BORDER), regular.getLineColor()),
                    () -> assertEquals(onEdt(() -> cellOf(TODAY).getInsets()), onEdt(() -> cellOf(TODAY.plusDays(3)).getInsets()),
                            "marking today does not shift the content"));
        }

        @Test
        @DisplayName("Day names take the weekday and weekend colors of the new theme")
        void dayNames() {
            switchTo(ApplicationTheme.DARK);
            List<JLabel> labels = onEdt(() -> panel.getCalendarPanel().getDayNameLabels());
            for (int column = 0; column < labels.size(); column++) {
                boolean weekend = column == 0 || column == 6;
                Color expected = CalendarStyle.color(weekend ? CalendarStyle.WEEKEND_DAY_NAME_TEXT : CalendarStyle.DAY_NAME_TEXT);
                assertEquals(expected, onEdt(labels.get(column)::getForeground), labels.get(column).getText());
            }
        }

        @Test
        @DisplayName("The legend samples match the calendar colors of the new theme")
        void legend() {
            switchTo(ApplicationTheme.DARK);
            List<JLabel> entries = onEdt(panel::getLegendEntries);
            Color cellBorder = CalendarStyle.color(CalendarStyle.CELL_BORDER);
            Color workingDay = CalendarStyle.color(CalendarStyle.WORKING_DAY_BACKGROUND);
            assertAll(
                    () -> assertSwatch(entries.get(0), "Remote", CalendarStyle.color(CalendarStyle.REMOTE_BACKGROUND), cellBorder),
                    () -> assertSwatch(entries.get(1), "On-site", CalendarStyle.color(CalendarStyle.ON_SITE_BACKGROUND), cellBorder),
                    () -> assertSwatch(entries.get(2), "Non-working days",
                            CalendarStyle.color(CalendarStyle.NON_WORKING_DAY_BACKGROUND), cellBorder),
                    () -> assertSwatch(entries.get(3), "Today", workingDay, CalendarStyle.color(CalendarStyle.TODAY_OUTLINE)),
                    () -> assertSwatch(entries.get(4), "Selected week", workingDay,
                            CalendarStyle.color(CalendarStyle.WEEK_SELECTION_OUTLINE)));
        }

        @Test
        @DisplayName("The month arrows take the button text color of the new theme")
        void navigationIcons() {
            Color lightArrow = onEdt(() -> ((ChevronIcon) panel.getPreviousMonthButton().getIcon()).getColor());
            switchTo(ApplicationTheme.DARK);
            Color darkButtonText = UIManager.getColor("Button.foreground");
            assertAll(
                    () -> assertNotEquals(lightArrow, darkButtonText),
                    () -> assertEquals(darkButtonText, onEdt(() -> ((ChevronIcon) panel.getPreviousMonthButton().getIcon()).getColor())),
                    () -> assertEquals(darkButtonText, onEdt(() -> ((ChevronIcon) panel.getNextMonthButton().getIcon()).getColor())),
                    () -> assertEquals(ChevronIcon.Direction.LEFT,
                            onEdt(() -> ((ChevronIcon) panel.getPreviousMonthButton().getIcon()).getDirection())),
                    () -> assertEquals("The current month is the first one that can be shown", onEdt(() -> panel.getPreviousMonthButton().getToolTipText())));
        }

        @Test
        @DisplayName("The cycle indicator takes the no-cycle and active colors of the new theme")
        void cycleIndicator() {
            switchTo(ApplicationTheme.DARK);
            assertEquals(CalendarStyle.color(CalendarStyle.NO_CYCLE_INDICATOR), indicatorColor());
            generateTwoByTwo();
            assertEquals(CalendarStyle.color(CalendarStyle.ACTIVE_CYCLE_INDICATOR), indicatorColor());
            switchTo(ApplicationTheme.LIGHT);
            assertEquals(new Color(0x15803D), indicatorColor());
        }

        @Test
        @DisplayName("An error message keeps its text and stays an error, in the error color of the new theme")
        void errorMessage() {
            selectWeek(WEEK_OF_DECEMBER_13);
            typeInSpinner(onEdt(panel::getRemoteWeeksSpinner), "0");
            onEdt(() -> panel.getGenerateButton().doClick(0));
            String message = onEdt(panel::getStatusText);
            assertEquals(StatusSeverity.ERROR, onEdt(panel::getStatusSeverity));
            switchTo(ApplicationTheme.DARK);
            assertAll(
                    () -> assertEquals(message, onEdt(panel::getStatusText)),
                    () -> assertEquals(StatusSeverity.ERROR, onEdt(panel::getStatusSeverity)),
                    () -> assertEquals(new Color(0xFCA5A5), onEdt(panel::getStatusColor)));
        }

        @Test
        @DisplayName("An informational message stays informational, in the status color of the new theme")
        void infoMessage() {
            selectWeek(WEEK_OF_DECEMBER_13);
            String message = onEdt(panel::getStatusText);
            switchTo(ApplicationTheme.DARK);
            assertAll(
                    () -> assertEquals("Press Generate to apply the cycle.", message),
                    () -> assertEquals(message, onEdt(panel::getStatusText)),
                    () -> assertEquals(StatusSeverity.INFO, onEdt(panel::getStatusSeverity)),
                    () -> assertEquals(CalendarStyle.color(CalendarStyle.STATUS_INFO_TEXT), onEdt(panel::getStatusColor)));
        }

        @Test
        @DisplayName("Styled controls take the new theme: selected week field, Generate, sections and fonts")
        void styledControls() {
            switchTo(ApplicationTheme.DARK);
            assertAll(
                    () -> assertEquals(new Color(0x343C48), onEdt(() -> panel.getSelectedWeekField().getBackground())),
                    () -> assertEquals(CalendarStyle.color(CalendarStyle.SECONDARY_TEXT),
                            onEdt(() -> panel.getSelectedWeekLabel().getForeground()), "placeholder of the selected week"),
                    () -> assertEquals(CalendarStyle.color(CalendarStyle.ACCENT), onEdt(() -> panel.getGenerateButton().getBackground())),
                    () -> assertEquals(UIManager.getColor("Panel.background"), onEdt(panel::getBackground)));
        }
    }

    @Nested
    @DisplayName("Annual view")
    class AnnualView {

        @ParameterizedTest(name = "{0}")
        @EnumSource(ApplicationTheme.class)
        @DisplayName("The visible annual view takes the colors of the theme, and keeps its view, year and schedule")
        void visibleAnnualView(ApplicationTheme theme) {
            generateTwoByTwo();
            onEdt(() -> {
                panel.getAnnualViewButton().doClick(0);
                panel.getNextMonthButton().doClick(0);
            });
            switchTo(ApplicationTheme.DARK);
            if (theme == ApplicationTheme.LIGHT) {
                switchTo(ApplicationTheme.LIGHT);
            }
            assertAll(
                    () -> assertEquals(CalendarView.ANNUAL, onEdt(panel::getView)),
                    () -> assertTrue(onEdt(() -> panel.getAnnualViewButton().isSelected())),
                    () -> assertEquals(YearMonth.of(2027, 12), onEdt(panel::getNavigationCursor)),
                    () -> assertEquals("2027", onEdt(panel::getMonthText)),
                    () -> assertEquals(new WorkSchedule(WEEK_OF_DECEMBER_13, 2, 2), onEdt(panel::getActiveSchedule)));
            assertAnnualUsesInstalledTheme();
        }

        @Test
        @DisplayName("A hidden annual view takes the new theme too: it shows the dark colors when opened later")
        void hiddenAnnualView() {
            generateTwoByTwo();
            onEdt(() -> {
                panel.getAnnualViewButton().doClick(0);
                panel.getMonthlyViewButton().doClick(0);
            });
            switchTo(ApplicationTheme.DARK);
            onEdt(() -> panel.getAnnualViewButton().doClick(0));
            assertAnnualUsesInstalledTheme();
            CompactDayCell onSite = onEdt(() -> annualCells().stream()
                    .filter(cell -> LocalDate.of(2026, 12, 14).equals(cell.getDate())).findFirst().orElseThrow());
            assertEquals(new Color(0x503C26), onEdt(onSite::getBackground));
            assertEquals(List.of(TODAY), onEdt(() -> annualCells().stream().filter(CompactDayCell::isToday)
                    .map(CompactDayCell::getDate).toList()));
            // And a hidden monthly view is up to date when it comes back.
            switchTo(ApplicationTheme.LIGHT);
            onEdt(() -> panel.getMonthlyViewButton().doClick(0));
            onEdt(() -> {
                for (DayCell cell : panel.getCalendarPanel().getCells()) {
                    assertCellUsesInstalledTheme(cell);
                }
            });
        }

        @Test
        @DisplayName("Changing the theme keeps the annual scroll position")
        void keepsScrollPosition() {
            onEdt(() -> {
                panel.getAnnualViewButton().doClick(0);
                layOut(panel, 1000, 523);
                panel.getAnnualCalendarPanel().scrollToMonth(java.time.Month.DECEMBER);
            });
            int position = onEdt(() -> panel.getAnnualCalendarPanel().getScrollPane().getViewport().getViewPosition().y);
            assertTrue(position > 0, "scrolled down");
            switchTo(ApplicationTheme.DARK);
            onEdt(() -> layOut(panel, 1000, 523));
            assertEquals(position, onEdt(() -> panel.getAnnualCalendarPanel().getScrollPane().getViewport().getViewPosition().y));
        }

        @Test
        @DisplayName("In Annual the legend shows the same samples as in Monthly, and they follow the theme")
        void legendInAnnual() {
            onEdt(() -> panel.getAnnualViewButton().doClick(0));
            switchTo(ApplicationTheme.DARK);
            List<JLabel> entries = onEdt(panel::getLegendEntries);
            assertAll(
                    () -> assertTrue(onEdt(() -> entries.subList(0, 5).stream().allMatch(JLabel::isVisible))),
                    () -> assertSwatch(entries.get(0), "Remote", CalendarStyle.color(CalendarStyle.REMOTE_BACKGROUND),
                            CalendarStyle.color(CalendarStyle.CELL_BORDER)));
        }

        private List<CompactDayCell> annualCells() {
            return panel.getAnnualCalendarPanel().getMonthPanels().stream()
                    .flatMap(month -> month.getCells().stream()).filter(cell -> !cell.isPlaceholder()).toList();
        }

        private void assertAnnualUsesInstalledTheme() {
            onEdt(() -> {
                for (CompactDayCell cell : annualCells()) {
                    LocalDate date = cell.getDate();
                    Color background = cell.isNonWorkingDay() ? CalendarStyle.color(CalendarStyle.NON_WORKING_DAY_BACKGROUND)
                            : cell.isPast() ? CalendarStyle.color(CalendarStyle.PAST_DAY_BACKGROUND)
                : cell.getWorkMode() == null ? CalendarStyle.color(CalendarStyle.WORKING_DAY_BACKGROUND)
                            : DayCell.modeBackground(cell.getWorkMode());
                    Color text = CalendarStyle.color(cell.isPast() ? CalendarStyle.PAST_DAY_TEXT
                            : cell.isNonWorkingDay() ? CalendarStyle.NON_WORKING_DAY_TEXT : CalendarStyle.DAY_TEXT);
                    Color outline = CalendarStyle.color(cell.isToday() ? CalendarStyle.TODAY_OUTLINE : CalendarStyle.CELL_BORDER);
                    assertAll(date.toString(),
                            () -> assertEquals(background, cell.getBackground(), "background"),
                            () -> assertEquals(text, cell.getForeground(), "number"),
                            () -> assertEquals(outline, ((FlatLineBorder) cell.getBorder()).getLineColor(), "outline"));
                }
            });
        }

        private void layOut(java.awt.Container root, int width, int height) {
            root.setSize(width, height);
            for (int pass = 0; pass < 3; pass++) {
                layOutTree(root);
            }
        }

        private void layOutTree(java.awt.Container container) {
            container.doLayout();
            for (java.awt.Component child : container.getComponents()) {
                if (child instanceof java.awt.Container childContainer) {
                    layOutTree(childContainer);
                }
            }
        }
    }

    @Nested
    @DisplayName("State is preserved")
    class State {

        @Test
        @DisplayName("Changing the theme keeps the cycle, selection, month, focus, pending values, edited text and status")
        void preservesState() {
            generateTwoByTwo();
            onEdt(() -> {
                panel.getNextMonthButton().doClick(0);
                panel.getNextMonthButton().doClick(0);
            });
            selectWeek(LocalDate.of(2027, 2, 7));
            onEdt(() -> panel.getCalendarPanel().moveFocus(2));
            setSpinners(4, 2);
            // Text still being edited, invalid and not yet committed, must survive as typed.
            typeInSpinner(onEdt(panel::getOnSiteWeeksSpinner), "1a");
            PanelState before = PanelState.of(panel);

            for (ApplicationTheme theme : List.of(ApplicationTheme.DARK, ApplicationTheme.LIGHT, ApplicationTheme.DARK)) {
                switchTo(theme);
                assertEquals(before, PanelState.of(panel), "after switching to " + theme);
            }
            assertAll(
                    () -> assertEquals(new WorkSchedule(WEEK_OF_DECEMBER_13, 2, 2), before.activeSchedule()),
                    () -> assertEquals(YearMonth.of(2027, 2), before.visibleMonth()),
                    () -> assertEquals("1a", before.onSiteText()),
                    () -> assertEquals(4, before.remoteValue()),
                    () -> assertCellsMatch(new WorkSchedule(WEEK_OF_DECEMBER_13, 2, 2)));
        }

        @Test
        @DisplayName("Changing the theme keeps an active single-day schedule and the pending single-day settings")
        void preservesSingleDayState() {
            onEdt(() -> {
                panel.getScheduleTypeComboBox().setSelectedItem(ScheduleType.SINGLE_DAY_EVERY_FOUR_WEEKS);
                panel.getOnSiteDayComboBox().setSelectedItem(DayOfWeek.WEDNESDAY);
            });
            selectWeek(WEEK_OF_DECEMBER_13);
            onEdt(() -> panel.getGenerateButton().doClick(0));
            waitUntilIdle(panel);
            WorkSchedule applied = WorkSchedule.singleDayEveryFourWeeks(WEEK_OF_DECEMBER_13, DayOfWeek.WEDNESDAY);
            assertEquals(applied, onEdt(panel::getActiveSchedule));
            // Pending, not applied: another day and row.
            onEdt(() -> panel.getOnSiteDayComboBox().setSelectedItem(DayOfWeek.MONDAY));
            selectWeek(LocalDate.of(2026, 12, 20));
            PanelState before = PanelState.of(panel);

            for (ApplicationTheme theme : List.of(ApplicationTheme.DARK, ApplicationTheme.LIGHT, ApplicationTheme.DARK)) {
                switchTo(theme);
                assertEquals(before, PanelState.of(panel), "after switching to " + theme);
                assertCellsMatch(applied);
            }
            assertAll(
                    () -> assertEquals(DayOfWeek.MONDAY, before.onSiteDay()),
                    () -> assertFalse(before.showingWeeklyControls()),
                    () -> assertEquals("Reference week", before.selectedWeekCaption()),
                    () -> assertEquals(WorkMode.ON_SITE, onEdt(() -> cellOf(LocalDate.of(2026, 12, 16)).getWorkMode())));
        }

        @Test
        @DisplayName("Refreshing for a new theme neither applies nor saves pending settings, and writes no file")
        void leavesConfigurationFileAlone() throws IOException {
            generateTwoByTwo();
            setSpinners(5, 1);
            selectWeek(LocalDate.of(2026, 12, 27));
            byte[] content = Files.readAllBytes(configFile());
            FileTime modified = Files.getLastModifiedTime(configFile());
            List<Path> files = filesInConfigDirectory();

            for (int round = 0; round < 4; round++) {
                switchTo(round % 2 == 0 ? ApplicationTheme.DARK : ApplicationTheme.LIGHT);
            }
            waitUntilIdle(panel);
            assertAll(
                    () -> assertArrayEquals(content, Files.readAllBytes(configFile())),
                    () -> assertEquals(modified, Files.getLastModifiedTime(configFile())),
                    () -> assertEquals(files, filesInConfigDirectory()),
                    () -> assertEquals(new WorkSchedule(WEEK_OF_DECEMBER_13, 2, 2), onEdt(panel::getActiveSchedule)),
                    () -> assertFalse(onEdt(panel::isBusy), "no operation was started"));
        }

        @Test
        @DisplayName("Changing the theme adds no listeners to the components it updates")
        void addsNoListeners() {
            int[] before = listenerCounts();
            for (int round = 0; round < 3; round++) {
                switchTo(ApplicationTheme.DARK);
                switchTo(ApplicationTheme.LIGHT);
            }
            assertArrayEquals(before, listenerCounts());
        }

        @Test
        @DisplayName("Reset only resets the cycle: the dark theme stays")
        void resetKeepsTheme() {
            switchTo(ApplicationTheme.DARK);
            generateTwoByTwo();
            onEdt(() -> panel.getResetButton().doClick(0));
            waitUntilIdle(panel);
            assertAll(
                    () -> assertEquals(Optional.of(ApplicationTheme.DARK), onEdt(Appearance::activeTheme)),
                    () -> assertNull(onEdt(panel::getActiveSchedule)),
                    () -> assertEquals(new Color(0x282E38), onEdt(() -> cellOf(LocalDate.of(2026, 12, 14)).getBackground())));
        }

        @Test
        @DisplayName("Choosing the active theme refreshes nothing")
        void activeThemeIsANoOp() {
            AtomicInteger refreshes = new AtomicInteger();
            assertFalse(FlatLafExtension.changeTheme(ApplicationTheme.LIGHT, panel, refreshes::incrementAndGet));
            assertEquals(0, refreshes.get());
        }
    }

    @Nested
    @DisplayName("Operations in progress")
    class OperationsInProgress {

        @Test
        @DisplayName("A theme change during a file operation keeps it running and the actions disabled")
        void busyStateSurvives() throws IOException {
            // A damaged file: the panel opens with its error message.
            Files.writeString(configFile(), "schemaVersion=1\nremoteWeeks=x\nonSiteWeeks=1\nreferenceWeekStart=\n");
            ManualExecutor executor = new ManualExecutor();
            MainPanel resettingPanel = startPanel(CLOCK, new ApplicationConfigStore(configFile()), executor);
            onEdt(() -> resettingPanel.getResetButton().doClick(0));
            assertTrue(onEdt(resettingPanel::isBusy));

            assertTrue(FlatLafExtension.changeTheme(ApplicationTheme.DARK, resettingPanel, resettingPanel::refreshTheme));
            assertAll(
                    () -> assertTrue(onEdt(resettingPanel::isBusy)),
                    () -> assertFalse(onEdt(() -> resettingPanel.getResetButton().isEnabled())),
                    () -> assertFalse(onEdt(() -> resettingPanel.getGenerateButton().isEnabled())),
                    () -> assertEquals(1, executor.pendingCount(), "neither cancelled nor started twice"),
                    () -> assertEquals(StatusSeverity.ERROR, onEdt(resettingPanel::getStatusSeverity)),
                    () -> assertTrue(onEdt(resettingPanel::getStatusText).contains("remoteWeeks"),
                            () -> onEdt(resettingPanel::getStatusText)),
                    () -> assertEquals(new Color(0xFCA5A5), onEdt(resettingPanel::getStatusColor), "the dark error color"));

            executor.runNext();
            waitUntilIdle(resettingPanel);
            assertAll(
                    () -> assertEquals(StatusSeverity.INFO, onEdt(resettingPanel::getStatusSeverity)),
                    () -> assertTrue(onEdt(() -> resettingPanel.getResetButton().isEnabled())),
                    () -> assertEquals(0, executor.pendingCount()));
        }

        @Test
        @DisplayName("A cycle saved after a theme change is shown with the colors of the new theme")
        void generateCompletesInNewTheme() {
            ManualExecutor executor = new ManualExecutor();
            MainPanel savingPanel = startPanel(CLOCK, new ApplicationConfigStore(configFile()), executor);
            selectWeek(savingPanel, WEEK_OF_DECEMBER_13);
            onEdt(() -> savingPanel.getGenerateButton().doClick(0));
            assertTrue(onEdt(savingPanel::isBusy));

            FlatLafExtension.changeTheme(ApplicationTheme.DARK, savingPanel, savingPanel::refreshTheme);
            executor.runNext();
            waitUntilIdle(savingPanel);
            DayCell onSiteCell = onEdt(() -> cellOf(savingPanel, LocalDate.of(2026, 12, 14)));
            assertAll(
                    () -> assertEquals(StatusSeverity.INFO, onEdt(savingPanel::getStatusSeverity)),
                    () -> assertEquals("Calendar generated and saved.", onEdt(savingPanel::getStatusText)),
                    () -> assertEquals(new Color(0xA9B6C6), onEdt(savingPanel::getStatusColor)),
                    () -> assertEquals(WorkMode.ON_SITE, onEdt(onSiteCell::getWorkMode)),
                    () -> assertEquals(new Color(0x503C26), onEdt(onSiteCell::getBackground)),
                    () -> assertEquals(new Color(0x4ADE80),
                            onEdt(() -> ((IndicatorIcon) savingPanel.getActiveCycleLabel().getIcon()).getColor())));
        }
    }

    @Nested
    @DisplayName("Failed theme changes")
    class Failures {

        @Test
        @DisplayName("A theme that fails to install leaves the light appearance and the calendar state as they were")
        void failedChangeKeepsEverything() {
            generateTwoByTwo();
            setSpinners(4, 3);
            typeInSpinner(onEdt(panel::getRemoteWeeksSpinner), "9z");
            PanelState before = PanelState.of(panel);
            Consumer<ApplicationTheme> darkFails = theme -> {
                Appearance.install(theme);
                if (theme == ApplicationTheme.DARK) {
                    throw new IllegalStateException("Simulated failure");
                }
            };
            ThemeChangeException failure = assertThrows(ThemeChangeException.class, () -> onEdt(() ->
                    Appearance.changeTheme(ApplicationTheme.DARK, () -> {
                        SwingUtilities.updateComponentTreeUI(panel);
                        panel.refreshTheme();
                    }, darkFails)));
            assertAll(
                    () -> assertEquals(Optional.of(ApplicationTheme.LIGHT), failure.getRestored()),
                    () -> assertInstanceOf(FlatLightLaf.class, onEdt(UIManager::getLookAndFeel)),
                    () -> assertEquals(before, PanelState.of(panel)),
                    () -> assertEquals(new Color(0xFFE7C2), onEdt(() -> cellOf(LocalDate.of(2026, 12, 14)).getBackground())),
                    () -> onEdt(() -> {
                        for (DayCell cell : panel.getCalendarPanel().getCells()) {
                            assertCellUsesInstalledTheme(cell);
                        }
                    }));
        }
    }

    // ---- Helpers ---------------------------------------------------------------------------

    /** Everything a theme change must keep, read on the EDT. */
    private record PanelState(WorkSchedule activeSchedule, LocalDate selectedWeek, LocalDate calendarSelection,
            YearMonth visibleMonth, LocalDate focusedWeek, Object remoteValue, Object onSiteValue, String remoteText,
            String onSiteText, String statusText, StatusSeverity severity, boolean generateEnabled,
            boolean resetEnabled, boolean busy, String selectedWeekText, String activeCycleText,
            Object scheduleType, Object onSiteDay, boolean showingWeeklyControls, String selectedWeekCaption) {

        static PanelState of(MainPanel panel) {
            return onEdt(() -> new PanelState(panel.getActiveSchedule(), panel.getSelectedWeekStart(),
                    panel.getCalendarPanel().getSelectedWeekStart(), panel.getVisibleMonth().getYearMonth(),
                    panel.getCalendarPanel().getFocusedWeekStart(), panel.getRemoteWeeksSpinner().getValue(),
                    panel.getOnSiteWeeksSpinner().getValue(), textField(panel.getRemoteWeeksSpinner()).getText(),
                    textField(panel.getOnSiteWeeksSpinner()).getText(), panel.getStatusText(),
                    panel.getStatusSeverity(), panel.getGenerateButton().isEnabled(),
                    panel.getResetButton().isEnabled(), panel.isBusy(), panel.getSelectedWeekText(),
                    panel.getActiveCycleText(), panel.getScheduleTypeComboBox().getSelectedItem(),
                    panel.getOnSiteDayComboBox().getSelectedItem(), panel.isShowingWeeklyControls(),
                    panel.getSelectedWeekCaption()));
        }
    }


    private void switchTo(ApplicationTheme theme) {
        assertTrue(FlatLafExtension.changeTheme(theme, panel, panel::refreshTheme), () -> "changed to " + theme);
    }

    private Path configFile() {
        return temporaryDirectory.resolve("config.properties");
    }

    private List<Path> filesInConfigDirectory() throws IOException {
        try (Stream<Path> files = Files.list(configFile().getParent())) {
            return files.map(Path::getFileName).sorted().toList();
        }
    }

    private void generateTwoByTwo() {
        selectWeek(WEEK_OF_DECEMBER_13);
        setSpinners(2, 2);
        onEdt(() -> panel.getGenerateButton().doClick(0));
        waitUntilIdle(panel);
        assertEquals(new WorkSchedule(WEEK_OF_DECEMBER_13, 2, 2), onEdt(panel::getActiveSchedule));
    }

    private void selectWeek(LocalDate weekStart) {
        selectWeek(panel, weekStart);
    }

    private static void selectWeek(MainPanel target, LocalDate weekStart) {
        onEdt(() -> {
            CalendarPanel calendar = target.getCalendarPanel();
            int row = calendar.getVisibleMonth().getWeekStarts().indexOf(weekStart);
            assertTrue(row >= 0, () -> weekStart + " is not visible");
            calendar.moveFocus(CalendarMonth.WEEK_COUNT);
            calendar.moveFocus(row - CalendarMonth.WEEK_COUNT + 1);
            calendar.selectFocusedWeek();
        });
    }

    private void setSpinners(int remoteWeeks, int onSiteWeeks) {
        onEdt(() -> {
            panel.getRemoteWeeksSpinner().setValue(remoteWeeks);
            panel.getOnSiteWeeksSpinner().setValue(onSiteWeeks);
        });
    }

    private static void typeInSpinner(JSpinner spinner, String text) {
        onEdt(() -> textField(spinner).setText(text));
    }

    private static JFormattedTextField textField(JSpinner spinner) {
        return ((JSpinner.DefaultEditor) spinner.getEditor()).getTextField();
    }

    private static void waitUntilIdle(MainPanel target) {
        waitOnEdtUntil(() -> !target.isBusy(), "the configuration operation finishes");
    }

    private DayCell cellOf(LocalDate date) {
        return cellOf(panel, date);
    }

    private static DayCell cellOf(MainPanel target, LocalDate date) {
        return target.getCalendarPanel().getCells().stream()
                .filter(cell -> cell.getDate().equals(date))
                .findFirst()
                .orElseThrow(() -> new AssertionError(date + " is not visible"));
    }

    private Color indicatorColor() {
        return onEdt(() -> ((IndicatorIcon) panel.getActiveCycleLabel().getIcon()).getColor());
    }

    private void assertCellsMatch(WorkSchedule schedule) {
        onEdt(() -> {
            for (DayCell cell : panel.getCalendarPanel().getCells()) {
                LocalDate date = cell.getDate();
                WorkMode expected = Horizons.expectedMode(date, schedule, LocalDate.now(CLOCK));
                assertEquals(expected, cell.getWorkMode(), date::toString);
            }
        });
    }

    /** Checks a cell against the colors of the installed theme, for its kind of day. */
    private static void assertCellUsesInstalledTheme(DayCell cell) {
        LocalDate date = cell.getDate();
        boolean nonWorking = cell.isNonWorkingDay();
        Color background = nonWorking ? CalendarStyle.color(CalendarStyle.NON_WORKING_DAY_BACKGROUND)
                : cell.isPast() ? CalendarStyle.color(CalendarStyle.PAST_DAY_BACKGROUND)
                : cell.getWorkMode() == null ? CalendarStyle.color(CalendarStyle.WORKING_DAY_BACKGROUND)
                : DayCell.modeBackground(cell.getWorkMode());
        String dayTextKey = cell.isPast() ? CalendarStyle.PAST_DAY_TEXT : nonWorking
                ? (cell.isInVisibleMonth() ? CalendarStyle.NON_WORKING_DAY_TEXT : CalendarStyle.ADJACENT_MONTH_NON_WORKING_DAY_TEXT)
                : (cell.isInVisibleMonth() ? CalendarStyle.DAY_TEXT : CalendarStyle.ADJACENT_MONTH_DAY_TEXT);
        String modeTextKey = cell.isInVisibleMonth() ? CalendarStyle.MODE_TEXT : CalendarStyle.ADJACENT_MONTH_MODE_TEXT;
        FlatLineBorder border = (FlatLineBorder) cell.getBorder();
        Color outline = CalendarStyle.color(cell.isToday() ? CalendarStyle.TODAY_OUTLINE : CalendarStyle.CELL_BORDER);
        assertAll(date.toString(),
                () -> assertEquals(background, cell.getBackground(), "background"),
                () -> assertEquals(CalendarStyle.color(dayTextKey), cell.getDayLabel().getForeground(), "day number"),
                () -> assertEquals(CalendarStyle.color(modeTextKey), cell.getModeLabel().getForeground(), "work mode"),
                () -> assertEquals(outline, border.getLineColor(), "outline"));
    }

    private static void assertSwatch(JLabel entry, String text, Color fill, Color outline) {
        SwatchIcon swatch = onEdt(() -> (SwatchIcon) entry.getIcon());
        assertAll(text,
                () -> assertEquals(text, onEdt(entry::getText)),
                () -> assertEquals(fill, swatch.getFill(), "fill"),
                () -> assertEquals(outline, swatch.getOutline(), "outline"));
    }

    /** Listener counts of the components a theme change updates. */
    private int[] listenerCounts() {
        return onEdt(() -> {
            List<Integer> counts = new ArrayList<>();
            List<javax.swing.AbstractButton> buttons = new ArrayList<>(List.of(panel.getGenerateButton(),
                    panel.getResetButton(), panel.getTodayButton(), panel.getPreviousMonthButton(),
                    panel.getNextMonthButton(), panel.getMonthlyViewButton(), panel.getAnnualViewButton()));
            for (CompactMonthPanel month : panel.getAnnualCalendarPanel().getMonthPanels()) {
                buttons.add(month.getHeadingButton());
            }
            for (javax.swing.AbstractButton button : buttons) {
                counts.add(button.getActionListeners().length);
                counts.add(button.getMouseListeners().length);
            }
            for (JSpinner spinner : List.of(panel.getRemoteWeeksSpinner(), panel.getOnSiteWeeksSpinner())) {
                counts.add(spinner.getChangeListeners().length);
                counts.add(textField(spinner).getPropertyChangeListeners().length);
            }
            JComponent grid = panel.getCalendarPanel().getGrid();
            counts.add(grid.getMouseListeners().length);
            counts.add(grid.getMouseMotionListeners().length);
            counts.add(grid.getFocusListeners().length);
            for (DayCell cell : panel.getCalendarPanel().getCells()) {
                for (JComponent component : cell.getInteractiveComponents()) {
                    counts.add(component.getMouseListeners().length);
                    counts.add(component.getMouseMotionListeners().length);
                }
            }
            return counts.stream().mapToInt(Integer::intValue).toArray();
        });
    }
}
