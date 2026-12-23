package com.github.lrsegura.hybridworkcalendar.ui;

import java.awt.BorderLayout;
import java.awt.Desktop;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Graphics2D;
import java.awt.GraphicsEnvironment;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.HeadlessException;
import java.awt.Image;
import java.awt.Insets;
import java.awt.RenderingHints;
import java.awt.Toolkit;
import java.awt.datatransfer.StringSelection;
import java.awt.event.ActionEvent;
import java.awt.event.KeyEvent;
import java.awt.image.BaseMultiResolutionImage;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.net.URI;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.Executor;
import javax.accessibility.AccessibleContext;
import javax.accessibility.AccessibleState;
import javax.accessibility.AccessibleStateSet;
import javax.swing.AbstractAction;
import javax.swing.BorderFactory;
import javax.swing.Icon;
import javax.swing.ImageIcon;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSeparator;
import javax.swing.JTextArea;
import javax.swing.KeyStroke;
import javax.swing.ScrollPaneConstants;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import javax.swing.text.View;

import com.formdev.flatlaf.FlatClientProperties;
import com.formdev.flatlaf.util.UIScale;

import com.github.lrsegura.hybridworkcalendar.info.ApplicationInfo;
import com.github.lrsegura.hybridworkcalendar.info.BundledLibrary;
import com.github.lrsegura.hybridworkcalendar.info.DiagnosticReport;
import com.github.lrsegura.hybridworkcalendar.info.SystemInformation;

/**
 * Content of the About dialog (RF-14): the application's identity and build, links to the
 * project and its issue tracker, and two sections collapsed at first, the system information,
 * which can be copied, and the third-party licenses. A Close button and Escape close it.
 *
 * <p>It is a panel, so that it can be tested headless; {@link AboutDialog} shows it. It reads no
 * file and changes nothing in the application. Nothing happens until the user asks: the browser
 * and the clipboard are used only by their buttons, through the {@link LinkOpener} and
 * {@link ClipboardWriter} it is given, which tests replace. A link opens off the Event Dispatch
 * Thread, on the executor it is given, never the file executor; its failure is shown here.
 */
final class AboutPanel extends JPanel {

    static final String DESCRIPTION = "A desktop application for planning and visualizing hybrid work schedules.";
    /** The copyright owner of the MIT license in LICENSE. */
    static final String AUTHOR = "Luis Rafael Segura";
    /** As recorded in LICENSE: the year of the project's copyright notice, not today's year. */
    static final String COPYRIGHT = "Copyright \u00a9 2026 " + AUTHOR;
    static final String LICENSE = "MIT License";
    static final String DEVELOPMENT_BUILD = "Development build";
    static final String SYSTEM_INFORMATION = "System information";
    static final String THIRD_PARTY_LICENSES = "Third-party licenses";
    static final String COPIED = "System information copied to the clipboard.";

    /** Size of the application icon, in unscaled pixels. */
    private static final int ICON_SIZE = 64;
    /** Width at which messages wrap, in unscaled pixels. */
    private static final int MESSAGE_WIDTH = 420;
    private static final String CLOSE_ACTION = "closeAbout";

    /** Opens an address in the user's browser. */
    @FunctionalInterface
    interface LinkOpener {

        /**
         * @throws UnsupportedOperationException if this system cannot open a browser
         * @throws IOException                   if the browser could not be started
         */
        void open(URI address) throws IOException;
    }

    /** Puts text on the clipboard. */
    @FunctionalInterface
    interface ClipboardWriter {

        /**
         * @throws IllegalStateException if no clipboard is available or it is busy; the message
         *                               says why, for the user
         */
        void copy(String text);
    }

    private final ApplicationInfo info;
    private final DiagnosticReport report;
    private final LinkOpener linkOpener;
    private final Executor linkExecutor;
    private final ClipboardWriter clipboard;
    private final Runnable onClose;
    private Runnable layoutListener = () -> { };

