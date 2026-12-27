package com.github.lrsegura.hybridworkcalendar.ui;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static com.github.lrsegura.hybridworkcalendar.ui.SwingTestSupport.onEdt;

import java.awt.Component;
import java.awt.Container;
import java.awt.event.ActionEvent;
import java.awt.event.KeyEvent;
import java.io.IOException;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

import javax.swing.AbstractButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.KeyStroke;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import com.github.lrsegura.hybridworkcalendar.domain.CompanyDayOff;
import com.github.lrsegura.hybridworkcalendar.domain.DayCategory;
import com.github.lrsegura.hybridworkcalendar.domain.Holiday;
import com.github.lrsegura.hybridworkcalendar.domain.HolidayCalendar;
import com.github.lrsegura.hybridworkcalendar.domain.RegisteredDay;
import com.github.lrsegura.hybridworkcalendar.i18n.ApplicationLanguage;
import com.github.lrsegura.hybridworkcalendar.i18n.Localizable;
import com.github.lrsegura.hybridworkcalendar.i18n.LocalizedMessage;
import com.github.lrsegura.hybridworkcalendar.i18n.Messages;
import com.github.lrsegura.hybridworkcalendar.imports.CalendarImporter;
import com.github.lrsegura.hybridworkcalendar.imports.ImportAnalysis;
import com.github.lrsegura.hybridworkcalendar.imports.ImportSource;

/** RF-21: the content of the import dialog. The test decides when an analysis ends, or whether it does. */
@ExtendWith(FlatLafExtension.class)
class ImportPanelTest {

    private static final String TEXT = calendar("20270501|Sample", "20270502|Kept", "20270503|One", "20270503|Two",
            "20270504|" + "x".repeat(121), "20280101|Later");

    private record Request(ImportSource source, int first, int last, BooleanSupplier cancelled,
            Consumer<ImportAnalysis> onAnalyzed, Consumer<Localizable> onFailed) {

        void finish() {
            try {
                ImportAnalysis read = new CalendarImporter().analyze(source, first, last, () -> false);
                onEdt(() -> onAnalyzed.accept(read));
            } catch (IOException exception) {
                throw new AssertionError(exception);
            }
        }
    }

    private final List<Request> requests = new ArrayList<>();
    private final List<List<RegisteredDay>> imported = new ArrayList<>();
    private Path chosen;
    private int cancelled;

    private static String calendar(String... days) {
        StringBuilder text = new StringBuilder("BEGIN:VCALENDAR\n");
        for (String day : days) {
            String[] parts = day.split("\\|");
            text.append("BEGIN:VEVENT\nDTSTART;VALUE=DATE:").append(parts[0]).append("\nSUMMARY:").append(parts[1]).append("\nEND:VEVENT\n");
        }
        return text.append("BEGIN:VEVENT\nDTSTART:20270601T090000Z\nSUMMARY:Meeting\nEND:VEVENT\nEND:VCALENDAR\n").toString();
    }

    private ImportPanel create(ApplicationLanguage language) {
        HolidayCalendar registered = HolidayCalendar.of(List.of(new Holiday(LocalDate.of(2027, 5, 2), "Mine"),
                new CompanyDayOff(LocalDate.of(2027, 5, 1), "Closing")));
        return onEdt(() -> new ImportPanel(Messages.of(language), DayCategory.PUBLIC_HOLIDAY, registered, 2027,
                (source, first, last, stop, onAnalyzed, onFailed) -> requests.add(new Request(source, first, last, stop, onAnalyzed, onFailed)),
                () -> chosen, imported::add, () -> cancelled++));
    }

    private ImportPanel previewed(ApplicationLanguage language) {
        ImportPanel panel = create(language);
        onEdt(() -> {
            panel.getSourceButton(ImportPanel.SourceKind.TEXT).doClick(0);
            panel.getTextArea().setText(TEXT);
            panel.getPreviewButton().doClick(0);
        });
        requests.getLast().finish();
        return panel;
    }

