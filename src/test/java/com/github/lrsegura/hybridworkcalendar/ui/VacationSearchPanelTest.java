package com.github.lrsegura.hybridworkcalendar.ui;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static com.github.lrsegura.hybridworkcalendar.ui.SwingTestSupport.onEdt;

import java.time.LocalDate;
import java.time.Month;
import java.util.ArrayList;
import java.util.List;

import javax.swing.JLabel;
import javax.swing.JTable;
import javax.swing.SwingConstants;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import com.github.lrsegura.hybridworkcalendar.domain.Holiday;
import com.github.lrsegura.hybridworkcalendar.domain.HolidayCalendar;
import com.github.lrsegura.hybridworkcalendar.domain.Horizons;
import com.github.lrsegura.hybridworkcalendar.domain.VacationObjective;
import com.github.lrsegura.hybridworkcalendar.domain.VacationRequest;
import com.github.lrsegura.hybridworkcalendar.domain.VacationResult;
import com.github.lrsegura.hybridworkcalendar.domain.WorkSchedule;
import com.github.lrsegura.hybridworkcalendar.i18n.ApplicationLanguage;
import com.github.lrsegura.hybridworkcalendar.i18n.Messages;

/** VP-15: the search dialog's content. The search itself is tested in the domain. */
@ExtendWith(FlatLafExtension.class)
class VacationSearchPanelTest {

    private static final WorkSchedule WEEKLY_3X1 = new WorkSchedule(LocalDate.of(2026, 12, 20), 3, 1);

    private final List<VacationRequest> used = new ArrayList<>();
    private VacationSearchPanel.Inputs inputs = new VacationSearchPanel.Inputs(HolidayCalendar.empty(), WEEKLY_3X1, Horizons.EVERYTHING);
    private int cancelled;

    private VacationSearchPanel create(ApplicationLanguage language) {
        return onEdt(() -> new VacationSearchPanel(Messages.of(language), 5, LocalDate.of(2027, 1, 1),
                LocalDate.of(2027, 1, 31), () -> inputs, used::add, () -> cancelled++));
    }

    private static List<LocalDate> starts(VacationSearchPanel panel) {
        return panel.getResults().stream().map(VacationResult::start).toList();
    }

    @Test
    @DisplayName("With a cycle, on-site days are looked for first; the ten best are shown, and the first can be used")
    void search() {
        VacationSearchPanel panel = create(ApplicationLanguage.ENGLISH);
        onEdt(() -> {
            assertAll(
                    () -> assertEquals(VacationObjective.ON_SITE_DAYS, panel.getObjectiveComboBox().getSelectedItem()),
                    () -> assertFalse(panel.isNoScheduleHintShown()),
                    () -> assertFalse(panel.getUseButton().isEnabled(), "no results yet"));
            panel.getSearchButton().doClick(0);
            assertAll(
                    () -> assertEquals(10, panel.getTable().getRowCount()),
                    () -> assertEquals("Mon, Jan 18, 2027", panel.getTable().getValueAt(0, 0)),
                    () -> assertEquals("Fri, Jan 22, 2027", panel.getTable().getValueAt(0, 1)),
                    () -> assertEquals("Mon, Jan 25, 2027", panel.getTable().getValueAt(0, 2)),
                    () -> assertEquals(List.of("9", "5", "0", "5", "0"), java.util.stream.IntStream.range(3, 8)
                            .mapToObj(column -> panel.getTable().getValueAt(0, column)).toList()),
                    () -> assertEquals("Showing the best 10 of 21 possible starts, by on-site days avoided, then days off, "
                            + "holidays and earliest start.", panel.getMessageText()),
                    () -> assertEquals(List.of(), used));
            panel.getUseButton().doClick(0);
            assertEquals(List.of(new VacationRequest(LocalDate.of(2027, 1, 18), 5)), used);
        });
    }

    @Test
    @DisplayName("Without a cycle, on-site days are not offered, which is explained, and work modes are unknown, not zero")
    void withoutSchedule() {
        inputs = new VacationSearchPanel.Inputs(HolidayCalendar.empty(), null, Horizons.EVERYTHING);
        VacationSearchPanel panel = create(ApplicationLanguage.SPANISH);
        onEdt(() -> {
            panel.getSearchButton().doClick(0);
            assertAll(
                    () -> assertEquals(2, panel.getObjectiveComboBox().getItemCount()),
                    () -> assertEquals(VacationObjective.CONTINUOUS_DAYS_OFF, panel.getObjectiveComboBox().getSelectedItem()),
                    () -> assertTrue(panel.isNoScheduleHintShown()),
                    () -> assertEquals("Lun, 4 ene 2027", panel.getTable().getValueAt(0, 0)),
                    () -> assertEquals("\u2013", panel.getTable().getValueAt(0, 6)));
        });
    }

    @Test
    @DisplayName("RF-18: with a schedule that is not hybrid there is nothing about on-site days, until a cycle is applied")
    void notHybrid() {
        inputs = new VacationSearchPanel.Inputs(HolidayCalendar.empty(), WorkSchedule.fullyOnSite(), Horizons.EVERYTHING);
        VacationSearchPanel panel = create(ApplicationLanguage.ENGLISH);
        onEdt(() -> {
            panel.getSearchButton().doClick(0);
            assertAll(
                    () -> assertEquals(2, panel.getObjectiveComboBox().getItemCount()),
                    () -> assertEquals(VacationObjective.CONTINUOUS_DAYS_OFF, panel.getObjectiveComboBox().getSelectedItem()),
                    () -> assertEquals("On-site days are not compared: the work mode is the same every working day.",
                            panel.getNoScheduleText()),
                    () -> assertEquals(6, panel.getTable().getColumnCount(), "no columns about work modes"),
                    () -> assertEquals("Mon, Jan 4, 2027", panel.getTable().getValueAt(0, 0)),
                    () -> assertFalse(panel.getMessageText().contains("on-site"), panel.getMessageText()));
            inputs = new VacationSearchPanel.Inputs(HolidayCalendar.empty(), WEEKLY_3X1, Horizons.EVERYTHING);
            panel.getUseButton().doClick(0);
            assertAll(
                    () -> assertEquals(List.of(), used, "the results were out of date"),
                    () -> assertFalse(panel.isNoScheduleHintShown()),
                    () -> assertEquals(3, panel.getObjectiveComboBox().getItemCount()),
                    () -> assertEquals(8, panel.getTable().getColumnCount()));
        });
    }

