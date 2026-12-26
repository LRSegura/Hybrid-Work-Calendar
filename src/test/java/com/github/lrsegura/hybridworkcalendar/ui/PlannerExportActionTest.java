package com.github.lrsegura.hybridworkcalendar.ui;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static com.github.lrsegura.hybridworkcalendar.ui.SwingTestSupport.onEdt;
import static com.github.lrsegura.hybridworkcalendar.ui.SwingTestSupport.waitOnEdtUntil;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;

import com.github.lrsegura.hybridworkcalendar.config.ApplicationConfigStore;
import com.github.lrsegura.hybridworkcalendar.config.ConfigLoadResult;
import com.github.lrsegura.hybridworkcalendar.export.CalendarExportRequest;
import com.github.lrsegura.hybridworkcalendar.export.EventCategory;
import com.github.lrsegura.hybridworkcalendar.export.ExportScope;
import com.github.lrsegura.hybridworkcalendar.export.ICalendarExporter;
import com.github.lrsegura.hybridworkcalendar.export.ICalendarReader;
import com.github.lrsegura.hybridworkcalendar.export.PdfCalendarExporter;
import com.github.lrsegura.hybridworkcalendar.export.WorkdayFilter;
import com.github.lrsegura.hybridworkcalendar.i18n.ApplicationLanguage;
import com.github.lrsegura.hybridworkcalendar.i18n.Messages;

/** VP-13: what both exports start from with the planner, and that it is captured before any dialog. */
@ExtendWith(FlatLafExtension.class)
class PlannerExportActionTest {

    private static final Clock CLOCK = Clock.fixed(Instant.parse("2027-01-13T12:00:00Z"), ZoneOffset.UTC);
    private static final String NO_CYCLE = "schemaVersion=2\nscheduleType=WEEKLY\nremoteWeeks=3\nonSiteWeeks=1\nreferenceWeekStart=\n";
    private static final String CYCLE = NO_CYCLE.replace("Start=", "Start=2027-01-17");
    private static final String PLAN = "vacation.start=2027-01-11\nvacation.days=5\nholiday.2027-01-20=Sample\n";

    @TempDir
    Path temporaryDirectory;

    private final ManualExecutor executor = new ManualExecutor();
    private final ScriptedICalendarDialogs dialogs = new ScriptedICalendarDialogs();
    private final ScriptedExportDialogs pdfDialogs = new ScriptedExportDialogs();
    private MainPanel panel;
    private PdfExportAction pdf;
    private ICalendarExportAction iCalendar;

    private void open(String content) throws IOException {
        Path file = temporaryDirectory.resolve("config.properties");
        Files.writeString(file, content, StandardCharsets.ISO_8859_1);
        ApplicationConfigStore store = new ApplicationConfigStore(file);
        ConfigLoadResult loaded = store.load();
        onEdt(() -> {
            panel = new MainPanel(CLOCK, store, loaded, executor, Messages.english());
            ExportGuard guard = new ExportGuard();
            pdf = new PdfExportAction(panel::exportRequest, pdfDialogs, new PdfCalendarExporter()::export, executor, guard,
                    panel::showExportSucceeded, panel::showExportFailed);
            iCalendar = new ICalendarExportAction(panel::exportSnapshot, dialogs, new ICalendarExporter(CLOCK)::export,
                    executor, guard, panel::showExportSucceeded, panel::showExportFailed);
            panel.setExportableListener(guard::refresh);
        });
    }

    private void plan(LocalDate start) {
        onEdt(() -> {
            panel.getModeButton(PlanningMode.VACATION_PLANNER).doClick(0);
            panel.getPlanner().chooseDate(start);
        });
    }

    @Test
    @DisplayName("Without a cycle, PDF is available only where the period shows something, iCalendar with any source")
    void eligibility() throws IOException {
        open(NO_CYCLE + PLAN);
        assertTrue(onEdt(pdf::isEnabled));
        onEdt(() -> panel.getNextMonthButton().doClick(0));
        assertAll(
                () -> assertFalse(onEdt(pdf::isEnabled), "February has nothing"),
                () -> assertTrue(onEdt(iCalendar::isEnabled)));
        onEdt(() -> panel.getAnnualViewButton().doClick(0));
        assertTrue(onEdt(pdf::isEnabled), "the year has the plan");
        open(NO_CYCLE);
        assertAll(() -> assertFalse(onEdt(pdf::isEnabled)), () -> assertFalse(onEdt(iCalendar::isEnabled)));
        plan(LocalDate.of(2027, 1, 11));
        assertAll(() -> assertTrue(onEdt(pdf::isEnabled)), () -> assertTrue(onEdt(iCalendar::isEnabled)));
    }

    @Test
    @DisplayName("Work Schedule exports the saved plan, the planner its simulation, and an invalid one not at all")
    void source() throws IOException {
        open(CYCLE + PLAN);
        CalendarExportRequest saved = onEdt(panel::exportRequest).orElseThrow();
        plan(LocalDate.of(2027, 1, 4));
        CalendarExportRequest simulation = onEdt(panel::exportRequest).orElseThrow();
        onEdt(() -> panel.getPlanner().getState().setDraftDays(null));
        CalendarExportRequest invalid = onEdt(panel::exportRequest).orElseThrow();
        assertAll(
                () -> assertEquals(LocalDate.of(2027, 1, 11), saved.getOverlay().vacation().orElseThrow().start()),
                () -> assertFalse(saved.isSimulation()),
                () -> assertEquals(LocalDate.of(2027, 1, 4), simulation.getOverlay().vacation().orElseThrow().start()),
                () -> assertTrue(simulation.isSimulation()),
                () -> assertTrue(invalid.getOverlay().vacation().isEmpty()),
                () -> assertFalse(invalid.isSimulation()));
    }

