package com.github.lrsegura.hybridworkcalendar.ui;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static com.github.lrsegura.hybridworkcalendar.ui.SwingTestSupport.onEdt;

import java.awt.event.KeyEvent;
import java.io.IOException;
import java.net.URI;
import java.nio.file.AccessDeniedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.Year;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Properties;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;

import com.github.lrsegura.hybridworkcalendar.domain.Horizons;
import com.github.lrsegura.hybridworkcalendar.domain.WorkSchedule;
import com.github.lrsegura.hybridworkcalendar.export.CalendarExportRequest;
import com.github.lrsegura.hybridworkcalendar.export.ExportFiles;
import com.github.lrsegura.hybridworkcalendar.export.ExportScope;
import com.github.lrsegura.hybridworkcalendar.export.WorkdayFilter;
import com.github.lrsegura.hybridworkcalendar.i18n.ApplicationLanguage;
import com.github.lrsegura.hybridworkcalendar.i18n.LocalizedMessage;
import com.github.lrsegura.hybridworkcalendar.i18n.Messages;
import com.github.lrsegura.hybridworkcalendar.info.ApplicationInfo;
import com.github.lrsegura.hybridworkcalendar.info.SystemInformation;

/**
 * The dialogs in Spanish (RF-16): the export dialogs speak the language the export began in, and
 * the About dialog the language shown when it opens. No real dialog is opened: the dialogs are
 * scripted, and the panels are tested headless.
 */
@ExtendWith(FlatLafExtension.class)
class LocalizedDialogsTest {

    private static final Messages SPANISH = Messages.of(ApplicationLanguage.SPANISH);
    private static final WorkSchedule WEEKLY_3X1 = new WorkSchedule(LocalDate.of(2026, 12, 13), 3, 1);

    @TempDir
    Path folder;

    @Nested
    @DisplayName("Export dialogs")
    class Exports {

        @Test
        @DisplayName("A refused name, a missing folder and a folder are explained in the export's language")
        void destinationProblems() throws IOException {
            Path existingFolder = Files.createDirectory(folder.resolve("carpeta.pdf"));
            ScriptedExportDialogs dialogs = new ScriptedExportDialogs()
                    .choose(folder.resolve("calendario.txt"))
                    .choose(folder.resolve("no-existe").resolve("calendario.pdf"))
                    .choose(existingFolder)
                    .cancel();
            assertNull(onEdt(() -> ExportDestinations.choose(dialogs, Path.of("calendario-laboral-2026-12.pdf"),
                    ExportFiles::withPdfExtension, "export.pdf.document", SPANISH)));
            List<String> problems = dialogs.problems();
            assertAll(
                    () -> assertEquals(3, problems.size()),
                    () -> assertEquals("«calendario.txt» no es un nombre de archivo PDF. Usa un nombre que termine en "
                            + ".pdf, como «calendario.pdf».", problems.get(0)),
                    () -> assertEquals("La carpeta " + folder.resolve("no-existe") + " no existe. Elige una carpeta "
                            + "existente.", problems.get(1)),
                    () -> assertEquals(existingFolder + " es una carpeta. Elige un nombre de archivo para el documento PDF.",
                            problems.get(2)));
        }

        @Test
        @DisplayName("A PDF export opens its dialogs in the language it began in")
        void pdfDialogsInExportLanguage() {
            RecordingDialogs dialogs = new RecordingDialogs();
            dialogs.scripted.choose(folder.resolve("calendario.txt")).cancel();
            CalendarExportRequest request = CalendarExportRequest.forMonth(YearMonth.of(2026, 12), WEEKLY_3X1, Horizons.EVERYTHING)
                    .inLanguage(ApplicationLanguage.SPANISH);
            PdfExportAction action = onEdt(() -> new PdfExportAction(() -> Optional.of(request), dialogs,
                    (exported, file, replace) -> {
                        throw new AssertionError("nothing is exported");
                    }, Runnable::run, message -> {
                    }, message -> {
                    }));
            onEdt(action::start);
            assertAll(
                    () -> assertEquals(List.of(ApplicationLanguage.SPANISH), dialogs.languages),
                    () -> assertTrue(dialogs.scripted.problems().getFirst().startsWith("«calendario.txt» no es"),
                            () -> dialogs.scripted.problems().getFirst()),
                    () -> assertEquals(List.of(Path.of("calendario-laboral-2026-12.pdf")),
                            dialogs.scripted.suggestions().subList(0, 1), "the file name is suggested in the language of the export"));
        }

