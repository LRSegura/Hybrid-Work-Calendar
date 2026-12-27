package com.github.lrsegura.hybridworkcalendar.ui;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static com.github.lrsegura.hybridworkcalendar.ui.SwingTestSupport.onEdt;

import java.awt.event.ActionEvent;
import java.awt.event.KeyEvent;
import java.time.LocalDate;
import java.time.Month;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import javax.swing.JComponent;
import javax.swing.KeyStroke;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import com.github.lrsegura.hybridworkcalendar.domain.CompanyDayOff;
import com.github.lrsegura.hybridworkcalendar.domain.DayCategory;
import com.github.lrsegura.hybridworkcalendar.domain.Holiday;
import com.github.lrsegura.hybridworkcalendar.domain.HolidayCalendar;
import com.github.lrsegura.hybridworkcalendar.domain.RegisteredDay;
import com.github.lrsegura.hybridworkcalendar.i18n.ApplicationLanguage;
import com.github.lrsegura.hybridworkcalendar.i18n.Localizable;
import com.github.lrsegura.hybridworkcalendar.i18n.LocalizedMessage;
import com.github.lrsegura.hybridworkcalendar.i18n.Messages;

/** VP-07: the content of the holiday dialog, whose edits leave it only through Apply. */
@ExtendWith(FlatLafExtension.class)
class HolidayManagerPanelTest {

    private static final Holiday FIRST = new Holiday(LocalDate.of(2027, 1, 20), "First sample");
    private static final Holiday SECOND = new Holiday(LocalDate.of(2027, 3, 8), "");
    private static final HolidayCalendar BOTH = HolidayCalendar.of(List.of(FIRST, SECOND));

    private final List<HolidayCalendar> saved = new ArrayList<>();
    private Runnable succeed;
    private Consumer<Localizable> fail;
    private int closed;
    private final List<String> importAsked = new ArrayList<>();
    /** What the user chooses in the import dialog. */
    private List<RegisteredDay> imported = List.of();

    private HolidayManagerPanel create(HolidayCalendar holidays, ApplicationLanguage language) {
        return onEdt(() -> new HolidayManagerPanel(Messages.of(language), holidays, LocalDate.of(2027, 5, 3),
                (edited, onSaved, onFailed) -> {
                    saved.add(edited);
                    succeed = onSaved;
                    fail = onFailed;
                }, (category, registered, year) -> {
                    importAsked.add(category + " " + registered.getHolidays().size() + "+"
                            + registered.getCompanyDays().size() + " " + year);
                    return imported;
                }, () -> closed++));
    }

    private HolidayManagerPanel create(HolidayCalendar holidays) {
        return create(holidays, ApplicationLanguage.ENGLISH);
    }

    private static void enter(HolidayManagerPanel panel, String day, Month month, String year, String name) {
        panel.getDateField().getDayField().setText(day);
        panel.getDateField().getMonthComboBox().setSelectedItem(month);
        panel.getDateField().getYearField().setText(year);
        panel.getNameField().setText(name);
    }

    @Test
    @DisplayName("Opens with the list by date and a proposed date, which registers nothing")
    void opens() {
        HolidayManagerPanel empty = create(HolidayCalendar.empty());
        HolidayManagerPanel panel = create(BOTH);
        onEdt(() -> assertAll(
                () -> assertEquals("No holidays are registered. Enter a date and press Add.", empty.getMessageText()),
                () -> assertEquals(LocalDate.of(2027, 5, 3), empty.getDateField().getDate()),
                () -> assertTrue(empty.getEditedHolidays().isEmpty()),
                () -> assertFalse(empty.getApplyButton().isEnabled(), "nothing to save"),
                () -> assertEquals(2, panel.getTable().getRowCount()),
                () -> assertEquals("Wednesday, January 20, 2027", panel.getTable().getValueAt(0, 0)),
                () -> assertEquals("First sample", panel.getTable().getValueAt(0, 1)),
                () -> assertFalse(panel.getUpdateButton().isEnabled()),
                () -> assertFalse(panel.getRemoveButton().isEnabled())));
    }

