package com.github.lrsegura.hybridworkcalendar.ui;

import java.awt.Component;
import java.awt.Dimension;
import java.awt.Rectangle;
import java.awt.event.ActionEvent;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Stream;

import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JRootPane;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.SwingUtilities;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;

import com.formdev.flatlaf.util.UIScale;
import com.github.lrsegura.hybridworkcalendar.domain.CalendarOverlay;
import com.github.lrsegura.hybridworkcalendar.domain.CompanyDayOff;
import com.github.lrsegura.hybridworkcalendar.domain.DayCategory;
import com.github.lrsegura.hybridworkcalendar.domain.Holiday;
import com.github.lrsegura.hybridworkcalendar.domain.HolidayCalendar;
import com.github.lrsegura.hybridworkcalendar.domain.Horizons;
import com.github.lrsegura.hybridworkcalendar.domain.WorkSchedule;
import com.github.lrsegura.hybridworkcalendar.i18n.ApplicationLanguage;
import com.github.lrsegura.hybridworkcalendar.i18n.LocalizedMessage;
import com.github.lrsegura.hybridworkcalendar.i18n.Messages;
import com.github.lrsegura.hybridworkcalendar.imports.CalendarImporter;
import com.github.lrsegura.hybridworkcalendar.info.ApplicationInfo;
import com.github.lrsegura.hybridworkcalendar.info.SystemInformation;

import static com.github.lrsegura.hybridworkcalendar.ui.SwingTestSupport.onEdt;
import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The contents of the dialogs in the room a screen leaves for them, at 100% to 200% scaling, in
 * both languages and themes (RF-24). The dialogs themselves need a display.
 */
@ExtendWith(FlatLafExtension.class)
class AdaptiveDialogsTest {

    private static final Dimension LARGE = new Dimension(1900, 1000);
    private static final HolidayCalendar DAYS = HolidayCalendar.of(List.of(
            new Holiday(LocalDate.of(2027, 5, 1), "Día del trabajo"), new CompanyDayOff(LocalDate.of(2027, 5, 3), "Puente")));

    private final String previousScale = LayoutChecks.currentScale();