        @Test
        @DisplayName("A temporary file left behind is mentioned in the language shown")
        void cleanupNote() {
            Path temporary = folder.resolve(".hybrid-work-calendar-123.tmp");
            ExportFiles.Publication publication = new ExportFiles.Publication(folder.resolve("a.pdf"),
                    Optional.of(new ExportFiles.CleanupFailure(temporary, new AccessDeniedException(temporary.toString()))));
            LocalizedMessage message = ExportDestinations.withCleanupNote(LocalizedMessage.of("export.pdf.success",
                    com.github.lrsegura.hybridworkcalendar.i18n.LocalizedValue.monthInSentence(YearMonth.of(2026, 12)),
                    folder.resolve("a.pdf")), publication);
            assertAll(
                    () -> assertEquals("Se exportó diciembre de 2026 a " + folder.resolve("a.pdf") + ". No se pudo eliminar su "
                            + "archivo temporal " + temporary + " (permiso denegado); puedes borrarlo.", SPANISH.render(message)),
                    () -> assertEquals("Exported December 2026 to " + folder.resolve("a.pdf") + ". Its temporary file "
                            + temporary + " could not be removed (permission denied); you can delete it.",
                            Messages.english().render(message)));
        }

        @Test
        @DisplayName("The iCalendar options show the cursor's periods, the filters and the buttons in Spanish")
        void iCalendarOptions() {
            ICalendarExportAction.Snapshot snapshot = new ICalendarExportAction.Snapshot(WEEKLY_3X1, YearMonth.of(2026, 12),
                    CalendarView.MONTHLY, ApplicationLanguage.SPANISH, Horizons.EVERYTHING);
            ICalendarOptionsPanel panel = onEdt(() -> new ICalendarOptionsPanel(snapshot, snapshot.defaultOptions(),
                    options -> {
                    }, () -> {
                    }));
            onEdt(() -> assertAll(
                    () -> assertEquals("Mes \u2014 diciembre de 2026", panel.getPeriodButton(ExportScope.MONTH).getText()),
                    () -> assertEquals(KeyEvent.VK_M, panel.getPeriodButton(ExportScope.MONTH).getMnemonic()),
                    () -> assertEquals("Año \u2014 2026", panel.getPeriodButton(ExportScope.YEAR).getText()),
                    () -> assertEquals(KeyEvent.VK_A, panel.getPeriodButton(ExportScope.YEAR).getMnemonic()),
                    () -> assertEquals("Solo días presenciales", panel.getFilterButton(WorkdayFilter.ON_SITE_ONLY).getText()),
                    () -> assertEquals(KeyEvent.VK_S, panel.getFilterButton(WorkdayFilter.ON_SITE_ONLY).getMnemonic()),
                    () -> assertEquals("Solo días remotos", panel.getFilterButton(WorkdayFilter.REMOTE_ONLY).getText()),
                    () -> assertEquals("Días presenciales y remotos",
                            panel.getFilterButton(WorkdayFilter.ON_SITE_AND_REMOTE).getText()),
                    () -> assertEquals(KeyEvent.VK_D, panel.getFilterButton(WorkdayFilter.ON_SITE_AND_REMOTE).getMnemonic()),
                    () -> assertEquals("Exportar...", panel.getExportButton().getText()),
                    () -> assertEquals(KeyEvent.VK_E, panel.getExportButton().getMnemonic()),
                    () -> assertEquals("Cancelar", panel.getCancelButton().getText()),
                    () -> assertEquals("calendario-laboral-2026-12.ics", panel.getFileNameLabel().getText()),
                    () -> assertEquals("Nombre de archivo sugerido",
                            panel.getFileNameLabel().getAccessibleContext().getAccessibleName())));
        }

