package com.github.lrsegura.hybridworkcalendar.ui;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static com.github.lrsegura.hybridworkcalendar.ui.SwingTestSupport.onEdt;

import java.awt.Component;
import java.awt.Container;
import java.awt.Dimension;
import java.awt.FontMetrics;
import java.awt.event.ActionEvent;
import java.awt.event.KeyEvent;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;

import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.KeyStroke;
import javax.swing.SwingUtilities;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import com.formdev.flatlaf.util.UIScale;
import com.github.lrsegura.hybridworkcalendar.i18n.ApplicationLanguage;
import com.github.lrsegura.hybridworkcalendar.i18n.LocalizedMessage;
import com.github.lrsegura.hybridworkcalendar.i18n.Messages;

/**
 * The content of the export confirmation, without a dialog (RF-23): what it shows, the keyboard,
 * and its requests to a recorded desktop, which run when the test decides.
 */
@ExtendWith(FlatLafExtension.class)
class ExportCompletionPanelTest {

    private static final LocalizedMessage STATUS = LocalizedMessage.of("status.languageSaved");

    @TempDir
    Path folder;

    private final FakeDesktop desktop = new FakeDesktop();
    private final ManualExecutor executor = new ManualExecutor();
    private final AtomicInteger closed = new AtomicInteger();
    private Path file;

    @BeforeEach
    void createFile() throws IOException {
        file = Files.createFile(folder.resolve("my year.pdf"));
    }

    private ExportCompletionPanel create(ExportCompletion completion, ApplicationLanguage language) {
        return onEdt(() -> new ExportCompletionPanel(completion, new ExportedFileLauncher(desktop), executor,
                closed::incrementAndGet, Messages.of(language)));
    }

    private ExportCompletionPanel create() {
        return create(new ExportCompletion(file, Optional.empty(), STATUS), ApplicationLanguage.ENGLISH);
    }

    private static void click(JButton button) {
        onEdt(() -> button.doClick(0));
    }

    /** Runs what the desktop was asked for, then what follows on the EDT. */
    private void answer() {
        executor.runNext();
        onEdt(() -> { });
    }

    private static String result(ExportCompletionPanel panel) {
        return onEdt(() -> panel.getResultArea().getText());
    }

    // ---- Content ---------------------------------------------------------------------------

    @Test
    @DisplayName("English: where the file is as selectable plain text, and three actions with names, mnemonics and descriptions")
    void english() {
        ExportCompletionPanel panel = create();
        onEdt(() -> assertAll(
                () -> assertEquals(List.of("Calendar exported successfully.", "Saved to:"), labels(panel)),
                () -> assertEquals(file.toString(), panel.getFileArea().getText()),
                () -> assertFalse(panel.getFileArea().isEditable()),
                () -> assertTrue(panel.getFileArea().isFocusable(), "it can be selected and copied with the keyboard"),
                () -> assertEquals("Exported file", panel.getFileArea().getAccessibleContext().getAccessibleName()),
                () -> assertFalse(shown(panel.getCleanupArea())),
                () -> assertFalse(shown(panel.getResultArea())),
                () -> assertButton("Open file", KeyEvent.VK_O, panel.getOpenButton()),
                () -> assertButton("Show in folder", KeyEvent.VK_S, panel.getFolderButton()),
                () -> assertButton("Close", KeyEvent.VK_C, panel.getCloseButton())));
        assertEquals(0, executor.pendingCount(), "the desktop is not asked for anything by itself");
    }