    @AfterEach
    void restoreScale() {
        LayoutChecks.restoreScale(previousScale);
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

    /** The contents with something in each, on the Event Dispatch Thread. */
    static Map<String, JPanel> contents(ApplicationLanguage language) {
        Messages messages = Messages.of(language);
        Map<String, JPanel> contents = new LinkedHashMap<>();
        VacationSearchPanel search = search(messages, WorkSchedule.fullyOnSite());
        search.getSearchButton().doClick(0);
        contents.put("search, not hybrid", search);
        VacationSearchPanel hybrid = search(messages, new WorkSchedule(LocalDate.of(2027, 1, 3), 3, 1));
        hybrid.getSearchButton().doClick(0);
        contents.put("search", hybrid);

        HolidayManagerPanel days = new HolidayManagerPanel(messages, DAYS, LocalDate.of(2027, 9, 3),
                (edited, onSaved, onFailed) -> onFailed.accept(LocalizedMessage.of("status.languageSaved")),
                (category, registered, year) -> List.of(), () -> { });
        days.getRangeCheckBox().doClick(0);
        contents.put("days", days);

        for (ImportPanel.SourceKind source : ImportPanel.SourceKind.values()) {
            ImportPanel imports = new ImportPanel(messages, DayCategory.PUBLIC_HOLIDAY, DAYS, 2027,
                    (read, first, last, cancelled, onAnalyzed, onFailed) -> {
                        try {
                            onAnalyzed.accept(new CalendarImporter().analyze(read, first, last, cancelled));
                        } catch (java.io.IOException exception) {
                            throw new java.io.UncheckedIOException(exception);
                        }
                    }, () -> null, chosen -> { }, () -> { });
            imports.getSourceButton(source).doClick(0);
            if (source == ImportPanel.SourceKind.TEXT) {
                imports.getTextArea().setText(calendar());
                imports.getPreviewButton().doClick(0);
                assertTrue(imports.getTable().getRowCount() > 0, "there is a preview");
            }
            contents.put("import " + source, imports);
        }

        ICalendarExportAction.Snapshot snapshot = new ICalendarExportAction.Snapshot(
                new WorkSchedule(LocalDate.of(2027, 1, 3), 3, 1), YearMonth.of(2027, 5), CalendarView.MONTHLY, language,
                new ICalendarExportAction.Plan(new CalendarOverlay(DAYS, Optional.empty()), false, true), Horizons.EVERYTHING);
        contents.put("iCalendar options",
                new ICalendarOptionsPanel(snapshot, snapshot.defaultOptions(), options -> { }, () -> { }));
        return contents;
    }

    private static VacationSearchPanel search(Messages messages, WorkSchedule schedule) {
        VacationSearchPanel.Inputs inputs = new VacationSearchPanel.Inputs(DAYS, schedule, Horizons.EVERYTHING);
        return new VacationSearchPanel(messages, 5, LocalDate.of(2027, 1, 1), LocalDate.of(2027, 12, 31), () -> inputs,
                used -> { }, () -> { });
    }

    private static String calendar() {
        StringBuilder text = new StringBuilder("BEGIN:VCALENDAR\r\nVERSION:2.0\r\n");
        for (int day = 10; day < 28; day++) {
            text.append("BEGIN:VEVENT\r\nUID:").append(day).append("\r\nDTSTART;VALUE=DATE:202705").append(day)
                    .append("\r\nSUMMARY:Un día de ejemplo con nombre largo ").append(day).append("\r\nEND:VEVENT\r\n");
        }
        return text.append("END:VCALENDAR\r\n").toString();
    }

    private static Dimension fit(JPanel content, Dimension available) {
        Dimension size = WindowPlacement.sizeWithin(content, available);
        LayoutChecks.show(content, size);
        return size;
    }

    @ParameterizedTest(name = "{0}%, {1}, {2}")
    @MethodSource("looks")
    @DisplayName("In any room: no larger than it, every control whole or reached by scrolling, and the last buttons always in view")
    void constrained(int percent, ApplicationTheme theme, ApplicationLanguage language) {
        LayoutChecks.install(theme, percent);
        onEdt(() -> contents(language).forEach((name, content) -> {
            for (Dimension available : List.of(LARGE, new Dimension(1000, 500), new Dimension(780, 540),
                    new Dimension(720, 440))) {
                Dimension size = fit(content, available);
                assertTrue(size.width <= available.width && size.height <= available.height, name + " " + size);
                List<Component> controls = LayoutChecks.assertWhole(content);
                List<JButton> last = controls.stream().filter(JButton.class::isInstance).map(JButton.class::cast).toList();
                for (JButton button : last.subList(last.size() - 2, last.size())) {
                    assertTrue(SwingUtilities.getAncestorOfClass(JScrollPane.class, button) == null,
                            name + ": " + button.getText() + " does not scroll away");
                }
            }
        }));
    }

    @ParameterizedTest(name = "{0}%, {1}, {2}")
    @MethodSource("looks")
    @DisplayName("About, with its sections open, scrolls above a Close button that is always whole")
    void about(int percent, ApplicationTheme theme, ApplicationLanguage language) {
        LayoutChecks.install(theme, percent);
        onEdt(() -> {
            AboutPanel about = new AboutPanel(ApplicationInfo.load(), new SystemInformation("25.0.1", "Linux 6.8.0", "amd64"),
                    ApplicationIcons.load(), address -> { }, Runnable::run, text -> { }, () -> { }, Messages.of(language));
            Dimension size = about.getPreferredSize();
            LayoutChecks.show(about, new Dimension(size.width + UIScale.scale(20), Math.min(size.height, 460)));
            Component close = about.getCloseButton();
            assertTrue(new Rectangle(about.getSize()).contains(LayoutChecks.in(about, close))
                    && close.getHeight() >= close.getPreferredSize().height, "Close is whole");
            assertTrue(SwingUtilities.getAncestorOfClass(JScrollPane.class, close) == null);
        });
    }

    @ParameterizedTest
    @EnumSource(ApplicationLanguage.class)
    @DisplayName("With enough room each content has the size it asks for, and scrolls nothing but its lists")
    void natural(ApplicationLanguage language) {
        onEdt(() -> contents(language).forEach((name, content) -> {
            Dimension size = fit(content, LARGE);
            FittingScrollPane body = (FittingScrollPane) content.getComponent(0);
            assertAll(name,
                    () -> assertEquals(content.getPreferredSize(), size),
                    () -> assertFalse(body.isScrolling()),
                    () -> assertTrue(size.width <= UIScale.scale(1060) && size.height <= UIScale.scale(700), "usual: " + size));
        }));
    }

    @Test
    @DisplayName("A smaller dialog keeps what was entered and chosen, and Escape still cancels it")
    void stateIsKept() {
        onEdt(() -> {
            List<String> closed = new ArrayList<>();
            HolidayManagerPanel days = new HolidayManagerPanel(Messages.english(), DAYS, LocalDate.of(2027, 5, 3),
                    (edited, onSaved, onFailed) -> { }, (category, registered, year) -> List.of(), () -> closed.add("closed"));
            fit(days, LARGE);
            days.getNameField().setText("Entered");
            days.getTable().setRowSelectionInterval(0, 0);
            days.getNameField().setText("Corrected");
            fit(days, new Dimension(500, 300));
            assertEquals("Corrected", days.getNameField().getText());
            assertEquals(0, days.getTable().getSelectedRow());
            FittingScrollPane body = (FittingScrollPane) days.getComponent(0);
            assertTrue(body.isScrolling());
            body.scrollTo(days.getAddButton());
            assertTrue(body.getViewport().getViewRect().contains(SwingUtilities.convertRectangle(days.getAddButton().getParent(),
                    days.getAddButton().getBounds(), body.getViewport().getView())), "the button is in view");
            Object escape = days.getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW)
                    .get(javax.swing.KeyStroke.getKeyStroke(java.awt.event.KeyEvent.VK_ESCAPE, 0));
            days.getActionMap().get(escape).actionPerformed(new ActionEvent(days, ActionEvent.ACTION_PERFORMED, ""));
            assertEquals(List.of("closed"), closed);
        });
    }