    @Test
    @DisplayName("Options: the workdays only from Work Schedule, the vacation and holidays from the planner or without a cycle")
    void defaultOptions() throws IOException {
        open(CYCLE + PLAN);
        assertEquals(Set.of(EventCategory.WORK_SCHEDULE), onEdt(panel::exportSnapshot).orElseThrow().defaultOptions().categories());
        plan(LocalDate.of(2027, 1, 4));
        ICalendarExportAction.Snapshot snapshot = onEdt(panel::exportSnapshot).orElseThrow();
        assertEquals(Set.of(EventCategory.VACATION, EventCategory.HOLIDAYS), snapshot.defaultOptions().categories());
        ICalendarOptionsPanel options = onEdt(() -> new ICalendarOptionsPanel(snapshot, snapshot.defaultOptions(),
                chosen -> { }, () -> { }));
        onEdt(() -> {
            assertAll(
                    () -> assertEquals("Vacation days (unsaved simulation)", options.getCategoryButton(EventCategory.VACATION).getText()),
                    () -> assertFalse(options.getFilterButton(WorkdayFilter.ON_SITE_ONLY).isEnabled(), "no workdays"));
            options.getCategoryButton(EventCategory.VACATION).doClick(0);
            options.getCategoryButton(EventCategory.HOLIDAYS).doClick(0);
            assertFalse(options.getExportButton().isEnabled(), "nothing chosen");
            options.getCategoryButton(EventCategory.WORK_SCHEDULE).doClick(0);
            assertAll(
                    () -> assertTrue(options.getFilterButton(WorkdayFilter.ON_SITE_ONLY).isEnabled()),
                    () -> assertEquals(Set.of(EventCategory.WORK_SCHEDULE), options.getSelectedOptions().categories()));
        });
        open(NO_CYCLE + PLAN);
        ICalendarExportAction.Snapshot noCycle = onEdt(panel::exportSnapshot).orElseThrow();
        ICalendarOptionsPanel disabled = onEdt(() -> new ICalendarOptionsPanel(noCycle, noCycle.defaultOptions(),
                chosen -> { }, () -> { }));
        assertAll(
                () -> assertEquals(Set.of(EventCategory.VACATION, EventCategory.HOLIDAYS), noCycle.defaultOptions().categories()),
                () -> assertFalse(onEdt(() -> disabled.getCategoryButton(EventCategory.WORK_SCHEDULE).isEnabled())));
    }

    @Test
    @DisplayName("What changes after the export starts does not change the file, and exporting a simulation saves nothing")
    void captured() throws IOException {
        open(CYCLE + PLAN);
        plan(LocalDate.of(2027, 1, 4));
        Path file = temporaryDirectory.resolve("plan.ics");
        dialogs.confirmOptions().whileChoosingOptions(() -> {
            panel.getPlanner().chooseDate(LocalDate.of(2027, 3, 1));
            panel.applyLanguage(Messages.of(ApplicationLanguage.SPANISH));
        });
        dialogs.files().choose(file);
        onEdt(iCalendar::start);
        onEdt(() -> panel.getModeButton(PlanningMode.WORK_SCHEDULE).doClick(0));
        executor.runAll();
        waitOnEdtUntil(() -> !iCalendar.isBusy(), "the export finishes");
        ICalendarReader exported = ICalendarReader.read(Files.readAllBytes(file));
        assertAll(
                () -> assertEquals(List.of(4, 5, 6, 7, 8, 20), exported.startDates().stream().map(LocalDate::getDayOfMonth).toList()),
                () -> assertEquals("Vacation", ICalendarReader.value(exported.events().getFirst(), "SUMMARY")),
                () -> assertTrue(onEdt(panel::getStatusText).startsWith("Se exportaron 6 eventos de enero de 2027")),
                () -> assertEquals(CYCLE + PLAN, Files.readString(temporaryDirectory.resolve("config.properties"))));
    }

    @Test
    @DisplayName("A choice without events is explained with what was chosen kept, and creates no file")
    void noEvents() throws IOException {
        open(CYCLE + PLAN);
        plan(LocalDate.of(2027, 1, 4));
        onEdt(() -> panel.getNextMonthButton().doClick(0));
        ICalendarExportAction.Options vacation = new ICalendarExportAction.Options(ExportScope.MONTH,
                WorkdayFilter.ON_SITE_ONLY, Set.of(EventCategory.VACATION));
        dialogs.chooseOptions(vacation);
        onEdt(iCalendar::start);
        assertAll(
                () -> assertEquals(List.of("Nothing to export in February 2027 with this choice. Choose another period or "
                        + "include something else."), dialogs.information()),
                () -> assertEquals(vacation, dialogs.shownOptions().getLast().initial()),
                () -> assertEquals(0, executor.pendingCount()));
    }
}
