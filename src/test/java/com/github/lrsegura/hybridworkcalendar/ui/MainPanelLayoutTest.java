package com.github.lrsegura.hybridworkcalendar.ui;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static com.github.lrsegura.hybridworkcalendar.ui.SwingTestSupport.onEdt;
import static com.github.lrsegura.hybridworkcalendar.ui.SwingTestSupport.startPanel;
import static com.github.lrsegura.hybridworkcalendar.ui.SwingTestSupport.waitOnEdtUntil;

import java.awt.Component;
import java.awt.Container;
import java.awt.Font;
import java.awt.Insets;
import java.awt.Rectangle;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.stream.Stream;

import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import com.formdev.flatlaf.FlatClientProperties;
import com.formdev.flatlaf.util.UIScale;

import com.github.lrsegura.hybridworkcalendar.config.ApplicationConfigStore;

/**
 * Layout of the main panel with the application appearance: control sizes, the month toolbar,
 * wrapping at narrow widths and the calendar cells. It runs headless, laying out the panel at
 * given sizes without showing a window.
 */
@ExtendWith(FlatLafExtension.class)
class MainPanelLayoutTest {

    /** Friday, December 11, 2026, at noon UTC. */
    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-12-11T12:00:00Z"), ZoneOffset.UTC);
    private static final List<String> CAPTIONS = List.of("Remote weeks", "On-site weeks", "First on-site week");

    @TempDir
    Path temporaryDirectory;

    private ExecutorService ioExecutor;
    private MainPanel panel;

    @BeforeEach
    void createPanel() {
        ioExecutor = Executors.newSingleThreadExecutor();
        ApplicationConfigStore store = new ApplicationConfigStore(temporaryDirectory.resolve("config.properties"));
        panel = startPanel(CLOCK, store, ioExecutor);
        waitOnEdtUntil(() -> !panel.isBusy(), "the configuration is loaded");
    }

    @AfterEach
    void stopExecutor() {
        ioExecutor.shutdownNow();
    }

    @Test
    @DisplayName("The field captions are in sentence case and there is no separate Calendar heading")
    void captionsAndHeadings() {
        List<String> texts = onEdt(() -> descendants(panel, JLabel.class).stream().map(JLabel::getText).toList());
        assertAll(
                () -> assertTrue(texts.containsAll(CAPTIONS), texts::toString),
                () -> assertFalse(texts.contains("Calendar"), texts::toString),
                () -> assertTrue(texts.stream().noneMatch(text -> text != null && text.contains("WEEK")), texts::toString));
    }

    @Test
    @DisplayName("Spinners, buttons and the selected week field share one comfortable height")
    void controlsShareHeight() {
        onEdt(() -> {
            int expected = UIScale.scale(CalendarStyle.size(CalendarStyle.CONTROL_MINIMUM_HEIGHT))
                    + 2 * UIScale.scale(UIManager.getInt("Component.focusWidth"));
            JComponent selectedWeekField = (JComponent) captionedControl("First on-site week");
            List<JComponent> controls = List.of(panel.getRemoteWeeksSpinner(), panel.getOnSiteWeeksSpinner(),
                    selectedWeekField, panel.getResetButton(), panel.getGenerateButton(), panel.getTodayButton(),
                    panel.getPreviousMonthButton(), panel.getNextMonthButton());
            for (JComponent control : controls) {
                assertEquals(expected, control.getPreferredSize().height, control::toString);
                // Sizes come from the look and feel: nothing is pinned to a fixed maximum.
                assertFalse(control.isMaximumSizeSet(), control::toString);
            }
        });
    }

    @Test
    @DisplayName("The selected week is read-only: a label, not an editable or focusable field")
    void selectedWeekIsReadOnly() {
        onEdt(() -> {
            Container field = (Container) ((Container) captionedControl("First on-site week")).getComponent(0);
            assertAll(
                    () -> assertEquals(CalendarStyle.STYLE_READ_ONLY_FIELD,
                            ((JComponent) field).getClientProperty(FlatClientProperties.STYLE_CLASS)),
                    () -> assertInstanceOf(JLabel.class, field.getComponent(0)),
                    () -> assertFalse(field.isFocusable()));
        });
    }