    @ParameterizedTest(name = "{0}%, {1}, {2}")
    @MethodSource("looks")
    @DisplayName("A message box wraps a long path instead of growing with it, and shows a name as it is")
    void messages(int percent, ApplicationTheme theme, ApplicationLanguage language) {
        LayoutChecks.install(theme, percent);
        onEdt(() -> {
            String path = "/home/user/" + "a-very-long-folder-name/".repeat(20) + "<html><b>x.pdf";
            for (String text : List.of(Messages.of(language).format("export.replace.question", "<html>x.pdf", path),
                    path.repeat(20), "Short.")) {
                JComponent message = AdaptiveContent.message(text);
                Dimension size = message.getPreferredSize();
                assertTrue(size.width <= UIScale.scale(480) && size.height <= UIScale.scale(260), () -> "bounded: " + size);
                JTextArea area = message instanceof JTextArea shown ? shown
                        : (JTextArea) ((JScrollPane) message).getViewport().getView();
                assertEquals(text, area.getText());
                assertEquals(text, area.getAccessibleContext().getAccessibleName());
                if (message == area) {
                    assertTrue(size.height >= Reflow.textHeight(area, size.width), "no line is cut");
                }
            }
        });
    }

    /** Areas of a screen without its panels, one of them on a second screen at the left. */
    private static final List<Rectangle> SCREENS = List.of(new Rectangle(0, 0, 800, 600),
            new Rectangle(-1024, 27, 1024, 550), new Rectangle(70, 30, 1850, 1050));

    /** What a title bar and borders take, generously. */
    private static Dimension frame() {
        return UIScale.scale(new Dimension(12, 40));
    }

    /** Lays out a whole box as its dialog does, and returns its content. */
    private static FittingScrollPane fit(MessageBox box, Rectangle usable) {
        Dimension frame = frame();
        Dimension room = WindowPlacement.inside(usable, frame);
        FittingScrollPane content = box.fit(room);
        Dimension size = WindowPlacement.sizeWithin(content, room);
        LayoutChecks.show(content, size);
        Rectangle window = new Rectangle(usable.x - 300, usable.y + 200, size.width + frame.width, size.height + frame.height);
        assertTrue(usable.contains(WindowPlacement.within(window, usable))
                && WindowPlacement.within(window, usable).getSize().equals(window.getSize()), () -> window + " in " + usable);
        return content;
    }

    private static MessageBox replacing(Messages messages, String name, String folder) {
        String cancel = messages.text("export.cancel");
        return new MessageBox(messages.format("export.replace.question", name, folder), JOptionPane.WARNING_MESSAGE,
                new Object[] {messages.text("export.replace"), cancel}, cancel);
    }

    @ParameterizedTest(name = "{0}%, {1}, {2}")
    @MethodSource("looks")
    @DisplayName("A whole message box, with its icon, buttons and frame, fits the screen, and all of its text can be read")
    void messageBoxes(int percent, ApplicationTheme theme, ApplicationLanguage language) {
        LayoutChecks.install(theme, percent);
        Messages messages = Messages.of(language);
        String folder = "/home/user/" + "a-very-long-folder-name/".repeat(20) + "ñandú-" + "x".repeat(600) + "/<html><b>";
        onEdt(() -> {
            for (Rectangle usable : SCREENS) {
                for (MessageBox box : List.of(replacing(messages, "<html>x.pdf", folder),
                        replacing(messages, "x.pdf", folder.repeat(12)),
                        new MessageBox("No space left on device\n".repeat(60) + folder, JOptionPane.ERROR_MESSAGE, null, null))) {
                    FittingScrollPane content = fit(box, usable);
                    assertFalse(content.isScrolling(), "the buttons stay in view");
                    List<Component> controls = LayoutChecks.assertWhole(content);
                    assertTrue(controls.stream().anyMatch(JButton.class::isInstance));
                    JTextArea text = controls.stream().filter(JTextArea.class::isInstance).map(JTextArea.class::cast)
                            .findFirst().orElseThrow();
                    assertTrue(text.getHeight() >= bottomOfText(text), "every line can be reached");
                    assertTrue(text.getText().contains("<html><b>"), "as it is");
                }
            }
        });
    }

