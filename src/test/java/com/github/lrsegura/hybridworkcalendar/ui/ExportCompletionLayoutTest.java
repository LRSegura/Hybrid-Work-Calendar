package com.github.lrsegura.hybridworkcalendar.ui;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static com.github.lrsegura.hybridworkcalendar.ui.SwingTestSupport.onEdt;

import java.awt.Component;
import java.awt.Container;
import java.awt.Dimension;
import java.awt.FontMetrics;
import java.awt.Insets;
import java.awt.Rectangle;
import java.awt.event.FocusEvent;
import java.awt.event.MouseWheelEvent;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.SwingUtilities;
import javax.swing.plaf.basic.BasicHTML;
import javax.swing.text.View;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

import com.formdev.flatlaf.util.UIScale;
import com.github.lrsegura.hybridworkcalendar.i18n.ApplicationLanguage;
import com.github.lrsegura.hybridworkcalendar.i18n.LocalizedMessage;
import com.github.lrsegura.hybridworkcalendar.i18n.Messages;

/**
 * The export confirmation in the space a screen leaves it (RF-23), at 100% to 200% scaling: the
 * actions are always whole, and every text is shown or can be scrolled to. The panel is given the
 * size of the content area, as the dialog does, rather than the size it prefers.
 */
@ExtendWith(FlatLafExtension.class)
class ExportCompletionLayoutTest {

    private static final String SCALE_PROPERTY = "flatlaf.uiScale";
    private static final Dimension NARROW = new Dimension(800, 600);
    private static final Dimension LOW = new Dimension(1024, 550);
    private static final Dimension LARGE = new Dimension(1900, 1000);
    private static final String LONG_REASON = "Failed to show URI: no application is registered for it. ".repeat(20);

    @TempDir
    Path folder;

    private final FakeDesktop desktop = new FakeDesktop();
    private final ManualExecutor executor = new ManualExecutor();
    private final String previousScale = System.getProperty(SCALE_PROPERTY);
    private Path file;

    @BeforeEach
    void createFile() throws IOException {
        // Long, but a name every file system takes, with characters of several scripts and of HTML.
        file = Files.createFile(Files.createDirectories(folder.resolve("Mis exportaciones de prueba ñ 日本 <b>&amp;".repeat(2))
                .resolve("otra carpeta con un nombre bastante largo ".repeat(4) + "x")).resolve("calendario-laboral-2027-01.pdf"));
    }

    @AfterEach
    void restoreScale() {
        if (previousScale == null) {
            System.clearProperty(SCALE_PROPERTY);
        } else {
            System.setProperty(SCALE_PROPERTY, previousScale);
        }
        onEdt(() -> Appearance.install());
        assertEquals(1f, UIScale.getUserScaleFactor(), 0.3f, "the scale of the other tests is back");
    }

    private static void install(ApplicationTheme theme, int percent) {
        System.setProperty(SCALE_PROPERTY, percent + "%");
        onEdt(() -> Appearance.install(theme));
        assertEquals(percent / 100f, UIScale.getUserScaleFactor(), 0.001f, "the scale is in use");
    }

    static Stream<Arguments> looks() {
        List<Arguments> looks = new ArrayList<>();
        for (int percent : new int[] {100, 150, 200}) {
            for (ApplicationTheme theme : ApplicationTheme.values()) {
                for (ApplicationLanguage language : ApplicationLanguage.values()) {
                    looks.add(Arguments.of(percent, theme, language));
                }
            }
        }
        return looks.stream();
    }

    // ---- The panel in a dialog of a given content area --------------------------------------

    private ExportCompletionPanel create(Path target, boolean cleanupNote, ApplicationLanguage language) {
        Optional<LocalizedMessage> note = cleanupNote ? Optional.of(LocalizedMessage.of("export.cleanupNote",
                target.resolveSibling(".calendario.123.tmp"), LONG_REASON)) : Optional.empty();
        return onEdt(() -> new ExportCompletionPanel(new ExportCompletion(target, note,
                LocalizedMessage.of("status.languageSaved")), new ExportedFileLauncher(desktop), executor, () -> { },
                Messages.of(language)));
    }

    /** Sizes the panel as the dialog does in this area, now and whenever it asks for another size. */
    private static Dimension show(ExportCompletionPanel panel, Dimension available) {
        return onEdt(() -> {
            panel.setLayoutListener(() -> fit(panel, available));
            return fit(panel, available);
        });
    }

