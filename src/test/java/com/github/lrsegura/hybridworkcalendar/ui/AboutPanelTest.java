package com.github.lrsegura.hybridworkcalendar.ui;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;
import static com.github.lrsegura.hybridworkcalendar.ui.SwingTestSupport.onEdt;
import java.awt.Component;
import java.awt.Container;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.GraphicsEnvironment;
import java.awt.HeadlessException;
import java.awt.Image;
import java.awt.event.ActionEvent;
import java.awt.event.KeyEvent;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;
import java.util.concurrent.Executor;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Stream;
import javax.accessibility.AccessibleState;
import javax.accessibility.AccessibleStateSet;
import javax.swing.Action;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.KeyStroke;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import com.formdev.flatlaf.util.UIScale;

import com.github.lrsegura.hybridworkcalendar.info.ApplicationInfo;
import com.github.lrsegura.hybridworkcalendar.info.BundledLibrary;
import com.github.lrsegura.hybridworkcalendar.info.SystemInformation;

/**
 * The content of Help → About, without a window: identity, links, the two sections, copying and
 * closing. The browser and the clipboard are replaced, so no browser opens and the real clipboard
 * is never written.
 */
@ExtendWith(FlatLafExtension.class)
class AboutPanelTest {

    private static final URI PROJECT = URI.create("https://github.com/LRSegura/Hybrid-Work-Calendar");
    private static final SystemInformation SYSTEM = new SystemInformation("25.0.1", "Linux 6.8.0", "amd64");

    private final List<URI> opened = new ArrayList<>();
    private final List<String> copied = new ArrayList<>();
    private final AtomicInteger closes = new AtomicInteger();
    private final AtomicInteger layoutChanges = new AtomicInteger();
    private AboutPanel.LinkOpener linkOpener = opened::add;
    private AboutPanel.ClipboardWriter clipboard = copied::add;
    private Executor linkExecutor = Runnable::run;

    private AboutPanel create(ApplicationInfo info, List<? extends Image> icons) {
        return onEdt(() -> {
            AboutPanel panel = new AboutPanel(info, SYSTEM, icons, address -> linkOpener.open(address), linkExecutor,
                    text -> clipboard.copy(text), closes::incrementAndGet);
            panel.setLayoutListener(layoutChanges::incrementAndGet);
            return panel;
        });
    }

    private AboutPanel create() {
        return create(ApplicationInfo.load(), ApplicationIcons.load());
    }

    @Nested
    @DisplayName("Identity")
    class Identity {

        @Test
        @DisplayName("Icon, name, exact build version, development indicator, description, author, copyright, license")
        void developmentBuild() {
            String version = System.getProperty("hybridworkcalendar.test.projectVersion");
            AboutPanel panel = create();
            onEdt(() -> assertAll(
                    () -> assertNotNull(panel.getIconLabel().getIcon()),
                    () -> assertEquals(UIScale.scale(64), panel.getIconLabel().getIcon().getIconWidth()),
                    () -> assertEquals("Hybrid Work Calendar", panel.getNameLabel().getText()),
                    () -> assertEquals("Version " + version, panel.getVersionLabel().getText()),
                    () -> assertEquals(version.endsWith("-SNAPSHOT"), panel.getDevelopmentLabel().isVisible()),
                    () -> assertEquals("Development build", panel.getDevelopmentLabel().getText()),
                    () -> assertEquals("A desktop application for planning and visualizing hybrid work schedules.",
                            panel.getDescriptionLabel().getText()),
                    () -> assertEquals("Developed by Luis Rafael Segura", panel.getAuthorLabel().getText()),
                    () -> assertEquals("Copyright \u00a9 2026 Luis Rafael Segura", panel.getCopyrightLabel().getText()),
                    () -> assertEquals("MIT License", panel.getLicenseLabel().getText())));
        }

        @Test
        @DisplayName("A stable version has no development indicator")
        void stableBuild() {
            AboutPanel panel = create(info("0.2.0"), ApplicationIcons.load());
            onEdt(() -> assertAll(
                    () -> assertEquals("Version 0.2.0", panel.getVersionLabel().getText()),
                    () -> assertFalse(panel.getDevelopmentLabel().isVisible())));
        }

