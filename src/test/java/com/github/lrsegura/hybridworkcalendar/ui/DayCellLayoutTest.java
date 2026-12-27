package com.github.lrsegura.hybridworkcalendar.ui;

import java.awt.Component;
import java.awt.Dimension;
import java.awt.Rectangle;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

import javax.swing.JLabel;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import com.formdev.flatlaf.util.UIScale;
import com.github.lrsegura.hybridworkcalendar.domain.CalendarOverlay.DayStatus;
import com.github.lrsegura.hybridworkcalendar.domain.CalendarOverlay.VacationDay;
import com.github.lrsegura.hybridworkcalendar.domain.CompanyDayOff;
import com.github.lrsegura.hybridworkcalendar.domain.Holiday;
import com.github.lrsegura.hybridworkcalendar.domain.PlanningHorizon.DayPhase;
import com.github.lrsegura.hybridworkcalendar.domain.WorkMode;
import com.github.lrsegura.hybridworkcalendar.i18n.ApplicationLanguage;
import com.github.lrsegura.hybridworkcalendar.i18n.Messages;

import static com.github.lrsegura.hybridworkcalendar.ui.SwingTestSupport.onEdt;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** A date at its least size (RF-24), with everything it may have to show at once (RF-22). */
@ExtendWith(FlatLafExtension.class)
class DayCellLayoutTest {

    private static final LocalDate FRIDAY = LocalDate.of(2026, 12, 25);

    private final String previousScale = LayoutChecks.currentScale();

    @AfterEach
    void restoreScale() {
        LayoutChecks.restoreScale(previousScale);
    }

    static Stream<Arguments> looks() {
        return AdaptiveLayoutTest.looks();
    }

    static DayStatus status(boolean holiday, boolean companyDay, VacationDay vacation) {
        return new DayStatus(holiday ? Optional.of(new Holiday(FRIDAY, "")) : Optional.empty(),
                companyDay ? Optional.of(new CompanyDayOff(FRIDAY, "")) : Optional.empty(), vacation);
    }

    /** What the cell shows, each part whole, inside it, and over no other. */
    static List<JLabel> assertParts(DayCell cell) {
        List<JLabel> shown = new ArrayList<>();
        for (Component component : cell.getComponents()) {
            JLabel label = (JLabel) component;
            boolean empty = label.getIcon() == null && (label.getText() == null || label.getText().isBlank());
            if (empty || label.getWidth() == 0) {
                continue;
            }
            assertTrue(new Rectangle(cell.getSize()).contains(label.getBounds()), () -> cell.getDate() + " " + label.getBounds());
            int width = label.getIcon() == null ? label.getPreferredSize().width : label.getIcon().getIconWidth();
            int height = label.getIcon() == null ? label.getFontMetrics(label.getFont()).getAscent() : label.getIcon().getIconHeight();
            assertTrue(label.getWidth() >= width && label.getHeight() >= height, () -> cell.getDate() + " is cut " + label.getBounds());
            for (JLabel other : shown) {
                assertTrue(label.getBounds().intersection(other.getBounds()).isEmpty(),
                        () -> cell.getDate() + " in " + cell.getSize() + ": " + label.getBounds() + " over " + other.getBounds());
            }
            shown.add(label);
        }
        return shown;
    }

    private static int marks(DayCell cell) {
        int size = UIScale.scale(10);
        return assertParts(cell).stream().filter(label -> label.getIcon() != null)
                .mapToInt(label -> label.getIcon().getIconWidth() / size).sum();
    }

    private static List<String> texts(DayCell cell) {
        return assertParts(cell).stream().filter(label -> label.getIcon() == null).map(JLabel::getText).toList();
    }

    private static void size(DayCell cell, Dimension size) {
        cell.setSize(size);
        cell.doLayout();
    }

    @ParameterizedTest(name = "{0}%, {1}, {2}")
    @MethodSource("looks")
    @DisplayName("At its least size a date shows its number, the letter of its work mode and both marks, and the name again with room")
    void leastSize(int percent, ApplicationTheme theme, ApplicationLanguage language) {
        LayoutChecks.install(theme, percent);
        Messages messages = Messages.of(language);
        onEdt(() -> {
            for (WorkMode mode : WorkMode.values()) {
                String letter = language == ApplicationLanguage.SPANISH ? mode == WorkMode.REMOTE ? "R" : "P"
                        : mode == WorkMode.REMOTE ? "R" : "O";
                for (boolean today : new boolean[] {false, true}) {
                    for (VacationDay vacation : VacationDay.values()) {
                        DayCell cell = new DayCell();
                        cell.applyLanguage(messages);
                        cell.showDate(FRIDAY, true, today, mode, DayPhase.OPEN);
                        cell.showStatus(status(true, true, vacation));
                        Dimension least = cell.getMinimumSize();
                        for (int height : new int[] {least.height, least.height * 3}) {
                            size(cell, new Dimension(least.width, height));
                            assertEquals(List.of("25", letter), texts(cell), today + " " + vacation + " " + cell.getSize());
                            assertEquals(2, marks(cell));
                        }
                        size(cell, new Dimension(least.width * 4, least.height * 3));
                        assertTrue(texts(cell).contains(DayCell.modeName(mode, messages)), texts(cell).toString());
                        assertEquals(2, marks(cell));
                        size(cell, least);
                        assertEquals(List.of("25", letter), texts(cell));
                    }
                }
            }
            DayCell none = new DayCell();
            none.showDate(FRIDAY, true, false, null, DayPhase.OPEN);
            none.showStatus(status(true, true, VacationDay.NONE));
            size(none, none.getMinimumSize());
            assertEquals(List.of("25"), texts(none), "no letter without a work mode");
            assertEquals(2, marks(none));
        });
    }
}