    private static Dimension fit(ExportCompletionPanel panel, Dimension available) {
        Dimension size = panel.sizeWithin(available);
        panel.setSize(size);
        layOut(panel);
        List<Rectangle> outer = outerBounds(panel);
        // The scroll bar of a text narrows it once it appears, which changes its lines: two more
        // passes, as in a window. Then nothing moves, and what is around the texts never did.
        layOut(panel);
        layOut(panel);
        List<Rectangle> settled = bounds(panel, new ArrayList<>());
        layOut(panel);
        assertEquals(settled, bounds(panel, new ArrayList<>()), "the layout is stable");
        assertEquals(outer, outerBounds(panel), "the texts and actions keep their places");
        assertEquals(size, panel.sizeWithin(available), "and so is its size");
        return size;
    }

    private static List<Rectangle> outerBounds(ExportCompletionPanel panel) {
        List<Rectangle> found = new ArrayList<>();
        for (Component child : List.of(panel.getOpenButton(), panel.getFolderButton(), panel.getCloseButton(),
                information(panel), information(panel).getViewport().getView())) {
            found.add(in(panel, child));
        }
        visibleTexts(panel).forEach(text -> found.add(text.getBounds()));
        return found;
    }

    private static void layOut(Component component) {
        component.doLayout();
        if (component instanceof Container container) {
            for (Component child : container.getComponents()) {
                layOut(child);
            }
        }
    }

    private static List<Rectangle> bounds(Container container, List<Rectangle> found) {
        for (Component child : container.getComponents()) {
            found.add(child.getBounds());
            if (child instanceof Container nested) {
                bounds(nested, found);
            }
        }
        return found;
    }

    private void click(JButton button) {
        onEdt(() -> button.doClick(0));
        executor.runNext();
        onEdt(() -> { });
        // The outcome is scrolled into view after the dialog made room for it.
        onEdt(() -> { });
    }

    // ---- What must hold in any area --------------------------------------------------------

    private static List<JButton> buttons(ExportCompletionPanel panel) {
        return List.of(panel.getOpenButton(), panel.getFolderButton(), panel.getCloseButton());
    }

    private static void assertUsable(ExportCompletionPanel panel, Dimension available) {
        onEdt(() -> {
            assertTrue(panel.getWidth() <= available.width && panel.getHeight() <= available.height,
                    () -> panel.getSize() + " within " + available);
            assertActions(panel);
            assertTexts(panel);
        });
    }

    /** Every button is whole in each of its containers, with its whole label, and over no other. */
    private static void assertActions(ExportCompletionPanel panel) {
        for (JButton button : buttons(panel)) {
            for (Component child = button; child != panel; child = child.getParent()) {
                Container parent = child.getParent();
                assertTrue(new Rectangle(parent.getSize()).contains(child.getBounds()),
                        button.getText() + ": " + child.getBounds() + " in " + parent.getSize());
                assertFalse(parent instanceof JScrollPane, "the actions are outside what scrolls");
            }
            FontMetrics metrics = button.getFontMetrics(button.getFont());
            Insets insets = button.getInsets();
            assertTrue(button.getWidth() - insets.left - insets.right >= metrics.stringWidth(button.getText())
                    && button.getHeight() >= metrics.getHeight(), button.getText() + " " + button.getSize());
            for (JButton other : buttons(panel)) {
                assertTrue(other == button || !in(panel, other).intersects(in(panel, button)), "buttons overlap");
            }
            assertFalse(in(panel, button).intersects(in(panel, information(panel))), "text under " + button.getText());
        }
    }