    @Test
    @DisplayName("Add, change date and name, and remove; Apply saves the whole list once and then closes")
    void edits() {
        HolidayManagerPanel panel = create(BOTH);
        onEdt(() -> {
            enter(panel, "29", Month.FEBRUARY, "2028", "  Leap  ");
            panel.getAddButton().doClick(0);
            panel.getTable().setRowSelectionInterval(0, 0);
            assertEquals("First sample", panel.getNameField().getText(), "the selected holiday is in the fields");
            enter(panel, "21", Month.JANUARY, "2027", "Moved");
            panel.getUpdateButton().doClick(0);
            panel.getTable().setRowSelectionInterval(1, 1);
            panel.getRemoveButton().doClick(0);
            assertEquals(List.of(), saved, "nothing is saved before Apply");
            panel.getApplyButton().doClick(0);
            panel.getApplyButton().doClick(0);
            assertAll(
                    () -> assertEquals(List.of(HolidayCalendar.of(List.of(new Holiday(LocalDate.of(2027, 1, 21), "Moved"),
                            new Holiday(LocalDate.of(2028, 2, 29), "Leap")))), saved),
                    () -> assertFalse(panel.getCancelButton().isEnabled(), "its outcome is awaited"),
                    () -> assertEquals(0, closed));
            panel.cancel();
            assertEquals(0, closed);
            succeed.run();
            assertEquals(1, closed);
        });
    }

    @Test
    @DisplayName("Dates that do not exist, names that are too long and duplicate dates are refused and explained")
    void refused() {
        HolidayManagerPanel panel = create(BOTH);
        onEdt(() -> {
            for (String[] date : new String[][] {{"30", "2027"}, {"", "2027"}, {"1", "0"}, {"1", "10000"}, {"1.5", "2027"}}) {
                enter(panel, date[0], Month.FEBRUARY, date[1], "");
                panel.getAddButton().doClick(0);
                assertEquals("Enter a date that exists, in the years 0001 to 9999.", panel.getMessageText(), date[0] + " " + date[1]);
            }
            enter(panel, "1", Month.FEBRUARY, "2027", "x".repeat(121));
            panel.getAddButton().doClick(0);
            assertEquals("The name can have at most 120 characters, on one line.", panel.getMessageText());
            enter(panel, "20", Month.JANUARY, "2027", "Other");
            panel.getAddButton().doClick(0);
            assertTrue(panel.getMessageText().startsWith("Wednesday, January 20, 2027 is already registered."));
            panel.getTable().setRowSelectionInterval(1, 1);
            enter(panel, "20", Month.JANUARY, "2027", "Other");
            panel.getUpdateButton().doClick(0);
            assertTrue(panel.getMessageText().startsWith("Wednesday, January 20, 2027 is already registered."));
            assertEquals(BOTH, panel.getEditedHolidays());
        });
    }

    @Test
    @DisplayName("A failed Apply keeps the edits for another try")
    void failedApply() {
        HolidayManagerPanel panel = create(BOTH);
        onEdt(() -> {
            panel.getTable().setRowSelectionInterval(0, 0);
            panel.getRemoveButton().doClick(0);
            panel.getApplyButton().doClick(0);
            fail.accept(LocalizedMessage.of("export.closing"));
            assertAll(
                    () -> assertEquals(0, closed),
                    () -> assertTrue(panel.getMessageText().startsWith("Could not save the non-working days (the application is closing)")),
                    () -> assertEquals(HolidayCalendar.of(List.of(SECOND)), panel.getEditedHolidays()),
                    () -> assertTrue(panel.getApplyButton().isEnabled()));
            panel.getApplyButton().doClick(0);
            assertEquals(2, saved.size());
        });
    }