        @Test
        @DisplayName("An unknown version says so, without a development indicator; without icons none is shown")
        void unknownBuild() {
            AboutPanel panel = create(ApplicationInfo.of(new Properties()), List.of());
            onEdt(() -> assertAll(
                    () -> assertEquals("Version Unknown", panel.getVersionLabel().getText()),
                    () -> assertFalse(panel.getDevelopmentLabel().isVisible()),
                    () -> assertFalse(panel.getIconLabel().isVisible()),
                    () -> assertEquals("Hybrid Work Calendar", panel.getNameLabel().getText())));
        }

        @Test
        @DisplayName("The copyright matches the LICENSE file")
        void copyrightMatchesLicense() throws IOException {
            String license;
            try (var input = AboutPanelTest.class.getResourceAsStream("/META-INF/LICENSE-hybrid-work-calendar.txt")) {
                // Not on the test classpath (Shade adds it to the JAR): read the project's LICENSE.
                license = input != null ? new String(input.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8)
                        : java.nio.file.Files.readString(java.nio.file.Path.of("LICENSE"));
            }
            assertAll(
                    () -> assertTrue(license.startsWith("MIT License"), license),
                    () -> assertTrue(license.contains("Copyright (c) 2026 Luis Rafael Segura"), license),
                    () -> assertEquals("Copyright \u00a9 2026 " + AboutPanel.AUTHOR, AboutPanel.COPYRIGHT));
        }

        @Test
        @DisplayName("The icon is drawn from the nearest larger image, with the larger ones kept for scaled displays")
        void iconVariants() {
            List<BufferedImage> images = List.of(image(16), image(128), image(256));
            javax.swing.ImageIcon icon = (javax.swing.ImageIcon) AboutPanel.applicationIcon(images, 64);
            java.awt.image.MultiResolutionImage variants = (java.awt.image.MultiResolutionImage) icon.getImage();
            assertAll(
                    () -> assertEquals(64, icon.getIconWidth()),
                    () -> assertEquals(List.of(64, 128, 256), variants.getResolutionVariants().stream()
                            .map(variant -> variant.getWidth(null)).toList()),
                    () -> assertNull(AboutPanel.applicationIcon(List.of(), 64)));
        }
    }

    @Nested
    @DisplayName("Sections")
    class Sections {

        @Test
        @DisplayName("Both sections start collapsed and say so to assistive technologies")
        void collapsedAtFirst() {
            AboutPanel panel = create();
            onEdt(() -> {
                for (AboutPanel.Section section : List.of(panel.getSystemSection(), panel.getLicensesSection())) {
                    AccessibleStateSet states = section.getHeader().getAccessibleContext().getAccessibleStateSet();
                    assertAll(
                            () -> assertFalse(section.isExpanded()),
                            () -> assertFalse(section.getContent().isVisible()),
                            () -> assertTrue(states.contains(AccessibleState.EXPANDABLE)),
                            () -> assertTrue(states.contains(AccessibleState.COLLAPSED)),
                            () -> assertFalse(states.contains(AccessibleState.EXPANDED)),
                            () -> assertEquals("Collapsed",
                                    section.getHeader().getAccessibleContext().getAccessibleDescription()));
                }
            });
        }

        @Test
        @DisplayName("A header expands and collapses its section, with the keyboard as with the mouse")
        void toggle() {
            AboutPanel panel = create();
            onEdt(() -> {
                AboutPanel.Section section = panel.getSystemSection();
                JButton header = section.getHeader();
                assertAll(
                        () -> assertEquals("System information", header.getText()),
                        () -> assertTrue(header.isFocusable()),
                        () -> assertEquals(KeyEvent.VK_S, header.getMnemonic()),
                        () -> assertEquals("Third-party licenses", panel.getLicensesSection().getHeader().getText()),
                        () -> assertEquals(KeyEvent.VK_T, panel.getLicensesSection().getHeader().getMnemonic()));
                header.doClick(0);
                AccessibleStateSet states = header.getAccessibleContext().getAccessibleStateSet();
                assertAll(
                        () -> assertTrue(section.isExpanded()),
                        () -> assertTrue(section.getContent().isVisible()),
                        () -> assertTrue(states.contains(AccessibleState.EXPANDED)),
                        () -> assertFalse(states.contains(AccessibleState.COLLAPSED)),
                        () -> assertEquals(1, layoutChanges.get(), "the dialog resizes"),
                        () -> assertFalse(panel.getLicensesSection().isExpanded(), "the other stays as it is"));
                header.doClick(0);
                assertAll(
                        () -> assertFalse(section.isExpanded()),
                        () -> assertFalse(section.getContent().isVisible()),
                        () -> assertEquals(2, layoutChanges.get()));
            });
        }