    /** Texts follow each other, at their full size, within the area that scrolls to all of them. */
    private static void assertTexts(ExportCompletionPanel panel) {
        JScrollPane information = information(panel);
        Component content = information.getViewport().getView();
        assertTrue(information.getViewport().getHeight() >= 3 * lineHeight(panel), "room to read: "
                + information.getViewport().getSize());
        assertEquals(information.getViewport().getWidth(), content.getWidth(), "nothing beside the visible width");
        assertEquals(content.getHeight() > information.getViewport().getHeight(),
                information.getVerticalScrollBar().isVisible(), "it scrolls when needed, and only then");
        int bottom = 0;
        List<Component> texts = visibleTexts(panel);
        for (Component text : texts) {
            Rectangle bounds = SwingUtilities.convertRectangle(text.getParent(), text.getBounds(), content);
            assertTrue(bounds.y >= bottom && bounds.height >= lineHeight(panel) * 9 / 10 && bounds.width > 0,
                    text + " after " + bottom);
            assertTrue(new Rectangle(content.getSize()).contains(bounds), bounds + " in " + content.getSize());
            bottom = bounds.y + bounds.height;
            if (text instanceof JScrollPane block) {
                JTextArea area = (JTextArea) block.getViewport().getView();
                assertEquals(block.getViewport().getWidth(), area.getWidth(), "wrapped to the visible width");
                assertEquals(area.getHeight() > block.getViewport().getHeight(), block.getVerticalScrollBar().isVisible(),
                        "a text that does not fit scrolls: " + area.getText());
            } else {
                JLabel label = (JLabel) text;
                View view = (View) label.getClientProperty(BasicHTML.propertyKey);
                if (view == null) {
                    assertTrue(label.getWidth() >= label.getPreferredSize().width, label.getText() + " is whole");
                } else {
                    view.setSize(label.getWidth(), 0);
                    assertTrue(view.getMinimumSpan(View.X_AXIS) <= label.getWidth()
                            && view.getPreferredSpan(View.Y_AXIS) <= label.getHeight(), label.getText() + " wraps whole");
                }
            }
        }
    }

    private static List<Component> visibleTexts(ExportCompletionPanel panel) {
        List<Component> texts = new ArrayList<>();
        for (Component child : ((Container) information(panel).getViewport().getView()).getComponents()) {
            if (child.isVisible()) {
                texts.add(child);
            }
        }
        return texts;
    }

    private static int lineHeight(ExportCompletionPanel panel) {
        JTextArea area = panel.getFileArea();
        return area.getFontMetrics(area.getFont()).getHeight();
    }

    private static JScrollPane block(JTextArea area) {
        return (JScrollPane) SwingUtilities.getAncestorOfClass(JScrollPane.class, area);
    }

    private static JScrollPane information(ExportCompletionPanel panel) {
        return (JScrollPane) SwingUtilities.getAncestorOfClass(JScrollPane.class, block(panel.getFileArea()));
    }

    private static Rectangle in(ExportCompletionPanel panel, Component component) {
        return SwingUtilities.convertRectangle(component.getParent(), component.getBounds(), panel);
    }

    /** Whether all of a text block is in the part of the information that is scrolled into view. */
    private static boolean inView(ExportCompletionPanel panel, JTextArea area) {
        return information(panel).getViewport().getViewRect().contains(block(area).getBounds());
    }

    // ---- Constrained and large areas -------------------------------------------------------

    @ParameterizedTest(name = "{0}%, {1}, {2}")
    @MethodSource("looks")
    @DisplayName("Any text and outcome in the reproduced and smaller areas: whole actions, and texts that can all be reached")
    void constrained(int percent, ApplicationTheme theme, ApplicationLanguage language) {
        install(theme, percent);
        for (Dimension available : List.of(NARROW, LOW, new Dimension(640, 480), LARGE)) {
            for (boolean note : new boolean[] {false, true}) {
                ExportCompletionPanel panel = create(file, note, language);
                show(panel, available);
                assertUsable(panel, available);
                desktop.failure = new IOException(LONG_REASON);
                click(panel.getOpenButton());
                assertUsable(panel, available);
                assertTrue(onEdt(() -> inView(panel, panel.getResultArea())), "the outcome is scrolled into view");
                click(panel.getOpenButton());
                assertUsable(panel, available);
                assertEquals(Messages.of(language).text("export.done.opened"), onEdt(() -> panel.getResultArea().getText()));
            }
        }
    }

    @ParameterizedTest(name = "{0}%, {1}, {2}")
    @MethodSource("looks")
    @DisplayName("With enough room: one row of actions, the preferred size, and no scroll bar for a usual path")
    void normal(int percent, ApplicationTheme theme, ApplicationLanguage language) {
        install(theme, percent);
        ExportCompletionPanel panel = create(Path.of("/home/user/Documents/calendario-laboral-2027-01.pdf"), false, language);
        Dimension size = show(panel, LARGE);
        assertUsable(panel, LARGE);
        onEdt(() -> assertAll(
                () -> assertEquals(panel.getPreferredSize(), size),
                () -> assertTrue(size.width <= UIScale.scale(620) && size.height <= UIScale.scale(220), "compact: " + size),
                () -> assertEquals(1, buttons(panel).stream().map(Component::getY).distinct().count(), "one row"),
                () -> assertFalse(information(panel).getVerticalScrollBar().isVisible()),
                () -> assertFalse(block(panel.getFileArea()).getVerticalScrollBar().isVisible())));
    }