    private final JLabel iconLabel = new JLabel();
    private final JLabel nameLabel = new JLabel();
    private final JLabel versionLabel = new JLabel();
    private final JLabel developmentLabel = new JLabel(DEVELOPMENT_BUILD);
    private final JLabel descriptionLabel = new JLabel(DESCRIPTION);
    private final JLabel authorLabel = new JLabel("Developed by " + AUTHOR);
    private final JLabel copyrightLabel = new JLabel(COPYRIGHT);
    private final JLabel licenseLabel = new JLabel(LICENSE);
    private final JButton gitHubButton = new JButton("GitHub");
    private final JButton issueButton = new JButton("Report an issue");
    private final Section systemSection;
    private final JButton copyButton = new JButton("Copy information");
    private final Section licensesSection;
    private final MessageText messageArea = new MessageText();
    private final JButton closeButton = new JButton("Close");
    private final JScrollPane scrollPane;

    /**
     * Creates the content.
     *
     * @param info         the build information
     * @param system       the runtime the application runs on
     * @param icons        the application icon in its sizes; empty to show none
     * @param linkOpener   opens a link in the browser
     * @param linkExecutor runs the link opener, off the Event Dispatch Thread
     * @param clipboard    receives the copied system information
     * @param onClose      closes the dialog
     */
    AboutPanel(ApplicationInfo info, SystemInformation system, List<? extends Image> icons, LinkOpener linkOpener,
            Executor linkExecutor, ClipboardWriter clipboard, Runnable onClose) {
        super(new BorderLayout());
        this.info = Objects.requireNonNull(info, "Application information must not be null.");
        this.report = DiagnosticReport.of(info, Objects.requireNonNull(system, "System information must not be null."));
        this.linkOpener = Objects.requireNonNull(linkOpener, "Link opener must not be null.");
        this.linkExecutor = Objects.requireNonNull(linkExecutor, "Link executor must not be null.");
        this.clipboard = Objects.requireNonNull(clipboard, "Clipboard must not be null.");
        this.onClose = Objects.requireNonNull(onClose, "Close handler must not be null.");

        systemSection = new Section(SYSTEM_INFORMATION, KeyEvent.VK_S, createSystemContent());
        licensesSection = new Section(THIRD_PARTY_LICENSES, KeyEvent.VK_T, createLicensesContent());

        JPanel body = createBody(Objects.requireNonNull(icons, "Icons must not be null."));
        scrollPane = new JScrollPane(body, ScrollPaneConstants.VERTICAL_SCROLLBAR_AS_NEEDED,
                ScrollPaneConstants.HORIZONTAL_SCROLLBAR_AS_NEEDED);
        scrollPane.setBorder(BorderFactory.createEmptyBorder());
        scrollPane.getVerticalScrollBar().setUnitIncrement(UIScale.scale(16));
        scrollPane.getHorizontalScrollBar().setUnitIncrement(UIScale.scale(16));
        add(scrollPane, BorderLayout.CENTER);
        add(createFooter(), BorderLayout.SOUTH);

        // Escape closes this dialog only: the binding belongs to the window holding this panel.
        getInputMap(WHEN_IN_FOCUSED_WINDOW).put(KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0), CLOSE_ACTION);
        getActionMap().put(CLOSE_ACTION, new AbstractAction() {
            @Override
            public void actionPerformed(ActionEvent event) {
                onClose.run();
            }
        });
    }

    private JPanel createBody(List<? extends Image> icons) {
        JPanel body = new JPanel(new GridBagLayout());
        body.setBorder(CalendarStyle.padding(16, 20, 8, 20));

        Icon icon = applicationIcon(icons, UIScale.scale(ICON_SIZE));
        iconLabel.setIcon(icon);
        iconLabel.setVisible(icon != null);
        iconLabel.getAccessibleContext().setAccessibleName(info.getName() + " icon");
        nameLabel.setText(info.getName());
        nameLabel.putClientProperty(FlatClientProperties.STYLE_CLASS, CalendarStyle.STYLE_ABOUT_TITLE);
        versionLabel.setText("Version " + info.getVersionText());
        developmentLabel.putClientProperty(FlatClientProperties.STYLE_CLASS, CalendarStyle.STYLE_ABOUT_BADGE);
        developmentLabel.setVisible(info.isDevelopmentBuild());
        for (JLabel secondary : List.of(authorLabel, copyrightLabel, licenseLabel)) {
            secondary.putClientProperty(FlatClientProperties.STYLE_CLASS, CalendarStyle.STYLE_ABOUT_SECONDARY);
        }

        addCentered(body, iconLabel, 0);
        addCentered(body, nameLabel, 8);
        addCentered(body, versionLabel, 2);
        addCentered(body, developmentLabel, 2);
        addCentered(body, descriptionLabel, 12);
        addCentered(body, authorLabel, 12);
        addCentered(body, copyrightLabel, 2);
        addCentered(body, licenseLabel, 2);
        addCentered(body, createLinks(), 14);
        addFullWidth(body, new JSeparator(), 14);
        addFullWidth(body, systemSection, 4);
        addFullWidth(body, new JSeparator(), 4);
        addFullWidth(body, licensesSection, 4);
        return body;
    }

    private JPanel createLinks() {
        JPanel links = new JPanel(new FlowLayout(FlowLayout.CENTER, UIScale.scale(8), 0));
        links.setOpaque(false);
        configureLink(gitHubButton, KeyEvent.VK_G, info.getProjectUrl(), "Open the project page in your browser");
        configureLink(issueButton, KeyEvent.VK_R, info.getIssuesUrl(), "Report an issue on the project page in your browser");
        links.add(gitHubButton);
        links.add(issueButton);
        return links;
    }

    private void configureLink(JButton button, int mnemonic, URI address, String description) {
        button.setMnemonic(mnemonic);
        button.setToolTipText(address.toString());
        button.getAccessibleContext().setAccessibleDescription(description + ": " + address);
        button.addActionListener(event -> openLink(address));
    }

    private JPanel createSystemContent() {
        JPanel content = new JPanel(new GridBagLayout());
        content.setOpaque(false);
        content.setBorder(CalendarStyle.padding(4, 24, 8, 4));
        int row = 0;
        for (DiagnosticReport.Entry entry : report.entries()) {
            JLabel caption = new JLabel(entry.label() + ":");
            caption.putClientProperty(FlatClientProperties.STYLE_CLASS, CalendarStyle.STYLE_ABOUT_SECONDARY);
            JLabel value = new JLabel(entry.value());
            caption.setLabelFor(value);
            content.add(caption, cell(0, row, GridBagConstraints.LINE_START, new Insets(0, 0, UIScale.scale(3), UIScale.scale(12))));
            content.add(value, valueCell(row));
            row++;
        }
        copyButton.setMnemonic(KeyEvent.VK_C);
        copyButton.getAccessibleContext().setAccessibleDescription("Copy the system information as text, for an issue report");
        copyButton.addActionListener(event -> copyInformation());
        GridBagConstraints copyCell = cell(0, row, GridBagConstraints.LINE_START, new Insets(UIScale.scale(6), 0, 0, 0));
        copyCell.gridwidth = 2;
        content.add(copyButton, copyCell);
        return content;
    }

    private JPanel createLicensesContent() {
        JPanel content = new JPanel(new GridBagLayout());
        content.setOpaque(false);
        content.setBorder(CalendarStyle.padding(4, 24, 8, 4));
        int row = 0;
        for (BundledLibrary library : BundledLibrary.ALL) {
            JLabel name = new JLabel(library.name());
            JLabel license = new JLabel(library.license());
            license.putClientProperty(FlatClientProperties.STYLE_CLASS, CalendarStyle.STYLE_ABOUT_SECONDARY);
            name.setLabelFor(license);
            content.add(name, cell(0, row, GridBagConstraints.LINE_START, new Insets(0, 0, UIScale.scale(3), UIScale.scale(12))));
            content.add(license, valueCell(row));
            row++;
        }
        for (String note : List.of(info.getName() + " itself is under the " + LICENSE + ".",
                "The complete license and notice texts are in the application's JAR file:",
                "META-INF/NOTICE, META-INF/LICENSE and META-INF/licenses/.")) {
            JLabel label = new JLabel(note);
            label.putClientProperty(FlatClientProperties.STYLE_CLASS, CalendarStyle.STYLE_ABOUT_SECONDARY);
            GridBagConstraints noteCell = cell(0, row, GridBagConstraints.LINE_START,
                    new Insets(row == BundledLibrary.ALL.size() ? UIScale.scale(8) : 0, 0, UIScale.scale(2), 0));
            noteCell.gridwidth = 2;
            content.add(label, noteCell);
            row++;
        }
        return content;
    }

    private JPanel createFooter() {
        messageArea.getAccessibleContext().setAccessibleName("Message");
        messageArea.setBorder(CalendarStyle.padding(0, 20, 0, 20));
        closeButton.getAccessibleContext().setAccessibleDescription("Close the About window");
        closeButton.addActionListener(event -> onClose.run());
        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.TRAILING, 0, 0));
        buttons.setOpaque(false);
        buttons.add(closeButton);
        JPanel footer = new JPanel(new BorderLayout(0, UIScale.scale(8)));
        footer.setBorder(CalendarStyle.padding(8, 0, 12, 0));
        footer.add(new JSeparator(), BorderLayout.NORTH);
        JPanel inner = new JPanel(new BorderLayout(0, UIScale.scale(8)));
        inner.setOpaque(false);
        inner.add(messageArea, BorderLayout.NORTH);
        buttons.setBorder(CalendarStyle.padding(0, 20, 0, 20));
        inner.add(buttons, BorderLayout.SOUTH);
        footer.add(inner, BorderLayout.CENTER);
        return footer;
    }

    /** Opens a link off the Event Dispatch Thread; a failure is shown with the address to open by hand. */
    private void openLink(URI address) {
        showMessage(null);
        linkExecutor.execute(() -> {
            String failure;
            try {
                linkOpener.open(address);
                return;
            } catch (UnsupportedOperationException exception) {
                failure = "This system cannot open a web browser from the application.";
            } catch (IOException | SecurityException | IllegalArgumentException exception) {
                failure = "The web browser could not be opened (" + reason(exception, "unknown error") + ").";
            }
            String message = failure + " Open this address in your browser:\n" + address;
            SwingUtilities.invokeLater(() -> showMessage(message));
        });
    }

    /** Copies the system information; a failure shows the text, so that it can be copied by hand. */
    private void copyInformation() {
        String text = report.toText();
        try {
            clipboard.copy(text);
        } catch (IllegalStateException | UnsupportedOperationException | SecurityException exception) {
            // UnsupportedOperationException includes HeadlessException.
            showMessage("Could not copy the system information (" + reason(exception, "the clipboard is not available")
                    + "). Select the text below and copy it:\n" + text.strip());
            return;
        }
        showMessage(COPIED);
    }

    private static String reason(Exception exception, String fallback) {
        String message = exception.getMessage();
        return message == null || message.isBlank() ? fallback : message.strip();
    }

    /** Shows a message under the content, or hides it when null. */
    private void showMessage(String message) {
        boolean visible = message != null;
        messageArea.setText(visible ? message : "");
        messageArea.setCaretPosition(0);
        if (messageArea.isVisible() != visible || visible) {
            messageArea.setVisible(visible);
            revalidate();
            repaint();
            layoutListener.run();
        }
    }

    /** Sets what to run when the content's preferred size changes: a section opened or a message shown. */
    void setLayoutListener(Runnable listener) {
        layoutListener = Objects.requireNonNull(listener, "Layout listener must not be null.");
    }

    // ---- Production platform services -------------------------------------------------------

    /**
     * Opens an address in the default browser through {@link Desktop}, after checking that this
     * system supports it. No shell command is run.
     */
    static void openInBrowser(URI address) throws IOException {
        if (GraphicsEnvironment.isHeadless() || !Desktop.isDesktopSupported()
                || !Desktop.getDesktop().isSupported(Desktop.Action.BROWSE)) {
            throw new UnsupportedOperationException("browsing is not supported");
        }
        Desktop.getDesktop().browse(address);
    }

    /** Puts text on the system clipboard, explaining for the user why it could not. */
    static void copyToSystemClipboard(String text) {
        if (GraphicsEnvironment.isHeadless()) {
            throw new IllegalStateException("no clipboard is available");
        }
        StringSelection selection = new StringSelection(text);
        try {
            Toolkit.getDefaultToolkit().getSystemClipboard().setContents(selection, selection);
        } catch (IllegalStateException exception) {
            throw new IllegalStateException("the clipboard is in use by another application", exception);
        } catch (HeadlessException exception) {
            throw new IllegalStateException("no clipboard is available", exception);
        } catch (SecurityException exception) {
            throw new IllegalStateException("copying to the clipboard is not permitted", exception);
        }
    }

    // ---- Layout helpers -----------------------------------------------------------------------

    private static void addCentered(JPanel body, JComponent component, int top) {
        GridBagConstraints constraints = cell(0, GridBagConstraints.RELATIVE, GridBagConstraints.CENTER,
                new Insets(UIScale.scale(top), 0, 0, 0));
        body.add(component, constraints);
    }

    private static void addFullWidth(JPanel body, JComponent component, int top) {
        GridBagConstraints constraints = cell(0, GridBagConstraints.RELATIVE, GridBagConstraints.CENTER,
                new Insets(UIScale.scale(top), 0, 0, 0));
        constraints.fill = GridBagConstraints.HORIZONTAL;
        constraints.weightx = 1;
        body.add(component, constraints);
    }

    /** The second column of a section's table, which takes the spare width so the table stays left. */
    private static GridBagConstraints valueCell(int row) {
        GridBagConstraints constraints = cell(1, row, GridBagConstraints.LINE_START, new Insets(0, 0, UIScale.scale(3), 0));
        constraints.weightx = 1;
        return constraints;
    }

    private static GridBagConstraints cell(int column, int row, int anchor, Insets insets) {
        GridBagConstraints constraints = new GridBagConstraints();
        constraints.gridx = column;
        constraints.gridy = row;
        constraints.anchor = anchor;
        constraints.insets = insets;
        return constraints;
    }

    /**
     * The application icon at a size, smoothly scaled from the nearest larger image, with the
     * larger images as variants for displays that Java scales itself.
     *
     * @return null without images
     */
    static Icon applicationIcon(List<? extends Image> images, int size) {
        List<Image> sorted = new ArrayList<>(images);
        sorted.removeIf(image -> image.getWidth(null) <= 0);
        if (sorted.isEmpty()) {
            return null;
        }
        sorted.sort(Comparator.comparingInt(image -> image.getWidth(null)));
        Image source = sorted.stream().filter(image -> image.getWidth(null) >= size).findFirst()
                .orElse(sorted.getLast());
        BufferedImage base = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
        Graphics2D graphics = base.createGraphics();
        try {
            graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
            graphics.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
            graphics.drawImage(source, 0, 0, size, size, null);
        } finally {
            graphics.dispose();
        }
        List<Image> variants = new ArrayList<>();
        variants.add(base);
        sorted.stream().filter(image -> image.getWidth(null) > size).forEach(variants::add);
        return new ImageIcon(new BaseMultiResolutionImage(variants.toArray(Image[]::new)));
    }

    // ---- Accessors for the dialog and tests --------------------------------------------------

    JButton getCloseButton() {
        return closeButton;
    }

    JButton getGitHubButton() {
        return gitHubButton;
    }

    JButton getIssueButton() {
        return issueButton;
    }

    JButton getCopyButton() {
        return copyButton;
    }

    Section getSystemSection() {
        return systemSection;
    }

    Section getLicensesSection() {
        return licensesSection;
    }

    JLabel getIconLabel() {
        return iconLabel;
    }

    JLabel getNameLabel() {
        return nameLabel;
    }

    JLabel getVersionLabel() {
        return versionLabel;
    }

    JLabel getDevelopmentLabel() {
        return developmentLabel;
    }

    JLabel getDescriptionLabel() {
        return descriptionLabel;
    }

    JLabel getAuthorLabel() {
        return authorLabel;
    }

    JLabel getCopyrightLabel() {
        return copyrightLabel;
    }

    JLabel getLicenseLabel() {
        return licenseLabel;
    }

    JTextArea getMessageArea() {
        return messageArea;
    }

    JScrollPane getScrollPane() {
        return scrollPane;
    }

    DiagnosticReport getReport() {
        return report;
    }

    /**
     * An expandable section: a header button and its content, hidden at first. The header tells
     * assistive technologies whether the section is expanded, as well as showing an arrow.
     */
    final class Section extends JPanel {

        private final Header header;
        private final JComponent content;

        private Section(String title, int mnemonic, JComponent content) {
            super(new BorderLayout());
            setOpaque(false);
            this.content = content;
            header = new Header(title);
            header.setMnemonic(mnemonic);
            header.addActionListener(event -> setExpanded(!isExpanded()));
            content.setVisible(false);
            add(header, BorderLayout.NORTH);
            add(content, BorderLayout.CENTER);
        }

        boolean isExpanded() {
            return header.expanded;
        }

        void setExpanded(boolean expanded) {
            if (expanded == header.expanded) {
                return;
            }
            header.setExpanded(expanded);
            content.setVisible(expanded);
            revalidate();
            repaint();
            layoutListener.run();
        }

        JButton getHeader() {
            return header;
        }

        JComponent getContent() {
            return content;
        }
    }

    /** Header of a section: a borderless button with the expand or collapse arrow of trees. */
    private static final class Header extends JButton {

        private boolean expanded;

        private Header(String title) {
            super(title);
            putClientProperty(FlatClientProperties.STYLE_CLASS, CalendarStyle.STYLE_ABOUT_SECTION);
            putClientProperty(FlatClientProperties.BUTTON_TYPE, FlatClientProperties.BUTTON_TYPE_BORDERLESS);
            setHorizontalAlignment(SwingConstants.LEADING);
            showState();
        }

        private void setExpanded(boolean expanded) {
            AccessibleState before = state();
            this.expanded = expanded;
            showState();
            if (accessibleContext != null) {
                accessibleContext.firePropertyChange(AccessibleContext.ACCESSIBLE_STATE_PROPERTY, before, state());
            }
        }

        private AccessibleState state() {
            return expanded ? AccessibleState.EXPANDED : AccessibleState.COLLAPSED;
        }

        private void showState() {
            setIcon(UIManager.getIcon(expanded ? "Tree.expandedIcon" : "Tree.collapsedIcon"));
            getAccessibleContext().setAccessibleDescription(expanded ? "Expanded" : "Collapsed");
        }

        @Override
        public AccessibleContext getAccessibleContext() {
            if (accessibleContext == null) {
                accessibleContext = new AccessibleJButton() {
                    @Override
                    public AccessibleStateSet getAccessibleStateSet() {
                        AccessibleStateSet states = super.getAccessibleStateSet();
                        states.add(AccessibleState.EXPANDABLE);
                        states.add(state());
                        return states;
                    }
                };
            }
            return accessibleContext;
        }
    }

    /**
     * A message that wraps at a fixed width and can be selected and copied, for example an address
     * to open by hand. Hidden while there is no message.
     */
    private static final class MessageText extends JTextArea {

        private MessageText() {
            setEditable(false);
            setLineWrap(true);
            setWrapStyleWord(true);
            setOpaque(false);
            setVisible(false);
        }

        @Override
        public Dimension getPreferredSize() {
            Insets insets = getInsets();
            int width = UIScale.scale(MESSAGE_WIDTH);
            View root = getUI().getRootView(this);
            root.setSize(width, 0);
            int height = (int) Math.ceil(root.getPreferredSpan(View.Y_AXIS));
            return new Dimension(width + insets.left + insets.right, height + insets.top + insets.bottom);
        }
    }
}