    private ImportPanel previewed(DayCategory category, int lastYear, String text) {
        ImportPanel panel = create(ApplicationLanguage.ENGLISH);
        onEdt(() -> {
            panel.getCategoryButton(category).setSelected(true);
            panel.getSourceButton(ImportPanel.SourceKind.FILE).setSelected(true);
            panel.getLastYearField().setText(String.valueOf(lastYear));
            chosen = Path.of("sample.ics");
            panel.getChooseButton().doClick(0);
            panel.getPreviewButton().doClick(0);
        });
        Request asked = requests.removeLast();
        // Read as text, so that no test needs a file.
        requests.add(new Request(new ImportSource.PastedText(text), asked.first(), asked.last(), asked.cancelled(),
                asked.onAnalyzed(), asked.onFailed()));
        requests.getLast().finish();
        return panel;
    }

    @ParameterizedTest
    @EnumSource(DayCategory.class)
    @DisplayName("A valid name beside one that is not is left to the user: no button selects it, and Import gives one day")
    void ambiguous(DayCategory category) {
        ImportPanel panel = previewed(category, 2027,
                calendar("20271223|Company event", "20271223|" + "x".repeat(121), "20271224|Other"));
        onEdt(() -> {
            panel.getClearButton().doClick(0);
            panel.getSelectAllButton().doClick(0);
            assertAll(
                    () -> assertEquals(false, panel.getTable().getValueAt(0, 0)),
                    () -> assertEquals("Several names: choose one", panel.getTable().getValueAt(0, 3)),
                    () -> assertFalse(panel.getTable().isCellEditable(1, 0)),
                    () -> assertEquals("Correct the name: too long", panel.getTable().getValueAt(1, 3)),
                    () -> assertEquals(true, panel.getTable().getValueAt(2, 0)));
            panel.getTable().setValueAt(true, 0, 0);
            panel.getImportButton().doClick(0);
            assertEquals(List.of(List.of(RegisteredDay.of(category, LocalDate.of(2027, 12, 23), "Company event"),
                    RegisteredDay.of(category, LocalDate.of(2027, 12, 24), "Other"))), imported);
        });
    }

    @Test
    @DisplayName("Opening the editor of a name and leaving it imports nothing; only typing or Enter corrects the name")
    void untouchedEditor() {
        ImportPanel panel = previewed(DayCategory.PUBLIC_HOLIDAY, 2027,
                calendar("20271223|\\nCompany closure\\n", "20271224|" + "x".repeat(500)));
        onEdt(() -> {
            JTable table = panel.getTable();
            assertAll(
                    () -> assertEquals("Company closure", table.getValueAt(0, 2)),
                    () -> assertEquals("Correct the name: line breaks or similar", table.getValueAt(0, 3)),
                    () -> assertFalse(panel.getSelectAllButton().isEnabled()));
            for (int row = 0; row < 2; row++) {
                assertTrue(table.editCellAt(row, 2));
                assertTrue(table.getCellEditor().stopCellEditing());
                assertTrue(table.editCellAt(row, 2));
                panel.getImportButton().doClick(0);
                assertFalse(panel.getImportButton().isEnabled());
            }
            // Enter accepts what is shown, unless it is only the beginning of the name.
            assertTrue(table.editCellAt(1, 2));
            ((JTextField) table.getEditorComponent()).postActionEvent();
            assertAll(
                    () -> assertFalse(table.isEditing()),
                    () -> assertFalse(panel.getImportButton().isEnabled()),
                    () -> assertTrue(panel.getMessageText().contains("120"), panel.getMessageText()));
            assertTrue(table.editCellAt(0, 2));
            ((JTextField) table.getEditorComponent()).postActionEvent();
            assertTrue(table.editCellAt(1, 2));
            ((JTextField) table.getEditorComponent()).setText("Typed");
            panel.getImportButton().doClick(0);
        });
        assertEquals(List.of(List.of(new Holiday(LocalDate.of(2027, 12, 23), "Company closure"),
                new Holiday(LocalDate.of(2027, 12, 24), "Typed"))), imported);
    }