    @ParameterizedTest(name = "{0}%, {1}, {2}")
    @MethodSource("looks")
    @DisplayName("The title bar, whenever and whatever it is, takes nothing from the content: all the texts without scrolling")
    void frames(int percent, ApplicationTheme theme, ApplicationLanguage language) {
        install(theme, percent);
        ExportCompletionPanel panel = create(Path.of("/home/user/Documents/calendario-laboral-2027-01.pdf"), false, language);
        // The usable areas of a main screen under a top bar, and of one to its left and above.
        for (Rectangle usable : List.of(new Rectangle(0, 32, 1600, 968), new Rectangle(-2560, -300, 2560, 1440))) {
            Dimension unknown = onEdt(() -> ExportCompletionDialog.contentSize(panel, usable, new Insets(0, 0, 0, 0)));
            // Not known yet, one of this desktop, one with borders, and one no system should tell.
            for (Insets frame : List.of(new Insets(0, 0, 0, 0), new Insets(37, 0, 0, 0), new Insets(60, 8, 8, 8),
                    new Insets(-5, -5, -5, -5))) {
                Dimension content = onEdt(() -> ExportCompletionDialog.contentSize(panel, usable, frame));
                assertEquals(unknown, content, "with " + frame);
                show(panel, content);
                assertUsable(panel, content);
                onEdt(() -> assertFalse(information(panel).getVerticalScrollBar().isVisible(), "with " + frame));
            }
        }
        assertEquals(onEdt(() -> panel.getPreferredSize()), onEdt(() -> ExportCompletionDialog.contentSize(panel, null,
                new Insets(37, 0, 0, 0))), "a screen that is not known sets no limit");
    }

    @Test
    @DisplayName("On a small screen the content and the frame fit together, and the content still ends with whole actions")
    void framesOnSmallScreens() {
        install(ApplicationTheme.LIGHT, 200);
        ExportCompletionPanel panel = create(file, true, ApplicationLanguage.SPANISH);
        for (Rectangle usable : List.of(new Rectangle(0, 32, 800, 568), new Rectangle(-1024, 600, 1024, 550))) {
            for (Insets frame : List.of(new Insets(0, 0, 0, 0), new Insets(74, 0, 0, 0), new Insets(56, 16, 16, 16))) {
                Dimension content = onEdt(() -> ExportCompletionDialog.contentSize(panel, usable, frame));
                assertTrue(content.width + frame.left + frame.right <= usable.width
                        && content.height + frame.top + frame.bottom <= usable.height, content + " in " + usable + " with " + frame);
                show(panel, content);
                assertUsable(panel, content);
            }
        }
    }

    @Test
    @DisplayName("An outcome makes room for itself, a shorter one gives it back, and asking again changes nothing")
    void sizeFollowsOutcome() {
        install(ApplicationTheme.DARK, 100);
        ExportCompletionPanel panel = create(file, false, ApplicationLanguage.ENGLISH);
        Dimension first = show(panel, LARGE);
        click(panel.getOpenButton());
        Dimension opened = onEdt(() -> panel.getSize());
        desktop.failure = new IOException(LONG_REASON);
        click(panel.getOpenButton());
        Dimension failed = onEdt(() -> panel.getSize());
        click(panel.getOpenButton());
        assertAll(
                () -> assertTrue(first.height < opened.height && opened.height < failed.height, first + " " + opened + " " + failed),
                () -> assertEquals(opened, onEdt(() -> panel.getSize())),
                () -> assertEquals(first.width, failed.width));
        assertUsable(panel, LARGE);
    }

    @Test
    @DisplayName("The reproduced case: at 200% in Spanish the actions take the rows they need in 800 pixels")
    void wrappedActions() {
        install(ApplicationTheme.LIGHT, 200);
        ExportCompletionPanel panel = create(file, true, ApplicationLanguage.SPANISH);
        show(panel, NARROW);
        assertUsable(panel, NARROW);
        onEdt(() -> {
            assertTrue(buttons(panel).stream().map(Component::getY).distinct().count() > 1, "more than one row");
            // Reading order, which the Tab key follows: down, then to the right.
            List<JButton> ordered = buttons(panel).stream()
                    .sorted((a, b) -> a.getY() != b.getY() ? a.getY() - b.getY() : a.getX() - b.getX()).toList();
            assertEquals(buttons(panel), ordered);
        });
    }