        @Test
        @DisplayName("System information shows the same fields and values as the copied text")
        void systemInformation() {
            AboutPanel panel = create(info("0.2.0-SNAPSHOT"), List.of());
            List<String> shown = onEdt(() -> texts(panel.getSystemSection().getContent()));
            assertEquals(List.of("Application version:", "0.2.0-SNAPSHOT", "Java version:", "25.0.1",
                    "Operating system:", "Linux 6.8.0", "Architecture:", "amd64", "FlatLaf version:", "3.8"), shown);
        }

        @Test
        @DisplayName("Third-party licenses list every bundled library with its license, and the project's own license")
        void licenses() {
            AboutPanel panel = create();
            List<String> shown = onEdt(() -> texts(panel.getLicensesSection().getContent()));
            List<String> expected = new ArrayList<>();
            for (BundledLibrary library : BundledLibrary.ALL) {
                expected.add(library.name());
                expected.add("Apache License 2.0");
            }
            expected.add("Hybrid Work Calendar itself is under the MIT License.");
            expected.add("The complete license and notice texts are in the application's JAR file:");
            expected.add("META-INF/NOTICE, META-INF/LICENSE and META-INF/licenses/.");
            assertEquals(expected, shown);
        }
    }

    @Nested
    @DisplayName("Links")
    class Links {

        @Test
        @DisplayName("Creating the panel opens nothing; each button opens its own fixed address")
        void destinations() {
            AboutPanel panel = create();
            assertEquals(List.of(), opened, "nothing opens by itself");
            onEdt(() -> panel.getGitHubButton().doClick(0));
            onEdt(() -> panel.getIssueButton().doClick(0));
            onEdt(() -> assertAll(
                    () -> assertEquals(List.of(PROJECT, URI.create(PROJECT + "/issues")), opened),
                    () -> assertEquals("GitHub", panel.getGitHubButton().getText()),
                    () -> assertEquals("Report an issue", panel.getIssueButton().getText()),
                    () -> assertEquals(PROJECT.toString(), panel.getGitHubButton().getToolTipText()),
                    () -> assertFalse(panel.getMessageArea().isVisible(), "no message on success")));
        }

        @Test
        @DisplayName("The browser is started by the executor given, off the Event Dispatch Thread")
        void offEventThread() {
            ManualExecutor executor = new ManualExecutor();
            linkExecutor = executor;
            List<Boolean> onEventThread = new ArrayList<>();
            linkOpener = address -> onEventThread.add(javax.swing.SwingUtilities.isEventDispatchThread());
            AboutPanel panel = create();
            onEdt(() -> panel.getGitHubButton().doClick(0));
            assertAll(
                    () -> assertEquals(List.of(), onEventThread, "queued, not run on the EDT"),
                    () -> assertEquals(1, executor.pendingCount()));
            executor.runNext();
            assertEquals(List.of(false), onEventThread);
        }

        @Test
        @DisplayName("Without browser support, the address is shown to be opened by hand")
        void unsupported() {
            linkOpener = address -> {
                throw new UnsupportedOperationException("browsing is not supported");
            };
            AboutPanel panel = create();
            onEdt(() -> panel.getIssueButton().doClick(0));
            String message = onEdt(() -> panel.getMessageArea().getText());
            onEdt(() -> assertAll(
                    () -> assertEquals("This system cannot open a web browser from the application. Open this address "
                            + "in your browser:\n" + PROJECT + "/issues", message),
                    () -> assertTrue(panel.getMessageArea().isVisible()),
                    () -> assertFalse(panel.getMessageArea().isEditable()),
                    () -> assertTrue(panel.getMessageArea().isFocusable(), "the address can be selected and copied")));
        }

        @Test
        @DisplayName("A browser that fails to start is reported with the reason and the address")
        void launchFailure() {
            linkOpener = address -> {
                throw new IOException("Failed to show URI");
            };
            AboutPanel panel = create();
            onEdt(() -> panel.getGitHubButton().doClick(0));
            assertEquals("The web browser could not be opened (Failed to show URI). Open this address in your browser:\n"
                    + PROJECT, onEdt(() -> panel.getMessageArea().getText()));
            linkOpener = opened::add;
            onEdt(() -> panel.getGitHubButton().doClick(0));
            assertFalse(onEdt(() -> panel.getMessageArea().isVisible()), "a later success clears the message");
        }