    @Test
    @DisplayName("A name of 450,000 characters on 3,653 dates gives the table short texts only, and can be corrected and cleared")
    void hugeName() {
        ImportPanel panel = previewed(DayCategory.COMPANY_DAY_OFF, 2036, "BEGIN:VCALENDAR\nBEGIN:VEVENT\nDTSTART;VALUE=DATE:20270101\n"
                + "DTEND;VALUE=DATE:20370101\nSUMMARY:" + "\uD83D\uDE00".repeat(450_000) + "\nEND:VEVENT\nEND:VCALENDAR\n");
        onEdt(() -> {
            JTable table = panel.getTable();
            assertEquals(3_653, table.getRowCount());
            Object shown = table.getValueAt(0, 2);
            for (int row = 0; row < table.getRowCount(); row++) {
                assertEquals(false, table.getValueAt(row, 0));
                assertSame(shown, table.getValueAt(row, 2), "prepared once");
            }
            assertEquals(241, ((String) shown).length());
            assertFalse(panel.getImportButton().isEnabled());
            assertTrue(table.editCellAt(9, 2));
            assertEquals(shown, ((JTextField) table.getEditorComponent()).getText());
            table.getCellEditor().cancelCellEditing();
            table.setValueAt("Short", 9, 2);
            // 2027-05-01 is registered in this category.
            assertEquals("Already registered as “Closing”, which stays", table.getValueAt(120, 3));
            panel.getImportButton().doClick(0);
            assertEquals(3_652, imported.getFirst().size());
            panel.getClearButton().doClick(0);
            assertFalse(panel.getImportButton().isEnabled());
        });
    }

    private static void act(JComponent component, Object action) {
        component.getActionMap().get(action).actionPerformed(new ActionEvent(component, ActionEvent.ACTION_PERFORMED, ""));
    }

    @Test
    @DisplayName("The preview tells dates from events, selects the new ones, and Import gives only the selected")
    void preview() {
        ImportPanel panel = previewed(ApplicationLanguage.ENGLISH);
        onEdt(() -> {
            String told = panel.getMessageText();
            assertAll(
                    () -> assertEquals(5, panel.getTable().getRowCount(), "one line for each name"),
                    () -> assertEquals("New (also a company day off: Closing)", panel.getTable().getValueAt(0, 3)),
                    () -> assertEquals("Already registered as “Mine”, which stays", panel.getTable().getValueAt(1, 3)),
                    () -> assertEquals("Several names: choose one", panel.getTable().getValueAt(2, 3)),
                    () -> assertTrue(told.startsWith("Dates in these years: 4. New: 1. Already registered: 0. Registered with another "
                            + "name: 1. With several names: 1. With a name to correct: 1."), told),
                    () -> assertTrue(told.contains("Events read: 7. Left out: 1."), told),
                    () -> assertTrue(told.contains("Left out, not marked as whole days (1): “Meeting” (line 26)."), told),
                    () -> assertTrue(told.contains("of events that do not repeat: 1."), told));
            panel.getTable().setValueAt(true, 3, 0);
            panel.getTable().setValueAt("Corrected", 4, 2);
            assertEquals(List.of(), imported);
            panel.getImportButton().doClick(0);
            assertEquals(List.of(List.of(new Holiday(LocalDate.of(2027, 5, 1), "Sample"), new Holiday(LocalDate.of(2027, 5, 3), "Two"),
                    new Holiday(LocalDate.of(2027, 5, 4), "Corrected"))), imported);
        });
    }

    @Test
    @DisplayName("Any change of the source, the years or the category discards the preview and its selection")
    void invalidated() {
        List<Consumer<ImportPanel>> changes = List.of(
                panel -> panel.getTextArea().append(" "),
                panel -> panel.getFirstYearField().setText("2026"),
                panel -> panel.getLastYearField().setText("2028"),
                panel -> panel.getCategoryButton(DayCategory.COMPANY_DAY_OFF).doClick(0),
                panel -> panel.getSourceButton(ImportPanel.SourceKind.FILE).doClick(0));
        for (Consumer<ImportPanel> change : changes) {
            ImportPanel panel = previewed(ApplicationLanguage.ENGLISH);
            onEdt(() -> {
                assertTrue(panel.getImportButton().isEnabled());
                change.accept(panel);
                assertAll(
                        () -> assertEquals(0, panel.getTable().getRowCount()),
                        () -> assertFalse(panel.getImportButton().isEnabled()),
                        () -> assertTrue(panel.getPreviewButton().isEnabled()),
                        () -> assertTrue(panel.getMessageText().startsWith("Choose what these days are")));
            });
        }
    }