    @Test
    @DisplayName("Spanish, with a temporary file left behind: the note is shown next to the file, which is still the target")
    void spanishWithCleanupNote() {
        ExportCompletionPanel panel = create(new ExportCompletion(file, Optional.of(LocalizedMessage.of(
                "export.cleanupNote", folder.resolve(".x.tmp"), LocalizedMessage.of("file.problem.permissionDenied.short"))),
                STATUS), ApplicationLanguage.SPANISH);
        onEdt(() -> assertAll(
                () -> assertEquals(List.of("Calendario exportado correctamente.", "Guardado en:"), labels(panel)),
                () -> assertTrue(shown(panel.getCleanupArea())),
                () -> assertEquals("No se pudo eliminar su archivo temporal " + folder.resolve(".x.tmp")
                        + " (permiso denegado); puedes borrarlo.", panel.getCleanupArea().getText()),
                () -> assertButton("Abrir archivo", KeyEvent.VK_A, panel.getOpenButton()),
                () -> assertButton("Mostrar en carpeta", KeyEvent.VK_M, panel.getFolderButton()),
                () -> assertButton("Cerrar", KeyEvent.VK_C, panel.getCloseButton())));
        click(panel.getOpenButton());
        answer();
        assertAll(
                () -> assertEquals(List.of("open " + file), desktop.requests),
                () -> assertEquals("Se pidió al sistema que abra el archivo.", result(panel)));
    }

    private static void assertButton(String text, int mnemonic, JButton button) {
        assertAll(
                () -> assertEquals(text, button.getText()),
                () -> assertEquals(mnemonic, button.getMnemonic()),
                () -> assertEquals(text, button.getAccessibleContext().getAccessibleName()),
                () -> assertFalse(button.getAccessibleContext().getAccessibleDescription().isBlank()),
                () -> assertEquals(button.getToolTipText(), button.getAccessibleContext().getAccessibleDescription()));
    }

    @ParameterizedTest
    @EnumSource(ApplicationTheme.class)
    @DisplayName("Texts fit in both languages and themes, and a very long path or failure scrolls instead of growing the dialog")
    void layout(ApplicationTheme theme) {
        onEdt(() -> Appearance.changeTheme(theme, () -> { }));
        Path longPath = folder.resolve("a".repeat(200)).resolve("<html><b>" + "b".repeat(2000) + ".pdf");
        for (ApplicationLanguage language : ApplicationLanguage.values()) {
            Dimension normal = laidOut(create(new ExportCompletion(file, Optional.empty(), STATUS), language));
            ExportCompletionPanel panel = create(new ExportCompletion(longPath, Optional.of(LocalizedMessage.of(
                    "export.cleanupNote", longPath, "x".repeat(3000))), STATUS), language);
            Dimension size = laidOut(panel);
            onEdt(() -> assertAll(
                    () -> assertEquals(longPath.toString(), panel.getFileArea().getText(), "whole, and not as HTML"),
                    () -> assertEquals(normal.width, size.width, "no width depends on a path"),
                    () -> assertTrue(size.width <= UIScale.scale(620), "width " + size.width),
                    () -> assertTrue(size.height <= UIScale.scale(420), "height " + size.height),
                    () -> assertTrue(scrollPane(panel.getFileArea()).getVerticalScrollBar().isVisible()),
                    () -> assertEquals(0, panel.getFileArea().getCaretPosition(), "its beginning is in view"),
                    () -> {
                        for (JButton button : List.of(panel.getOpenButton(), panel.getFolderButton(), panel.getCloseButton())) {
                            FontMetrics metrics = button.getFontMetrics(button.getFont());
                            assertTrue(button.getWidth() >= metrics.stringWidth(button.getText())
                                    && button.getX() >= 0 && button.getX() + button.getWidth() <= size.width
                                    && button.getY() == panel.getCloseButton().getY(), button.getText());
                        }
                    }));
        }
    }

    @Test
    @DisplayName("A path that ends exactly at the edge of the text is shown whole, without scrolling")
    void pathAtTheEdge() {
        ExportCompletionPanel usual = create();
        laidOut(usual);
        JTextArea sample = usual.getFileArea();
        FontMetrics metrics = onEdt(() -> sample.getFontMetrics(sample.getFont()));
        int width = onEdt(sample::getWidth);
        for (int missing = 0; missing <= 2; missing++) {
            Path path = Path.of(textOfWidth(width - missing, metrics));
            ExportCompletionPanel panel = create(new ExportCompletion(path, Optional.empty(), STATUS), ApplicationLanguage.ENGLISH);
            laidOut(panel);
            assertFalse(onEdt(() -> scrollPane(panel.getFileArea()).getVerticalScrollBar().isVisible()), missing + " px left");
        }
    }