    @ParameterizedTest
    @ValueSource(ints = {100, 200})
    @DisplayName("Once the file is gone, Open folder fits too, and works")
    void openFolder(int percent) throws IOException {
        install(ApplicationTheme.DARK, percent);
        Files.delete(file);
        for (ApplicationLanguage language : ApplicationLanguage.values()) {
            ExportCompletionPanel panel = create(file, true, language);
            show(panel, NARROW);
            click(panel.getFolderButton());
            assertEquals(Messages.of(language).text("export.done.openFolder"), onEdt(() -> panel.getFolderButton().getText()));
            assertUsable(panel, NARROW);
            desktop.requests.clear();
            click(panel.getFolderButton());
            assertEquals(List.of("open " + file.getParent()), desktop.requests);
            assertUsable(panel, NARROW);
        }
    }

    @Test
    @DisplayName("A path of thousands of characters is whole, plain text, and changes neither the width nor the limits")
    void veryLongPath() {
        install(ApplicationTheme.LIGHT, 200);
        Path path = Path.of("/" + "<html>ñ 日 🗓 'x' $(y)/".repeat(200) + "end.pdf");
        for (Dimension available : List.of(NARROW, LOW, LARGE)) {
            ExportCompletionPanel panel = create(path, true, ApplicationLanguage.SPANISH);
            Dimension size = show(panel, available);
            assertUsable(panel, available);
            assertTrue(size.width <= UIScale.scale(620), "width " + size.width);
            onEdt(() -> {
                JTextArea area = panel.getFileArea();
                area.selectAll();
                assertAll(
                        () -> assertEquals(path.toString(), area.getSelectedText()),
                        () -> assertTrue(block(area).getVerticalScrollBar().isVisible()));
            });
        }
    }

    // ---- Reaching the texts ----------------------------------------------------------------

    @Test
    @DisplayName("A text that takes the focus is scrolled into view, the first one with its heading")
    void focusedText() {
        install(ApplicationTheme.LIGHT, 200);
        ExportCompletionPanel panel = create(file, true, ApplicationLanguage.SPANISH);
        show(panel, new Dimension(800, 520));
        for (JTextArea area : List.of(panel.getCleanupArea(), panel.getFileArea())) {
            onEdt(() -> {
                for (var listener : area.getFocusListeners()) {
                    if (listener.getClass().getName().contains("ExportCompletionPanel")) {
                        listener.focusGained(new FocusEvent(area, FocusEvent.FOCUS_GAINED));
                    }
                }
                Rectangle view = information(panel).getViewport().getViewRect();
                assertTrue(view.intersects(block(area).getBounds()), view + " " + block(area).getBounds());
                assertTrue(inView(panel, area) || view.height < block(area).getHeight(), "whole if it can be");
            });
        }
        assertEquals(0, onEdt(() -> information(panel).getViewport().getViewPosition().y));
        assertEquals(0, executor.pendingCount(), "nothing is launched");
    }

    @Test
    @DisplayName("The wheel over a text scrolls it, and all the information once that text ends or if it does not scroll")
    void wheel() {
        install(ApplicationTheme.LIGHT, 200);
        ExportCompletionPanel panel = create(Path.of("/" + "long name/".repeat(80)), true, ApplicationLanguage.SPANISH);
        show(panel, new Dimension(800, 420));
        onEdt(() -> {
            JScrollPane text = block(panel.getFileArea());
            JScrollPane information = information(panel);
            assertTrue(text.getVerticalScrollBar().isVisible() && information.getVerticalScrollBar().isVisible());
            turn(text, 1);
            assertTrue(text.getVerticalScrollBar().getValue() > 0);
            assertEquals(0, information.getVerticalScrollBar().getValue(), "one of them at a time");
            text.getVerticalScrollBar().setValue(text.getVerticalScrollBar().getMaximum());
            turn(text, 1);
            int scrolled = information.getVerticalScrollBar().getValue();
            assertTrue(scrolled > 0);
            text.getVerticalScrollBar().setValue(0);
            turn(text, -1);
            assertTrue(information.getVerticalScrollBar().getValue() < scrolled);
        });
    }

    private static void turn(Component target, int notches) {
        target.dispatchEvent(new MouseWheelEvent(target, MouseWheelEvent.MOUSE_WHEEL, 0, 0, 5, 5, 0, false,
                MouseWheelEvent.WHEEL_UNIT_SCROLL, 3, notches));
    }
}