        @Test
        @DisplayName("No matching workdays and an unsupported year are explained in the export's language")
        void iCalendarMessages() {
            // One remote week after 52 on-site weeks: December 2026 has no remote day.
            WorkSchedule onSite = new WorkSchedule(LocalDate.of(2026, 11, 29), 1, 52);
            ScriptedICalendarDialogs dialogs = new ScriptedICalendarDialogs()
                    .chooseOptions(new ICalendarExportAction.Options(ExportScope.MONTH, WorkdayFilter.REMOTE_ONLY))
                    .cancelOptions();
            ICalendarExportAction action = onEdt(() -> new ICalendarExportAction(
                    () -> Optional.of(new ICalendarExportAction.Snapshot(onSite, YearMonth.of(2026, 12), CalendarView.MONTHLY,
                            ApplicationLanguage.SPANISH, Horizons.EVERYTHING)), dialogs, (request, file, replace) -> {
                                throw new AssertionError("nothing is exported");
                            }, Runnable::run, new ExportGuard(), message -> {
                            }, message -> {
                            }));
            onEdt(action::start);

            ScriptedICalendarDialogs farDialogs = new ScriptedICalendarDialogs()
                    .chooseOptions(new ICalendarExportAction.Options(ExportScope.YEAR, WorkdayFilter.ON_SITE_ONLY))
                    .cancelOptions();
            ICalendarExportAction farAction = onEdt(() -> new ICalendarExportAction(
                    () -> Optional.of(new ICalendarExportAction.Snapshot(WEEKLY_3X1, YearMonth.of(10000, 1),
                            CalendarView.ANNUAL, ApplicationLanguage.SPANISH, Horizons.EVERYTHING)), farDialogs, (request, file, replace) -> {
                                throw new AssertionError("nothing is exported");
                            }, Runnable::run, new ExportGuard(), message -> {
                            }, message -> {
                            }));
            onEdt(farAction::start);
            assertAll(
                    () -> assertEquals(List.of("No hay días laborables que coincidan en diciembre de 2026. Elige otro "
                            + "período u otro filtro de días laborables."), dialogs.information()),
                    () -> assertEquals(List.of("+10000 no se puede exportar a iCalendar, que solo admite fechas de los "
                            + "años 0001 a 9999. Elige otro período."), farDialogs.files().problems()));
        }
    }

    @Nested
    @DisplayName("About")
    class About {

        private static final SystemInformation SYSTEM = new SystemInformation("25.0.1", "Linux 6.8.0", "amd64");

        private final List<String> copied = new ArrayList<>();
        private final List<URI> opened = new ArrayList<>();

        private AboutPanel spanish(ApplicationInfo info, AboutPanel.ClipboardWriter clipboard, AboutPanel.LinkOpener opener) {
            return onEdt(() -> new AboutPanel(info, SYSTEM, List.of(), opener, Runnable::run, clipboard, () -> {
            }, SPANISH));
        }

        @Test
        @DisplayName("Every label is in Spanish; the name, author, copyright and license name stay as they are")
        void labels() {
            AboutPanel panel = spanish(info("1.2.0-SNAPSHOT"), copied::add, opened::add);
            onEdt(() -> assertAll(
                    () -> assertEquals("Hybrid Work Calendar", panel.getNameLabel().getText()),
                    () -> assertEquals("Versión 1.2.0-SNAPSHOT", panel.getVersionLabel().getText()),
                    () -> assertTrue(panel.getDevelopmentLabel().isVisible()),
                    () -> assertEquals("Versión de desarrollo", panel.getDevelopmentLabel().getText()),
                    () -> assertEquals(SPANISH.text("about.description"), panel.getDescriptionLabel().getText()),
                    () -> assertEquals("Desarrollado por Luis Rafael Segura", panel.getAuthorLabel().getText()),
                    () -> assertEquals("Copyright \u00a9 2026 Luis Rafael Segura", panel.getCopyrightLabel().getText()),
                    () -> assertEquals("MIT License", panel.getLicenseLabel().getText()),
                    () -> assertEquals("GitHub", panel.getGitHubButton().getText()),
                    () -> assertEquals("Informar de un problema", panel.getIssueButton().getText()),
                    () -> assertEquals("Información del sistema", panel.getSystemSection().getHeader().getText()),
                    () -> assertEquals("Licencias de terceros", panel.getLicensesSection().getHeader().getText()),
                    () -> assertEquals("Contraída",
                            panel.getSystemSection().getHeader().getAccessibleContext().getAccessibleDescription()),
                    () -> assertEquals("Copiar información", panel.getCopyButton().getText()),
                    () -> assertEquals("Cerrar", panel.getCloseButton().getText())));
            onEdt(() -> panel.getSystemSection().setExpanded(true));
            assertEquals("Expandida",
                    onEdt(() -> panel.getSystemSection().getHeader().getAccessibleContext().getAccessibleDescription()));
        }