    @Test
    @DisplayName("The month arrows show chevron icons and keep their tooltips and accessible names")
    void monthArrowsUseChevrons() {
        onEdt(() -> {
            JButton previous = panel.getPreviousMonthButton();
            JButton next = panel.getNextMonthButton();
            assertAll(
                    () -> assertEquals(ChevronIcon.Direction.LEFT,
                            assertInstanceOf(ChevronIcon.class, previous.getIcon()).getDirection()),
                    () -> assertEquals(ChevronIcon.Direction.RIGHT,
                            assertInstanceOf(ChevronIcon.class, next.getIcon()).getDirection()),
                    () -> assertTrue(previous.getText().isEmpty()),
                    () -> assertTrue(next.getText().isEmpty()),
                    () -> assertEquals("Previous month", previous.getToolTipText()),
                    () -> assertEquals("Next month", next.getToolTipText()),
                    () -> assertEquals("Previous month", previous.getAccessibleContext().getAccessibleName()),
                    () -> assertEquals("Next month", next.getAccessibleContext().getAccessibleName()));
        });
    }

    @Test
    @DisplayName("The month stays centered and the arrows do not move between months")
    void monthStaysCentered() {
        Rectangle firstPrevious = null;
        Rectangle firstNext = null;
        for (int month = 0; month < 12; month++) {
            Rectangle[] bounds = onEdt(() -> {
                layOut(panel, 1000, 760);
                JLabel monthLabel = descendants(panel, JLabel.class).stream()
                        .filter(label -> panel.getMonthText().equals(label.getText())).findFirst().orElseThrow();
                return new Rectangle[] {boundsInPanel(panel.getPreviousMonthButton()),
                        boundsInPanel(panel.getNextMonthButton()), boundsInPanel(monthLabel)};
            });
            int monthCenter = bounds[2].x + bounds[2].width / 2;
            assertTrue(Math.abs(monthCenter - 500) <= 2, "month centered at " + monthCenter);
            if (firstPrevious == null) {
                firstPrevious = bounds[0];
                firstNext = bounds[1];
            } else {
                assertEquals(firstPrevious, bounds[0]);
                assertEquals(firstNext, bounds[1]);
            }
            onEdt(() -> panel.getNextMonthButton().doClick(0));
        }
    }

    @Test
    @DisplayName("The settings fit on one row at the minimum width and wrap without overlapping when narrower")
    void settingsWrap() {
        List<Rectangle> wide = onEdt(() -> {
            layOut(panel, 720, 560);
            return CAPTIONS.stream().map(caption -> boundsInPanel(captionedControl(caption).getParent())).toList();
        });
        assertTrue(wide.stream().allMatch(bounds -> bounds.y == wide.getFirst().y), wide::toString);

        List<Rectangle> narrow = onEdt(() -> {
            layOut(panel, 420, 560);
            return CAPTIONS.stream().map(caption -> boundsInPanel(captionedControl(caption).getParent())).toList();
        });
        assertNotEquals(narrow.getFirst().y, narrow.getLast().y, "the fields use more than one row");
        for (int first = 0; first < narrow.size(); first++) {
            for (int second = first + 1; second < narrow.size(); second++) {
                assertFalse(narrow.get(first).intersects(narrow.get(second)), narrow::toString);
            }
        }
        // The section grows with its rows: the last field stays inside it.
        Rectangle section = onEdt(() -> boundsInPanel(sectionOf(captionedControl("First on-site week"))));
        assertTrue(section.contains(narrow.getLast()), section + " does not contain " + narrow.getLast());
    }

    @Test
    @DisplayName("At the minimum size, all six weeks show both the day number and the work mode")
    void cellsFitAtMinimumSize() {
        onEdt(() -> {
            layOut(panel, 720, 560 - 37); // the window minimum, without a typical title bar
            for (DayCell cell : panel.getCalendarPanel().getCells()) {
                Insets insets = cell.getInsets();
                int needed = insets.top + cell.getDayLabel().getPreferredSize().height
                        + cell.getModeLabel().getPreferredSize().height + insets.bottom;
                assertTrue(cell.getHeight() >= needed, cell.getDate() + ": " + cell.getHeight() + " < " + needed);
            }
        });
    }

    @ParameterizedTest(name = "{0}x{1}")
    @CsvSource({"1000, 698", "720, 523", "1853, 986"})
    @DisplayName("Both themes share the same layout: every component keeps its bounds and padding across theme changes")
    void themesShareTheLayout(int width, int height) {
        List<String> light = onEdt(() -> geometry(width, height));
        FlatLafExtension.changeTheme(ApplicationTheme.DARK, panel, panel::refreshTheme);
        List<String> dark = onEdt(() -> geometry(width, height));
        FlatLafExtension.changeTheme(ApplicationTheme.LIGHT, panel, panel::refreshTheme);
        List<String> lightAgain = onEdt(() -> geometry(width, height));
        assertAll(
                () -> assertEquals(light, dark, "Dark differs from Light"),
                () -> assertEquals(light, lightAgain, "Light differs after a round trip"));
    }

