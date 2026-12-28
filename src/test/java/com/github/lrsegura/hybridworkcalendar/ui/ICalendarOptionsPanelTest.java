package com.github.lrsegura.hybridworkcalendar.ui;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static com.github.lrsegura.hybridworkcalendar.ui.SwingTestSupport.onEdt;

import java.awt.Component;
import java.awt.Container;
import java.awt.Font;
import java.awt.event.ActionEvent;
import java.awt.event.KeyEvent;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import javax.swing.AbstractButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JRadioButton;
import javax.swing.JScrollBar;
import javax.swing.KeyStroke;
import javax.swing.UIManager;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import com.formdev.flatlaf.util.UIScale;
import com.github.lrsegura.hybridworkcalendar.domain.Horizons;
import com.github.lrsegura.hybridworkcalendar.domain.WorkSchedule;
import com.github.lrsegura.hybridworkcalendar.export.EventCategory;
import com.github.lrsegura.hybridworkcalendar.export.ExportScope;
import com.github.lrsegura.hybridworkcalendar.export.WorkdayFilter;
import com.github.lrsegura.hybridworkcalendar.i18n.ApplicationLanguage;

/**
 * The content of the Export to iCalendar dialog, without a dialog: the period labels named after
 * the cursor, the initial choices, the suggested file name, the keyboard, Export..., Cancel and
 * Escape, and its look in both themes.
 */
@ExtendWith(FlatLafExtension.class)
class ICalendarOptionsPanelTest {

    private static final WorkSchedule WEEKLY_3X1 = new WorkSchedule(LocalDate.of(2027, 1, 3), 3, 1);
    private static final ICalendarExportAction.Snapshot JANUARY =
            new ICalendarExportAction.Snapshot(WEEKLY_3X1, YearMonth.of(2027, 1), CalendarView.MONTHLY, ApplicationLanguage.ENGLISH, Horizons.EVERYTHING);
    /** Annual 2028, reached from June 2027 by moving one year: the month offered is June 2028. */
    private static final ICalendarExportAction.Snapshot ANNUAL_2028 =
            new ICalendarExportAction.Snapshot(WEEKLY_3X1, YearMonth.of(2028, 6), CalendarView.ANNUAL, ApplicationLanguage.ENGLISH, Horizons.EVERYTHING);

    private final List<ICalendarExportAction.Options> exported = new ArrayList<>();
    private final List<String> cancelled = new ArrayList<>();

    private ICalendarOptionsPanel create(ICalendarExportAction.Snapshot snapshot) {
        return create(snapshot, snapshot.defaultOptions());
    }

    private ICalendarOptionsPanel create(ICalendarExportAction.Snapshot snapshot, ICalendarExportAction.Options initial) {
        return onEdt(() -> new ICalendarOptionsPanel(snapshot, initial, exported::add, () -> cancelled.add("cancel")));
    }

    @Test
    @DisplayName("Monthly: the month is selected, with on-site days only; the labels name January 2027 and 2027")
    void monthlyDefaults() {
        ICalendarOptionsPanel panel = create(JANUARY);
        onEdt(() -> assertAll(
                () -> assertEquals("Month \u2014 January 2027", panel.getPeriodButton(ExportScope.MONTH).getText()),
                () -> assertEquals("Year \u2014 2027", panel.getPeriodButton(ExportScope.YEAR).getText()),
                () -> assertTrue(panel.getPeriodButton(ExportScope.MONTH).isSelected()),
                () -> assertTrue(panel.getFilterButton(WorkdayFilter.ON_SITE_ONLY).isSelected()),
                () -> assertEquals("work-calendar-2027-01.ics", panel.getFileNameLabel().getText()),
                () -> assertEquals(new ICalendarExportAction.Options(ExportScope.MONTH, WorkdayFilter.ON_SITE_ONLY),
                        panel.getSelectedOptions()),
                () -> assertSame(panel.getPeriodButton(ExportScope.MONTH), panel.getInitialFocus())));
    }

    @Test
    @DisplayName("Annual: the year is selected; the month offered is the cursor's, June 2028, not today's")
    void annualDefaults() {
        ICalendarOptionsPanel panel = create(ANNUAL_2028);
        onEdt(() -> assertAll(
                () -> assertEquals("Month \u2014 June 2028", panel.getPeriodButton(ExportScope.MONTH).getText()),
                () -> assertEquals("Year \u2014 2028", panel.getPeriodButton(ExportScope.YEAR).getText()),
                () -> assertTrue(panel.getPeriodButton(ExportScope.YEAR).isSelected()),
                () -> assertTrue(panel.getFilterButton(WorkdayFilter.ON_SITE_ONLY).isSelected()),
                () -> assertEquals("work-calendar-2028.ics", panel.getFileNameLabel().getText())));
    }