        @Test
        @DisplayName("Headless, the real browser opener reports that browsing is unsupported")
        void realOpenerHeadless() {
            assumeTrue(GraphicsEnvironment.isHeadless(), "headless");
            assertThrows(UnsupportedOperationException.class, () -> AboutPanel.openInBrowser(PROJECT));
        }
    }

    @Nested
    @DisplayName("Copy information")
    class Copying {

        @Test
        @DisplayName("Copies the exact report only when asked, and says so")
        void copies() {
            AboutPanel panel = create(info("0.2.0-SNAPSHOT"), List.of());
            assertEquals(List.of(), copied, "nothing is copied by itself");
            onEdt(() -> panel.getSystemSection().setExpanded(true));
            onEdt(() -> panel.getCopyButton().doClick(0));
            assertAll(
                    () -> assertEquals(List.of("""
                            Hybrid Work Calendar
                            Application version: 0.2.0-SNAPSHOT
                            Java version: 25.0.1
                            Operating system: Linux 6.8.0
                            Architecture: amd64
                            FlatLaf version: 3.8
                            """), copied),
                    () -> assertEquals("System information copied to the clipboard.",
                            onEdt(() -> panel.getMessageArea().getText())),
                    () -> assertEquals("Copy information", onEdt(() -> panel.getCopyButton().getText())),
                    () -> assertEquals(KeyEvent.VK_C, onEdt(() -> panel.getCopyButton().getMnemonic())));
        }

        static Stream<RuntimeException> failures() {
            return Stream.of(new IllegalStateException("the clipboard is in use by another application"),
                    new HeadlessException(), new SecurityException("copying to the clipboard is not permitted"));
        }

        @ParameterizedTest(name = "{0}")
        @org.junit.jupiter.params.provider.MethodSource("failures")
        @DisplayName("A busy, missing or refused clipboard is reported, with the text to copy by hand")
        void failure(RuntimeException failure) {
            clipboard = text -> {
                throw failure;
            };
            AboutPanel panel = create(info("0.2.0"), List.of());
            onEdt(() -> panel.getCopyButton().doClick(0));
            String message = onEdt(() -> panel.getMessageArea().getText());
            String reason = failure.getMessage() == null ? "the clipboard is not available" : failure.getMessage();
            assertAll(
                    () -> assertTrue(message.startsWith("Could not copy the system information (" + reason
                            + "). Select the text below and copy it:\n"), message),
                    () -> assertTrue(message.endsWith("FlatLaf version: 3.8"), message),
                    () -> assertFalse(message.contains("copied to the clipboard"), message));
        }

        @Test
        @DisplayName("Headless, the real clipboard is not touched and reports that none is available")
        void realClipboardHeadless() {
            assumeTrue(GraphicsEnvironment.isHeadless(), "headless");
            IllegalStateException failure = assertThrows(IllegalStateException.class,
                    () -> AboutPanel.copyToSystemClipboard("text"));
            assertEquals("no clipboard is available", failure.getMessage());
        }
    }

    @Nested
    @DisplayName("Closing and keyboard")
    class Closing {