    private static double bottomOfText(JTextArea text) {
        try {
            return text.modelToView2D(text.getDocument().getLength()).getMaxY();
        } catch (javax.swing.text.BadLocationException exception) {
            throw new AssertionError(exception);
        }
    }

    @ParameterizedTest
    @EnumSource(ApplicationLanguage.class)
    @DisplayName("A short message has its usual compact size, and scrolls nothing")
    void shortMessage(ApplicationLanguage language) {
        onEdt(() -> {
            MessageBox box = replacing(Messages.of(language), "a.pdf", "/tmp");
            Dimension usual = new JOptionPane(AdaptiveContent.message(Messages.of(language).format("export.replace.question",
                    "a.pdf", "/tmp")), JOptionPane.WARNING_MESSAGE, JOptionPane.DEFAULT_OPTION, null,
                    new Object[] {Messages.of(language).text("export.replace"), Messages.of(language).text("export.cancel")},
                    null).getPreferredSize();
            FittingScrollPane content = fit(box, SCREENS.getLast());
            assertEquals(usual, content.getSize());
            assertFalse(content.isScrolling());
            assertTrue(LayoutChecks.assertWhole(content).stream()
                    .allMatch(control -> SwingUtilities.getAncestorOfClass(JScrollPane.class, control) == content));
        });
    }

    @Test
    @DisplayName("Where not even the buttons fit side by side they are one below another, and each can be reached")
    void smallestMessageBox() {
        LayoutChecks.install(ApplicationTheme.DARK, 200);
        onEdt(() -> {
            MessageBox box = replacing(Messages.of(ApplicationLanguage.SPANISH), "a.pdf", "/tmp/" + "folder/".repeat(50));
            FittingScrollPane content = fit(box, new Rectangle(0, 0, 440, 300));
            List<JButton> buttons = LayoutChecks.assertWhole(content).stream().filter(JButton.class::isInstance)
                    .map(JButton.class::cast).toList();
            assertEquals(2, buttons.size());
            assertEquals(buttons.getFirst().getX(), buttons.getLast().getX());
            for (JButton button : buttons) {
                content.scrollTo(button);
                LayoutChecks.assertInView(button);
            }
        });
    }

    @Test
    @DisplayName("Only the button to replace confirms: Cancel is the default, and Escape and closing the box cancel")
    void confirmation() {
        onEdt(() -> {
            MessageBox box = replacing(Messages.english(), "a.pdf", "/tmp");
            JRootPane window = new JRootPane();
            window.setContentPane(fit(box, SCREENS.getFirst()));
            JOptionPane pane = box.getPane();
            assertFalse(box.isConfirmed());
            pane.selectInitialValue();
            assertEquals("Cancel", window.getDefaultButton().getText());
            assertEquals("Cancel", pane.getInitialValue());
            for (Object value : new Object[] {"Cancel", null, JOptionPane.UNINITIALIZED_VALUE, JOptionPane.CLOSED_OPTION}) {
                pane.setValue(value);
                assertFalse(box.isConfirmed(), String.valueOf(value));
            }
            pane.setValue("Replace");
            assertTrue(box.isConfirmed());
            Object escape = pane.getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW)
                    .get(javax.swing.KeyStroke.getKeyStroke(java.awt.event.KeyEvent.VK_ESCAPE, 0));
            pane.getActionMap().get(escape).actionPerformed(new ActionEvent(pane, ActionEvent.ACTION_PERFORMED, ""));
            assertFalse(box.isConfirmed(), "Escape");
            window.getDefaultButton().doClick(0);
            assertFalse(box.isConfirmed(), "Enter");
            LayoutChecks.assertWhole(window.getContentPane()).stream().filter(JButton.class::isInstance)
                    .map(JButton.class::cast).filter(button -> button.getText().equals("Replace")).findFirst().orElseThrow()
                    .doClick(0);
            assertTrue(box.isConfirmed());
        });
    }
}