    @Test
    @DisplayName("After a theme change, all six weeks still show the work mode at the minimum size")
    void cellsFitAtMinimumSizeInDarkTheme() {
        FlatLafExtension.changeTheme(ApplicationTheme.DARK, panel, panel::refreshTheme);
        cellsFitAtMinimumSize();
    }

    @Test
    @DisplayName("Marking today makes the number bold without moving the cell content")
    void todayKeepsCellLayout() {
        onEdt(() -> {
            List<DayCell> cells = panel.getCalendarPanel().getCells();
            DayCell today = cells.stream().filter(DayCell::isToday).findFirst().orElseThrow();
            DayCell other = cells.stream().filter(cell -> !cell.isToday()).findFirst().orElseThrow();
            Font todayFont = today.getDayLabel().getFont();
            Font regularFont = other.getDayLabel().getFont();
            assertAll(
                    () -> assertEquals(other.getInsets(), today.getInsets()),
                    () -> assertTrue(todayFont.isBold()),
                    () -> assertFalse(regularFont.isBold()),
                    () -> assertEquals(regularFont.getSize(), todayFont.getSize()),
                    // The day number is larger than the text of the interface.
                    () -> assertTrue(regularFont.getSize() > UIManager.getFont("Label.font").getSize()));
        });
    }

    // ---- Helpers ------------------------------------------------------------------------

    /** Bounds and insets of every component of the laid-out panel, in tree order. */
    private List<String> geometry(int width, int height) {
        layOut(panel, width, height);
        List<String> geometry = new ArrayList<>();
        collectGeometry(panel, "", geometry);
        return geometry;
    }

    private static void collectGeometry(Container container, String path, List<String> geometry) {
        Component[] children = container.getComponents();
        for (int index = 0; index < children.length; index++) {
            Component child = children[index];
            String childPath = path + "/" + index + ":" + child.getClass().getSimpleName();
            Rectangle bounds = child.getBounds();
            Insets insets = child instanceof JComponent component ? component.getInsets() : new Insets(0, 0, 0, 0);
            geometry.add(childPath + " " + bounds.x + "," + bounds.y + " " + bounds.width + "x" + bounds.height
                    + " insets " + insets.top + "," + insets.left + "," + insets.bottom + "," + insets.right);
            if (child instanceof Container childContainer && !(child instanceof javax.swing.JSpinner)) {
                collectGeometry(childContainer, childPath, geometry);
            }
        }
    }

    /** Lays out the whole panel at a size; wrapping layouts need a few passes to settle. */
    private static void layOut(Container root, int width, int height) {
        root.setSize(width, height);
        for (int pass = 0; pass < 3; pass++) {
            layOutTree(root);
        }
    }

    private static void layOutTree(Container container) {
        container.doLayout();
        for (Component child : container.getComponents()) {
            if (child instanceof Container childContainer) {
                layOutTree(childContainer);
            }
        }
    }

    private Rectangle boundsInPanel(Component component) {
        return SwingUtilities.convertRectangle(component.getParent(), component.getBounds(), panel);
    }

    /** The control below a caption: the component the caption's panel holds in its center. */
    private Component captionedControl(String caption) {
        JLabel label = descendants(panel, JLabel.class).stream()
                .filter(candidate -> caption.equals(candidate.getText())).findFirst().orElseThrow();
        Container field = label.getParent();
        return Stream.of(field.getComponents()).filter(component -> component != label).findFirst().orElseThrow();
    }

    private static Container sectionOf(Component component) {
        Container parent = component.getParent();
        while (parent != null && !(parent instanceof JComponent styled
                && CalendarStyle.STYLE_SECTION.equals(styled.getClientProperty(FlatClientProperties.STYLE_CLASS)))) {
            parent = parent.getParent();
        }
        return parent;
    }

    private static <T extends Component> List<T> descendants(Container root, Class<T> type) {
        List<T> found = new ArrayList<>();
        for (Component child : root.getComponents()) {
            if (type.isInstance(child)) {
                found.add(type.cast(child));
            }
            if (child instanceof Container container) {
                found.addAll(descendants(container, type));
            }
        }
        return found;
    }
}