    /** A path as wide as asked, in pixels. */
    private static String textOfWidth(int width, FontMetrics metrics) {
        String filled = "/" + "a".repeat((width - 40) / metrics.charWidth('a'));
        for (char first : "iltmw.".toCharArray()) {
            for (char second : "aemrsk".toCharArray()) {
                for (int firsts = 0; firsts < 12; firsts++) {
                    for (int seconds = 0; seconds < 12; seconds++) {
                        String text = filled + String.valueOf(first).repeat(firsts) + String.valueOf(second).repeat(seconds);
                        if (metrics.stringWidth(text) == width) {
                            return text;
                        }
                    }
                }
            }
        }
        throw new AssertionError("No text is " + width + " px wide.");
    }

    private static Dimension laidOut(ExportCompletionPanel panel) {
        return onEdt(() -> {
            Dimension size = panel.getPreferredSize();
            panel.setSize(size);
            // Twice, as a scroll bar that appears narrows its text.
            layOut(panel);
            layOut(panel);
            return size;
        });
    }

    private static void layOut(Component component) {
        component.doLayout();
        if (component instanceof Container container) {
            for (Component child : container.getComponents()) {
                layOut(child);
            }
        }
    }

    // ---- Keyboard and closing --------------------------------------------------------------

    @Test
    @DisplayName("Tab goes from the path to the actions and Close; Enter presses an action only while it has the focus")
    void keyboard() {
        ExportCompletionPanel panel = create();
        onEdt(() -> {
            assertEquals(List.of(panel.getFileArea(), panel.getOpenButton(), panel.getFolderButton(), panel.getCloseButton()),
                    focusable(panel, new ArrayList<>()));
            for (JButton button : List.of(panel.getOpenButton(), panel.getFolderButton())) {
                press(button, KeyEvent.VK_ENTER, false, JComponent.WHEN_FOCUSED);
                press(button, KeyEvent.VK_ENTER, true, JComponent.WHEN_FOCUSED);
                assertEquals(null, button.getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW)
                        .get(KeyStroke.getKeyStroke(KeyEvent.VK_ENTER, 0)));
            }
        });
        // The second one waits for the first: one request at a time.
        assertEquals(1, executor.pendingCount());
        assertEquals(0, closed.get());
    }

    private static void press(JComponent component, int key, boolean released, int condition) {
        KeyStroke stroke = KeyStroke.getKeyStroke(key, 0, released);
        Object binding = component.getInputMap(condition).get(stroke);
        assertTrue(binding != null, () -> stroke + " is not bound");
        assertTrue(SwingUtilities.notifyAction(component.getActionMap().get(binding), stroke,
                new KeyEvent(component, released ? KeyEvent.KEY_RELEASED : KeyEvent.KEY_PRESSED, 0, 0, key, '\n'), component, 0));
    }

    private static List<Component> focusable(Container container, List<Component> found) {
        for (Component child : container.getComponents()) {
            if (child.isVisible() && child.isFocusable() && (child instanceof JButton || child instanceof JTextArea)) {
                found.add(child);
            } else if (child.isVisible() && child instanceof Container nested) {
                focusable(nested, found);
            }
        }
        return found;
    }

    @Test
    @DisplayName("Close and Escape close it and ask the desktop for nothing")
    void close() {
        ExportCompletionPanel panel = create();
        click(panel.getCloseButton());
        assertEquals(1, closed.get());
        ExportCompletionPanel other = create();
        onEdt(() -> {
            Object binding = other.getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW).get(KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0));
            other.getActionMap().get(binding).actionPerformed(new ActionEvent(other, ActionEvent.ACTION_PERFORMED, ""));
        });
        assertAll(
                () -> assertEquals(2, closed.get()),
                () -> assertEquals(0, executor.pendingCount()),
                () -> assertEquals(List.of(), desktop.requests));
    }

    // ---- Requests --------------------------------------------------------------------------

    @Test
    @DisplayName("Requests run off the EDT, one at a time; both actions stay available after a success")
    void requests() {
        ExportCompletionPanel panel = create();
        AtomicInteger layouts = new AtomicInteger();
        onEdt(() -> panel.setLayoutListener(layouts::incrementAndGet));
        click(panel.getOpenButton());
        click(panel.getOpenButton());
        click(panel.getFolderButton());
        assertAll(
                () -> assertEquals(1, executor.pendingCount(), "repeated clicks start nothing"),
                () -> assertEquals("Waiting for the system...", result(panel)),
                () -> assertTrue(onEdt(() -> shown(panel.getResultArea()) && panel.getCloseButton().isEnabled())));
        answer();
        assertEquals("The system was asked to open the file.", result(panel));
        click(panel.getFolderButton());
        answer();
        assertAll(
                () -> assertEquals("The system was asked to show the file in its folder.", result(panel)),
                () -> assertEquals(List.of("open " + file, "reveal " + file), desktop.requests),
                () -> assertEquals(List.of(), desktop.onEdt),
                () -> assertEquals(4, layouts.get(), "the dialog makes room for each text"),
                () -> assertEquals(0, closed.get(), "the confirmation stays open"));
    }

    @Test
    @DisplayName("A failure is told as an error and can be retried; the confirmation still says the calendar was exported")
    void failureAndRetry() {
        ExportCompletionPanel panel = create();
        desktop.failure = new IOException("no application");
        click(panel.getOpenButton());
        answer();
        assertAll(
                () -> assertEquals("The file could not be opened (no application). It is still saved at the location above.",
                        result(panel)),
                () -> assertEquals(CalendarStyle.color(CalendarStyle.STATUS_ERROR_TEXT),
                        onEdt(() -> panel.getResultArea().getForeground())),
                () -> assertEquals("Calendar exported successfully.", onEdt(() -> labels(panel).getFirst())),
                () -> assertTrue(Files.exists(file)));
        click(panel.getOpenButton());
        answer();
        assertAll(
                () -> assertEquals("The system was asked to open the file.", result(panel)),
                () -> assertNotEquals(CalendarStyle.color(CalendarStyle.STATUS_ERROR_TEXT),
                        onEdt(() -> panel.getResultArea().getForeground())));
    }

    @Test
    @DisplayName("Once the file is gone, the folder button opens the folder, only when pressed")
    void missingFile() throws IOException {
        ExportCompletionPanel panel = create();
        Files.delete(file);
        click(panel.getFolderButton());
        answer();
        onEdt(() -> assertButton("Open folder", KeyEvent.VK_F, panel.getFolderButton()));
        assertEquals(List.of(), desktop.requests);
        click(panel.getFolderButton());
        answer();
        assertAll(
                () -> assertEquals(List.of("open " + folder), desktop.requests),
                () -> assertEquals("Show in folder", onEdt(() -> panel.getFolderButton().getText())));
    }

    @Test
    @DisplayName("Dismissed during a request: its late outcome changes nothing, and nothing else starts")
    void dismissedMeanwhile() {
        ExportCompletionPanel panel = create();
        AtomicInteger layouts = new AtomicInteger();
        click(panel.getOpenButton());
        onEdt(() -> panel.setLayoutListener(layouts::incrementAndGet));
        click(panel.getCloseButton());
        assertEquals(1, closed.get(), "Close does not wait for the desktop");
        answer();
        click(panel.getFolderButton());
        assertAll(
                () -> assertEquals("Waiting for the system...", result(panel)),
                () -> assertEquals(0, layouts.get()),
                () -> assertEquals(0, executor.pendingCount()));
    }

    /** The labels as they are read out: the text of one that wraps is HTML. */
    private static List<String> labels(Container container) {
        List<String> texts = new ArrayList<>();
        for (Component child : container.getComponents()) {
            if (child instanceof JLabel label) {
                texts.add(label.getAccessibleContext().getAccessibleName());
            } else if (child instanceof Container nested) {
                texts.addAll(labels(nested));
            }
        }
        return texts;
    }

    private static JScrollPane scrollPane(Component area) {
        return (JScrollPane) SwingUtilities.getAncestorOfClass(JScrollPane.class, area);
    }

    private static boolean shown(Component area) {
        return scrollPane(area).isVisible();
    }
}