    @Test
    @DisplayName("Each group is exclusive; the file name follows the period, not the filter")
    void choosing() {
        ICalendarOptionsPanel panel = create(JANUARY);
        onEdt(() -> {
            panel.getPeriodButton(ExportScope.YEAR).doClick(0);
            panel.getFilterButton(WorkdayFilter.REMOTE_ONLY).doClick(0);
            assertAll(
                    () -> assertFalse(panel.getPeriodButton(ExportScope.MONTH).isSelected()),
                    () -> assertFalse(panel.getFilterButton(WorkdayFilter.ON_SITE_ONLY).isSelected()),
                    () -> assertEquals("work-calendar-2027.ics", panel.getFileNameLabel().getText()),
                    () -> assertEquals(new ICalendarExportAction.Options(ExportScope.YEAR, WorkdayFilter.REMOTE_ONLY),
                            panel.getSelectedOptions()));
            panel.getFilterButton(WorkdayFilter.ON_SITE_AND_REMOTE).doClick(0);
            assertEquals("work-calendar-2027.ics", panel.getFileNameLabel().getText());
            panel.getPeriodButton(ExportScope.MONTH).doClick(0);
            assertEquals("work-calendar-2027-01.ics", panel.getFileNameLabel().getText());
        });
    }

    @Test
    @DisplayName("Initial choices other than the defaults are shown, as when the options open again")
    void initialChoices() {
        ICalendarOptionsPanel panel = create(JANUARY,
                new ICalendarExportAction.Options(ExportScope.YEAR, WorkdayFilter.ON_SITE_AND_REMOTE));
        onEdt(() -> assertAll(
                () -> assertTrue(panel.getPeriodButton(ExportScope.YEAR).isSelected()),
                () -> assertTrue(panel.getFilterButton(WorkdayFilter.ON_SITE_AND_REMOTE).isSelected()),
                () -> assertEquals("work-calendar-2027.ics", panel.getFileNameLabel().getText())));
    }