    @Test
    @DisplayName("Cancel and Escape, also from the table, close without saving")
    void cancel() {
        HolidayManagerPanel panel = create(BOTH);
        onEdt(() -> {
            panel.getTable().setRowSelectionInterval(0, 0);
            panel.getRemoveButton().doClick(0);
            panel.getCancelButton().doClick(0);
            Object escape = panel.getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW).get(KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0));
            panel.getActionMap().get(escape).actionPerformed(new ActionEvent(panel, ActionEvent.ACTION_PERFORMED, ""));
            panel.getTable().getActionMap().get("cancel").actionPerformed(new ActionEvent(panel, ActionEvent.ACTION_PERFORMED, ""));
        });
        assertAll(() -> assertEquals(3, closed), () -> assertEquals(List.of(), saved));
    }

    @Test
    @DisplayName("In Spanish; the names stay as the user typed them, HTML included")
    void spanish() {
        HolidayManagerPanel panel = create(HolidayCalendar.of(List.of(new Holiday(FIRST.date(), "<html><b>Año</b>"))),
                ApplicationLanguage.SPANISH);
        onEdt(() -> {
            javax.swing.JLabel cell = (javax.swing.JLabel) panel.getTable().prepareRenderer(
                    panel.getTable().getCellRenderer(0, 1), 0, 1);
            assertAll(
                    () -> assertEquals("Miércoles, 20 de enero de 2027", panel.getTable().getValueAt(0, 0)),
                    () -> assertEquals("<html><b>Año</b>", cell.getText()),
                    () -> assertEquals(null, cell.getClientProperty(javax.swing.plaf.basic.BasicHTML.propertyKey), "not rendered"),
                    () -> assertEquals("Aplicar", panel.getApplyButton().getText()));
        });
    }

    private static void showCompanyDays(HolidayManagerPanel panel) {
        panel.getTabbedPane().setSelectedIndex(DayCategory.COMPANY_DAY_OFF.ordinal());
    }

    private static void enterRange(HolidayManagerPanel panel, String first, String last, Month month, String name) {
        enter(panel, first, month, "2027", name);
        if (!panel.getRangeCheckBox().isSelected()) {
            panel.getRangeCheckBox().doClick(0);
        }
        panel.getLastDateField().getDayField().setText(last);
        panel.getLastDateField().getMonthComboBox().setSelectedItem(month);
        panel.getLastDateField().getYearField().setText("2027");
    }

    @Test
    @DisplayName("RF-22: each tab edits its own category, a date may be in both, and one Apply saves both")
    void bothCategories() {
        HolidayManagerPanel panel = create(BOTH);
        onEdt(() -> {
            panel.getTable().setRowSelectionInterval(0, 0);
            showCompanyDays(panel);
            assertAll(
                    () -> assertEquals("No company days off are registered. Enter a date and press Add.", panel.getMessageText()),
                    () -> assertEquals("Reason (optional)", panel.getTable().getColumnName(1)),
                    () -> assertFalse(panel.getRemoveButton().isEnabled(), "the selected holiday is on the other tab"));
            enter(panel, "20", Month.JANUARY, "2027", "Bridge");
            panel.getAddButton().doClick(0);
            enter(panel, "22", Month.JANUARY, "2027", "Closing");
            panel.getUpdateButton().doClick(0);
            enter(panel, "20", Month.JANUARY, "2027", "Again");
            panel.getAddButton().doClick(0);
            panel.getTabbedPane().setSelectedIndex(0);
            assertAll(
                    () -> assertEquals(2, panel.getTable().getRowCount()),
                    () -> assertEquals("First sample", panel.getNameField().getText(), "the fields are about the tab shown"));
            panel.getRemoveButton().doClick(0);
            panel.getApplyButton().doClick(0);
            assertEquals(List.of(HolidayCalendar.of(List.of(SECOND, new CompanyDayOff(LocalDate.of(2027, 1, 20), "Again"),
                    new CompanyDayOff(LocalDate.of(2027, 1, 22), "Closing")))), saved);
        });
    }

    @Test
    @DisplayName("RF-22: a range adds every date, tells the registered ones first and never replaces them")
    void range() {
        HolidayManagerPanel panel = create(HolidayCalendar.of(List.of(new CompanyDayOff(LocalDate.of(2027, 12, 24), "Kept"))));
        onEdt(() -> {
            showCompanyDays(panel);
            assertFalse(panel.getLastDateField().getDayField().isEnabled(), "one date unless asked");
            enterRange(panel, "23", "27", Month.DECEMBER, "Closing");
            assertFalse(panel.getUpdateButton().isEnabled());
            panel.getAddButton().doClick(0);
            assertAll(
                    () -> assertEquals("Of the 5 dates, 1 are already registered and will stay as they are: Fri, Dec 24, 2027. "
                            + "Press Add again to add the others.", panel.getMessageText()),
                    () -> assertEquals(1, panel.getTable().getRowCount()));
            // Other input is told about again.
            panel.getLastDateField().getDayField().setText("26");
            panel.getAddButton().doClick(0);
            assertEquals(1, panel.getTable().getRowCount());
            panel.getAddButton().doClick(0);
            assertAll(
                    () -> assertEquals(4, panel.getTable().getRowCount()),
                    () -> assertEquals("Kept", panel.getEditedHolidays().findCompanyDay(LocalDate.of(2027, 12, 24)).orElseThrow().name()),
                    () -> assertEquals("Closing", panel.getEditedHolidays().findCompanyDay(LocalDate.of(2027, 12, 26)).orElseThrow().name()),
                    () -> assertTrue(panel.getEditedHolidays().getHolidays().isEmpty()));
            enterRange(panel, "23", "26", Month.DECEMBER, "x");
            panel.getAddButton().doClick(0);
            assertEquals("Every date of the range is already registered.", panel.getMessageText());
        });
    }

    @Test
    @DisplayName("RF-22: a reversed range, one of more than 366 days and a last date that does not exist are refused")
    void refusedRanges() {
        HolidayManagerPanel panel = create(HolidayCalendar.empty());
        onEdt(() -> {
            enterRange(panel, "10", "9", Month.MARCH, "");
            panel.getAddButton().doClick(0);
            assertEquals("The last date is before the first one.", panel.getMessageText());
            panel.getLastDateField().getYearField().setText("2028");
            panel.getLastDateField().getDayField().setText("10");
            panel.getAddButton().doClick(0);
            assertEquals("A range can have at most 366 days.", panel.getMessageText());
            panel.getLastDateField().getDayField().setText("32");
            panel.getAddButton().doClick(0);
            assertEquals("Enter a date that exists, in the years 0001 to 9999.", panel.getMessageText());
            assertTrue(panel.getEditedHolidays().isEmpty());
            panel.getLastDateField().getDayField().setText("9");
            panel.getAddButton().doClick(0);
            assertEquals(366, panel.getTable().getRowCount());
        });
    }

    @Test
    @DisplayName("RF-21: an import proposes the year of the calendar, whatever day is selected or typed, in both categories")
    void importYear() {
        LocalDate other = LocalDate.of(2028, 6, 1);
        HolidayManagerPanel panel = create(HolidayCalendar.of(List.of(new Holiday(other, "a"), new CompanyDayOff(other, "b"))));
        onEdt(() -> {
            panel.getTable().setRowSelectionInterval(0, 0);
            assertEquals("2028", panel.getDateField().getYearField().getText());
            panel.getImportButton().doClick(0);
            enter(panel, "1", Month.MAY, "2031", "");
            panel.getImportButton().doClick(0);
            enter(panel, "", Month.MAY, "", "");
            panel.getImportButton().doClick(0);
            showCompanyDays(panel);
            panel.getTable().setRowSelectionInterval(0, 0);
            panel.getImportButton().doClick(0);
        });
        assertEquals(List.of("PUBLIC_HOLIDAY 1+1 2027", "PUBLIC_HOLIDAY 1+1 2027", "PUBLIC_HOLIDAY 1+1 2027",
                "COMPANY_DAY_OFF 1+1 2027"), importAsked);
    }

    @Test
    @DisplayName("RF-21: imported days join the draft of their category, never replace a day, and are saved only by Apply")
    void imports() {
        HolidayManagerPanel panel = create(BOTH);
        onEdt(() -> {
            panel.getImportButton().doClick(0);
            assertAll(
                    () -> assertEquals(BOTH, panel.getEditedHolidays(), "nothing chosen"),
                    () -> assertFalse(panel.getApplyButton().isEnabled()));
            showCompanyDays(panel);
            imported = List.of(new Holiday(FIRST.date(), "Other"), new Holiday(LocalDate.of(2027, 5, 1), "New"));
            panel.getImportButton().doClick(0);
            assertAll(
                    () -> assertEquals(List.of("PUBLIC_HOLIDAY 2+0 2027", "COMPANY_DAY_OFF 2+0 2027"), importAsked),
                    () -> assertEquals(0, panel.getTabbedPane().getSelectedIndex(), "the category chosen in the import"),
                    () -> assertEquals(List.of(FIRST, SECOND, new Holiday(LocalDate.of(2027, 5, 1), "New")),
                            panel.getEditedHolidays().getHolidays()),
                    () -> assertEquals(List.of(), saved));
            panel.getCancelButton().doClick(0);
            assertEquals(List.of(), saved);
        });
    }
}