    @ParameterizedTest(name = "{0}")
    @EnumSource(ApplicationLanguage.class)
    @DisplayName("Dates are aligned to the left and numbers to the right, like their headings, selected or not")
    void alignment(ApplicationLanguage language) {
        for (WorkSchedule schedule : new WorkSchedule[] {WEEKLY_3X1, null}) {
            inputs = new VacationSearchPanel.Inputs(HolidayCalendar.empty(), schedule, Horizons.EVERYTHING);
            VacationSearchPanel panel = create(language);
            onEdt(() -> {
                panel.getSearchButton().doClick(0);
                JTable table = panel.getTable();
                for (int column = 0; column < table.getColumnCount(); column++) {
                    int expected = column < 3 ? SwingConstants.LEFT : SwingConstants.RIGHT;
                    JLabel heading = (JLabel) table.getColumnModel().getColumn(column).getHeaderRenderer()
                            .getTableCellRendererComponent(table, table.getColumnName(column), false, false, -1, column);
                    assertEquals(expected, heading.getHorizontalAlignment(), table.getColumnName(column));
                    assertEquals(table.getColumnName(column), heading.getText());
                    // The first row is selected and the second one is not.
                    for (int row = 0; row < 2; row++) {
                        JLabel cell = (JLabel) table.prepareRenderer(table.getCellRenderer(row, column), row, column);
                        int alignment = cell.getHorizontalAlignment();
                        assertEquals(expected, alignment == SwingConstants.LEADING ? SwingConstants.LEFT : alignment);
                        assertEquals(table.getValueAt(row, column), cell.getText());
                        assertEquals(row == 0 ? table.getSelectionBackground() : table.getBackground(), cell.getBackground());
                        assertEquals(row == 0 ? table.getSelectionForeground() : table.getForeground(), cell.getForeground());
                    }
                }
            });
        }
    }

    @Test
    @DisplayName("Changing any control removes the results, and a range that cannot be searched is explained")
    void invalidRanges() {
        VacationSearchPanel panel = create(ApplicationLanguage.ENGLISH);
        onEdt(() -> {
            panel.getSearchButton().doClick(0);
            panel.getObjectiveComboBox().setSelectedItem(VacationObjective.WEEKDAY_HOLIDAYS);
            assertEquals(List.of(), panel.getResults());
            panel.getSearchButton().doClick(0);
            panel.getFirstField().getDayField().setText("40");
            assertAll(
                    () -> assertEquals(List.of(), panel.getResults()),
                    () -> assertFalse(panel.getUseButton().isEnabled()));
            panel.getSearchButton().doClick(0);
            assertEquals("Enter two dates that exist, in the years 0001 to 9999.", panel.getMessageText());
            panel.getFirstField().setDate(LocalDate.of(2027, 2, 1));
            panel.getSearchButton().doClick(0);
            assertEquals("The latest start is before the earliest one.", panel.getMessageText());
            panel.getLastField().setDate(LocalDate.of(2028, 2, 2));
            panel.getSearchButton().doClick(0);
            assertEquals("The range can have at most 366 days.", panel.getMessageText());
            panel.getFirstField().setDate(LocalDate.of(2027, 1, 16));
            panel.getLastField().getDayField().setText("17");
            panel.getLastField().getMonthComboBox().setSelectedItem(Month.JANUARY);
            panel.getLastField().getYearField().setText("2027");
            panel.getSearchButton().doClick(0);
            assertEquals("No working day of the range can start this vacation. Choose another range.", panel.getMessageText());
            panel.getCancelButton().doClick(0);
        });
        assertAll(() -> assertEquals(1, cancelled), () -> assertEquals(List.of(), used));
    }

    @Test
    @DisplayName("A result calculated before the holidays or the cycle changed is not used: the search runs again")
    void staleResults() {
        VacationSearchPanel panel = create(ApplicationLanguage.ENGLISH);
        onEdt(() -> {
            panel.getSearchButton().doClick(0);
            inputs = new VacationSearchPanel.Inputs(
                    HolidayCalendar.of(List.of(new Holiday(LocalDate.of(2027, 1, 18), ""))), WEEKLY_3X1, Horizons.EVERYTHING);
            panel.getUseButton().doClick(0);
            assertAll(
                    () -> assertEquals(List.of(), used),
                    () -> assertFalse(starts(panel).contains(LocalDate.of(2027, 1, 18))),
                    () -> assertTrue(panel.getMessageText().startsWith("The date, the cycle or the non-working days changed")));
            inputs = new VacationSearchPanel.Inputs(inputs.holidays(), null, Horizons.EVERYTHING);
            panel.getUseButton().doClick(0);
            assertEquals(VacationObjective.CONTINUOUS_DAYS_OFF, panel.getObjectiveComboBox().getSelectedItem());
            panel.getUseButton().doClick(0);
            assertEquals(1, used.size());
        });
    }
}