    @Test
    @DisplayName("An outcome that arrives after a change, or after Cancel, is ignored, and its analysis is told to stop")
    void late() {
        ImportPanel panel = create(ApplicationLanguage.ENGLISH);
        onEdt(() -> {
            panel.getSourceButton(ImportPanel.SourceKind.TEXT).doClick(0);
            panel.getTextArea().setText(TEXT);
            panel.getPreviewButton().doClick(0);
            assertFalse(panel.getPreviewButton().isEnabled(), "one at a time");
            panel.getTextArea().setText(calendar("20270701|Newer"));
            panel.getPreviewButton().doClick(0);
        });
        assertTrue(requests.getFirst().cancelled().getAsBoolean());
        assertFalse(requests.getLast().cancelled().getAsBoolean());
        requests.getLast().finish();
        requests.getFirst().finish();
        onEdt(() -> requests.getFirst().onFailed().accept(LocalizedMessage.of("import.problem.empty")));
        onEdt(() -> {
            assertEquals("Newer", panel.getTable().getValueAt(0, 2));
            panel.getPreviewButton().doClick(0);
            act(panel, panel.getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW).get(KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0)));
        });
        requests.getLast().finish();
        onEdt(() -> assertAll(
                () -> assertTrue(requests.getLast().cancelled().getAsBoolean()),
                () -> assertEquals(1, cancelled),
                () -> assertEquals(0, panel.getTable().getRowCount()),
                () -> assertEquals(List.of(), imported)));
    }

    @Test
    @DisplayName("Missing sources and years that cannot be used are explained without reading; a failure keeps the input")
    void problems() {
        ImportPanel panel = create(ApplicationLanguage.ENGLISH);
        onEdt(() -> {
            panel.getPreviewButton().doClick(0);
            assertEquals("Choose a file first.", panel.getMessageText());
            panel.getSourceButton(ImportPanel.SourceKind.TEXT).doClick(0);
            panel.getPreviewButton().doClick(0);
            assertEquals("Paste the text of a calendar first.", panel.getMessageText());
            panel.getTextArea().setText("nonsense");
            for (String[] years : new String[][] {{"", "2027", "Enter two years from 1 to 9999."}, {"0", "1", "Enter two years from 1 to 9999."},
                    {"2028", "2027", "The last year is before the first one."}, {"2027", "2037", "An import can take at most 10 years."}}) {
                panel.getFirstYearField().setText(years[0]);
                panel.getLastYearField().setText(years[1]);
                panel.getPreviewButton().doClick(0);
                assertEquals(years[2], panel.getMessageText());
            }
            assertEquals(List.of(), requests);
            panel.getLastYearField().setText("2036");
            panel.getPreviewButton().doClick(0);
            requests.getLast().onFailed().accept(LocalizedMessage.of("import.problem.notCalendar", 1));
            assertAll(
                    () -> assertEquals("The calendar cannot be imported: line 1 is not part of an iCalendar text.", panel.getMessageText()),
                    () -> assertEquals("nonsense", panel.getTextArea().getText()),
                    () -> assertTrue(panel.getPreviewButton().isEnabled()));
        });
    }

    @Test
    @DisplayName("A file is chosen, cancelling keeps the previous one, and nothing is read before Preview")
    void file() {
        ImportPanel panel = create(ApplicationLanguage.ENGLISH);
        onEdt(() -> {
            chosen = Path.of("sample.ics");
            panel.getChooseButton().doClick(0);
            chosen = null;
            panel.getChooseButton().doClick(0);
            assertEquals("sample.ics", panel.getFileField().getText());
            assertEquals(List.of(), requests);
            panel.getPreviewButton().doClick(0);
            assertEquals(new ImportSource.LocalFile(Path.of("sample.ics")), requests.getFirst().source());
        });
    }

    @Test
    @DisplayName("Keyboard: Space selects a line, the buttons select all and none, names from the calendar are not HTML")
    void keyboard() {
        ImportPanel panel = previewed(ApplicationLanguage.ENGLISH);
        onEdt(() -> {
            panel.getTable().setRowSelectionInterval(0, 0);
            Object space = panel.getTable().getInputMap(JComponent.WHEN_ANCESTOR_OF_FOCUSED_COMPONENT).get(KeyStroke.getKeyStroke(KeyEvent.VK_SPACE, 0));
            act(panel.getTable(), space);
            assertFalse(panel.getImportButton().isEnabled());
            panel.getSelectAllButton().doClick(0);
            assertTrue(panel.getImportButton().isEnabled());
            panel.getClearButton().doClick(0);
            assertFalse(panel.getImportButton().isEnabled());
            // A line that is already registered cannot be selected.
            panel.getTable().setRowSelectionInterval(1, 1);
            act(panel.getTable(), space);
            assertFalse(panel.getImportButton().isEnabled());
            panel.getTextArea().setText(calendar("20270501|<html><b>Bold</b>"));
            panel.getPreviewButton().doClick(0);
        });
        requests.getLast().finish();
        onEdt(() -> {
            JLabel cell = (JLabel) panel.getTable().prepareRenderer(panel.getTable().getCellRenderer(0, 2), 0, 2);
            assertEquals("<html><b>Bold</b>", cell.getText());
            assertEquals(null, cell.getClientProperty(javax.swing.plaf.basic.BasicHTML.propertyKey));
        });
    }

    @ParameterizedTest
    @EnumSource(ApplicationLanguage.class)
    @DisplayName("In both languages the mnemonics are letters of their labels, each once, and no button is cut")
    void languages(ApplicationLanguage language) {
        ImportPanel panel = previewed(language);
        HolidayManagerPanel manager = onEdt(() -> new HolidayManagerPanel(Messages.of(language), HolidayCalendar.empty(),
                LocalDate.of(2027, 9, 30), (edited, onSaved, onFailed) -> { }, (category, registered, year) -> List.of(), () -> { }));
        onEdt(() -> {
            for (JComponent content : List.of(panel, manager)) {
                content.setSize(content.getPreferredSize());
                layOut(content);
                Map<Integer, String> used = new HashMap<>();
                check(content, used);
                assertTrue(used.size() >= 6, used::toString);
            }
            for (int tab = 0; tab < 2; tab++) {
                String title = manager.getTabbedPane().getTitleAt(tab).toUpperCase(java.util.Locale.ROOT);
                assertTrue(title.indexOf(manager.getTabbedPane().getMnemonicAt(tab)) >= 0, title);
            }
        });
    }

    private static void layOut(Container container) {
        container.doLayout();
        for (Component child : container.getComponents()) {
            if (child instanceof Container inner) {
                layOut(inner);
            }
        }
    }

    private static void check(Container container, Map<Integer, String> used) {
        if (container instanceof HolidayManagerPanel manager) {
            for (int tab = 0; tab < 2; tab++) {
                String title = manager.getTabbedPane().getTitleAt(tab);
                assertEquals(null, used.put(manager.getTabbedPane().getMnemonicAt(tab), title), title);
            }
        }
        for (Component child : container.getComponents()) {
            if (child instanceof AbstractButton button && button.getText() != null && !button.getText().isEmpty()) {
                assertTrue(button.getWidth() >= button.getPreferredSize().width, button.getText() + " is cut");
                if (button.getMnemonic() != 0) {
                    assertTrue(button.getText().toUpperCase(java.util.Locale.ROOT).indexOf(button.getMnemonic()) >= 0, button.getText());
                    assertEquals(null, used.put(button.getMnemonic(), button.getText()), button.getText());
                }
            }
            if (child instanceof JLabel label && label.getDisplayedMnemonic() != 0) {
                assertEquals(null, used.put(label.getDisplayedMnemonic(), label.getText()), label.getText());
            }
            if (child instanceof Container inner) {
                check(inner, used);
            }
        }
    }
}