        @Test
        @DisplayName("The copied information is in Spanish, with the same facts and nothing personal")
        void copiedReport() {
            AboutPanel panel = spanish(info("1.2.0-SNAPSHOT"), copied::add, opened::add);
            onEdt(() -> panel.getCopyButton().doClick(0));
            assertAll(
                    () -> assertEquals(List.of("Hybrid Work Calendar\n"
                            + "Versión de la aplicación: 1.2.0-SNAPSHOT\n"
                            + "Versión de Java: 25.0.1\n"
                            + "Sistema operativo: Linux 6.8.0\n"
                            + "Arquitectura: amd64\n"
                            + "Versión de FlatLaf: 3.8\n"), copied),
                    () -> assertFalse(copied.getFirst().contains(System.getProperty("user.home"))),
                    () -> assertFalse(copied.getFirst().contains(System.getProperty("user.name"))),
                    () -> assertEquals("Se copió la información del sistema al portapapeles.",
                            onEdt(() -> panel.getMessageArea().getText())));
        }

        @Test
        @DisplayName("An unknown version is shown and copied as Desconocido")
        void unknownVersion() {
            AboutPanel panel = spanish(info(""), copied::add, opened::add);
            onEdt(() -> panel.getCopyButton().doClick(0));
            assertAll(
                    () -> assertEquals("Versión Desconocido", onEdt(() -> panel.getVersionLabel().getText())),
                    () -> assertFalse(onEdt(() -> panel.getDevelopmentLabel().isVisible())),
                    () -> assertTrue(copied.getFirst().contains("Versión de la aplicación: Desconocido\n"), copied::toString));
        }

        @Test
        @DisplayName("Clipboard and browser failures are explained in Spanish")
        void failures() {
            // Headless, the system clipboard is not available: the production adapter says why.
            AboutPanel noClipboard = spanish(info("1.2.0"), AboutPanel::copyToSystemClipboard, address -> {
                throw new UnsupportedOperationException("browsing is not supported");
            });
            onEdt(() -> noClipboard.getCopyButton().doClick(0));
            String copyFailure = onEdt(() -> noClipboard.getMessageArea().getText());
            onEdt(() -> noClipboard.getGitHubButton().doClick(0));
            String browserFailure = onEdt(() -> noClipboard.getMessageArea().getText());
            assertAll(
                    () -> assertTrue(copyFailure.startsWith("No se pudo copiar la información del sistema (no hay ningún "
                            + "portapapeles disponible). Selecciona el texto de abajo y cópialo:\n"), copyFailure),
                    () -> assertTrue(copyFailure.contains("Versión de la aplicación: 1.2.0"), copyFailure),
                    () -> assertEquals("Este sistema no puede abrir un navegador web desde la aplicación. Abre esta "
                            + "dirección en tu navegador:\nhttps://github.com/LRSegura/Hybrid-Work-Calendar", browserFailure));
        }

        private static ApplicationInfo info(String version) {
            Properties properties = new Properties();
            properties.setProperty("application.name", "Hybrid Work Calendar");
            properties.setProperty("application.version", version);
            properties.setProperty("application.url", "https://github.com/LRSegura/Hybrid-Work-Calendar");
            properties.setProperty("flatlaf.version", "3.8");
            return ApplicationInfo.of(properties);
        }
    }

    /** Scripted file dialogs that record the language each export gives them. */
    private static final class RecordingDialogs implements PdfExportAction.Dialogs {

        final ScriptedExportDialogs scripted = new ScriptedExportDialogs();
        final List<ApplicationLanguage> languages = new ArrayList<>();

        @Override
        public void useLanguage(Messages messages) {
            languages.add(messages.getLanguage());
        }

        @Override
        public Path chooseDestination(Path suggested) {
            return scripted.chooseDestination(suggested);
        }

        @Override
        public boolean confirmReplace(Path file) {
            return scripted.confirmReplace(file);
        }

        @Override
        public void showProblem(String message) {
            scripted.showProblem(message);
        }
    }
}