    @Test
    @DisplayName("Export... hands over the selection; Cancel and Escape cancel")
    void exportAndCancel() {
        ICalendarOptionsPanel panel = create(JANUARY);
        onEdt(() -> {
            panel.getFilterButton(WorkdayFilter.REMOTE_ONLY).doClick(0);
            panel.getExportButton().doClick(0);
            panel.getCancelButton().doClick(0);
            Object escape = panel.getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW).get(KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0));
            panel.getActionMap().get(escape).actionPerformed(new ActionEvent(panel, ActionEvent.ACTION_PERFORMED, ""));
        });
        assertAll(
                () -> assertEquals(List.of(new ICalendarExportAction.Options(ExportScope.MONTH, WorkdayFilter.REMOTE_ONLY)), exported),
                () -> assertEquals(List.of("cancel", "cancel"), cancelled));
    }

    @Test
    @DisplayName("Keyboard and screen readers: mnemonics, focusable controls in a logical order, named groups")
    void keyboardAndAccessibility() {
        ICalendarOptionsPanel panel = create(JANUARY);
        onEdt(() -> {
            JRadioButton both = panel.getFilterButton(WorkdayFilter.ON_SITE_AND_REMOTE);
            List<AbstractButton> expected = List.of(panel.getPeriodButton(ExportScope.MONTH), panel.getPeriodButton(ExportScope.YEAR),
                    panel.getCategoryButton(EventCategory.WORK_SCHEDULE), panel.getCategoryButton(EventCategory.VACATION),
                    panel.getCategoryButton(EventCategory.HOLIDAYS), panel.getCategoryButton(EventCategory.COMPANY_DAYS_OFF),
                    panel.getFilterButton(WorkdayFilter.ON_SITE_ONLY), panel.getFilterButton(WorkdayFilter.REMOTE_ONLY), both,
                    panel.getExportButton(), panel.getCancelButton());
            assertAll(
                    () -> assertEquals(KeyEvent.VK_M, panel.getPeriodButton(ExportScope.MONTH).getMnemonic()),
                    () -> assertEquals(KeyEvent.VK_Y, panel.getPeriodButton(ExportScope.YEAR).getMnemonic()),
                    () -> assertEquals(KeyEvent.VK_O, panel.getFilterButton(WorkdayFilter.ON_SITE_ONLY).getMnemonic()),
                    () -> assertEquals(KeyEvent.VK_R, panel.getFilterButton(WorkdayFilter.REMOTE_ONLY).getMnemonic()),
                    () -> assertEquals(KeyEvent.VK_A, both.getMnemonic()),
                    () -> assertEquals("On-site ".length(), both.getDisplayedMnemonicIndex(), "the a of \"and\""),
                    () -> assertEquals(KeyEvent.VK_E, panel.getExportButton().getMnemonic()),
                    () -> assertEquals(expected, buttonsInOrder(panel)),
                    () -> assertTrue(expected.stream().allMatch(AbstractButton::isFocusable)),
                    // This snapshot has no vacation and no registered days to include.
                    () -> assertEquals(List.of(panel.getCategoryButton(EventCategory.VACATION),
                            panel.getCategoryButton(EventCategory.HOLIDAYS), panel.getCategoryButton(EventCategory.COMPANY_DAYS_OFF)),
                            expected.stream().filter(button -> !button.isEnabled()).toList()),
                    () -> assertEquals(ICalendarOptionsPanel.PERIOD_HEADING,
                            panel.getPeriodButton(ExportScope.YEAR).getAccessibleContext().getAccessibleDescription()),
                    () -> assertEquals(ICalendarOptionsPanel.WORKDAYS_HEADING,
                            both.getAccessibleContext().getAccessibleDescription()),
                    () -> assertEquals(ICalendarOptionsPanel.PERIOD_HEADING,
                            panel.getPeriodButton(ExportScope.MONTH).getParent().getAccessibleContext().getAccessibleName()),
                    () -> assertEquals("Suggested file name",
                            panel.getFileNameLabel().getAccessibleContext().getAccessibleName()));
        });
    }

    @ParameterizedTest(name = "{0}")
    @EnumSource(ApplicationTheme.class)
    @DisplayName("Headings in the theme's semibold font, the caption in the secondary color, and at the preferred size no text is cut")
    void themes(ApplicationTheme theme) {
        onEdt(() -> Appearance.install(theme));
        ICalendarOptionsPanel panel = create(ANNUAL_2028);
        onEdt(() -> {
            List<JLabel> labels = labels(panel);
            JLabel heading = labels.stream().filter(label -> label.getText().equals(ICalendarOptionsPanel.PERIOD_HEADING))
                    .findFirst().orElseThrow();
            JLabel caption = labels.stream().filter(label -> label.getText().equals(ICalendarOptionsPanel.FILE_NAME_CAPTION))
                    .findFirst().orElseThrow();
            // The theme's semibold font, as About's section headers: a semibold face where the
            // system has one, plain otherwise (as on a headless test machine).
            Font semibold = UIManager.getFont("semibold.font");
            assertAll(
                    () -> assertEquals(CalendarStyle.STYLE_OPTIONS_HEADING,
                            heading.getClientProperty(com.formdev.flatlaf.FlatClientProperties.STYLE_CLASS)),
                    () -> assertEquals(semibold.getFamily(), heading.getFont().getFamily()),
                    () -> assertEquals(semibold.getStyle(), heading.getFont().getStyle()),
                    () -> assertEquals(semibold.getSize(), heading.getFont().getSize()),
                    () -> assertEquals(CalendarStyle.color(CalendarStyle.SECONDARY_TEXT), caption.getForeground()));
            panel.setSize(panel.getPreferredSize());
            layOut(panel);
            assertWhole(panel);
            assertTrue(panel.getPreferredSize().width <= UIScale.scale(520), "compact: " + panel.getPreferredSize());
        });
    }

    // ---- Helpers ---------------------------------------------------------------------------

    /** The buttons of the panel in the order they are added, which is the Tab order. */
    private static List<AbstractButton> buttonsInOrder(Container container) {
        List<AbstractButton> buttons = new ArrayList<>();
        for (Component child : container.getComponents()) {
            if (child instanceof JScrollBar) {
                continue;
            }
            if (child instanceof AbstractButton button) {
                buttons.add(button);
            } else if (child instanceof Container nested) {
                buttons.addAll(buttonsInOrder(nested));
            }
        }
        return buttons;
    }

    private static List<JLabel> labels(Container container) {
        List<JLabel> labels = new ArrayList<>();
        for (Component child : container.getComponents()) {
            if (child instanceof JLabel label) {
                labels.add(label);
            } else if (child instanceof Container nested) {
                labels.addAll(labels(nested));
            }
        }
        return labels;
    }

    private static void layOut(Component component) {
        component.doLayout();
        if (component instanceof Container container) {
            for (Component child : container.getComponents()) {
                layOut(child);
            }
        }
    }

    private static void assertWhole(Container container) {
        for (Component child : container.getComponents()) {
            if (child instanceof JLabel || child instanceof AbstractButton) {
                assertTrue(child.getWidth() >= child.getPreferredSize().width
                                && child.getHeight() >= child.getPreferredSize().height,
                        () -> child + " is cut");
            } else if (child instanceof JPanel nested) {
                assertWhole(nested);
            }
        }
    }
}