        @Test
        @DisplayName("Close and Escape close the dialog, each once")
        void closeAndEscape() {
            AboutPanel panel = create();
            onEdt(() -> panel.getCloseButton().doClick(0));
            assertEquals(1, closes.get());
            onEdt(() -> {
                Object key = panel.getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW)
                        .get(KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0));
                assertNotNull(key, "Escape is bound in the dialog's window only");
                Action action = panel.getActionMap().get(key);
                action.actionPerformed(new ActionEvent(panel, ActionEvent.ACTION_PERFORMED, ""));
            });
            assertEquals(2, closes.get());
        }

        @Test
        @DisplayName("Every action is an enabled, focusable, named button, laid out in a logical Tab order")
        void keyboardReachable() {
            AboutPanel panel = create();
            onEdt(() -> {
                List<JButton> buttons = List.of(panel.getGitHubButton(), panel.getIssueButton(),
                        panel.getSystemSection().getHeader(), panel.getCopyButton(),
                        panel.getLicensesSection().getHeader(), panel.getCloseButton());
                for (JButton button : buttons) {
                    assertAll(button.getText(),
                            () -> assertTrue(button.isFocusable()),
                            () -> assertTrue(button.isEnabled()),
                            () -> assertFalse(button.getAccessibleContext().getAccessibleName().isBlank()));
                }
                // Laid out top to bottom, which the Tab order follows: links, sections, Close.
                List<JButton> inOrder = buttonsInOrder(panel);
                assertEquals(buttons, inOrder);
            });
        }
    }

    @Nested
    @DisplayName("Themes and sizing")
    class Themes {

        @ParameterizedTest(name = "{0}")
        @EnumSource(ApplicationTheme.class)
        @DisplayName("The theme's styles apply, and at its preferred size no text is cut, collapsed or expanded")
        void stylesAndSize(ApplicationTheme theme) {
            onEdt(() -> Appearance.install(theme));
            AboutPanel panel = create();
            onEdt(() -> {
                Font base = javax.swing.UIManager.getFont("Label.font");
                assertAll(
                        () -> assertTrue(panel.getNameLabel().getFont().isBold()),
                        () -> assertTrue(panel.getNameLabel().getFont().getSize() > base.getSize()),
                        () -> assertEquals(CalendarStyle.color(CalendarStyle.SECONDARY_TEXT),
                                panel.getAuthorLabel().getForeground()),
                        () -> assertEquals(CalendarStyle.color(CalendarStyle.SECONDARY_TEXT),
                                panel.getDevelopmentLabel().getForeground()));
                assertNothingCut(panel);
                panel.getSystemSection().setExpanded(true);
                panel.getLicensesSection().setExpanded(true);
                assertNothingCut(panel);
                Dimension size = panel.getPreferredSize();
                assertTrue(size.width <= UIScale.scale(700), "compact: " + size);
            });
        }
    }

    // ---- Helpers ---------------------------------------------------------------------------

    private static ApplicationInfo info(String version) {
        Properties properties = new Properties();
        properties.setProperty("application.name", "Hybrid Work Calendar");
        properties.setProperty("application.version", version);
        properties.setProperty("application.url", PROJECT.toString());
        properties.setProperty("flatlaf.version", "3.8");
        return ApplicationInfo.of(properties);
    }

    private static BufferedImage image(int size) {
        return new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
    }

    /** The texts of the labels in a container, in order. */
    private static List<String> texts(Container container) {
        List<String> texts = new ArrayList<>();
        for (Component child : container.getComponents()) {
            if (child instanceof JLabel label) {
                texts.add(label.getText());
            } else if (child instanceof Container nested && !(child instanceof JButton)) {
                texts.addAll(texts(nested));
            }
        }
        return texts;
    }

    /** The buttons of the panel from top to bottom, as they are added, which is the Tab order. */
    private static List<JButton> buttonsInOrder(Container container) {
        List<JButton> buttons = new ArrayList<>();
        for (Component child : container.getComponents()) {
            if (child instanceof JButton button) {
                // The scroll bars' arrow buttons are never focusable.
                if (button.isFocusable()) {
                    buttons.add(button);
                }
            } else if (child instanceof Container nested) {
                buttons.addAll(buttonsInOrder(nested));
            }
        }
        return buttons;
    }

    /** Lays the panel out at its preferred size and checks every visible label gets its full width. */
    private static void assertNothingCut(AboutPanel panel) {
        panel.setSize(panel.getPreferredSize());
        layOut(panel);
        // The scroll pane's view is laid out at its own preferred size inside the viewport.
        Component view = panel.getScrollPane().getViewport().getView();
        assertTrue(panel.getScrollPane().getViewport().getWidth() >= view.getPreferredSize().width,
                "no horizontal scrolling at the preferred size");
        assertLabelsWhole(panel);
    }

    private static void layOut(Component component) {
        component.doLayout();
        if (component instanceof Container container) {
            for (Component child : container.getComponents()) {
                layOut(child);
            }
        }
    }

    private static void assertLabelsWhole(Container container) {
        for (Component child : container.getComponents()) {
            if (!child.isVisible()) {
                continue;
            }
            if (child instanceof JLabel label) {
                assertTrue(label.getWidth() >= label.getPreferredSize().width,
                        () -> "'" + label.getText() + "' is cut: " + label.getWidth() + " < " + label.getPreferredSize().width);
            } else if (child instanceof JButton button) {
                assertTrue(button.getWidth() >= button.getPreferredSize().width, () -> "'" + button.getText() + "' is cut");
            } else if (child instanceof Container nested) {
                assertLabelsWhole(nested);
            }
        }
    }
}
