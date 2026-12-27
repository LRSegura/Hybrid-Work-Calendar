package com.github.lrsegura.hybridworkcalendar.ui;

import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.KeyboardFocusManager;
import java.awt.event.ActionEvent;
import java.awt.event.KeyEvent;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;
import java.util.function.Supplier;
import java.util.regex.Pattern;

import javax.swing.AbstractAction;
import javax.swing.BorderFactory;
import javax.swing.BoxLayout;
import javax.swing.ButtonGroup;
import javax.swing.DefaultCellEditor;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JRadioButton;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.KeyStroke;
import javax.swing.ListSelectionModel;
import javax.swing.UIManager;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.table.AbstractTableModel;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.TableCellRenderer;
import javax.swing.text.Document;

import com.formdev.flatlaf.FlatClientProperties;
import com.github.lrsegura.hybridworkcalendar.domain.DayCategory;
import com.github.lrsegura.hybridworkcalendar.domain.Holiday;
import com.github.lrsegura.hybridworkcalendar.domain.HolidayCalendar;
import com.github.lrsegura.hybridworkcalendar.domain.RegisteredDay;
import com.github.lrsegura.hybridworkcalendar.i18n.Localizable;
import com.github.lrsegura.hybridworkcalendar.i18n.LocalizedMessage;
import com.github.lrsegura.hybridworkcalendar.i18n.Messages;
import com.github.lrsegura.hybridworkcalendar.imports.CalendarImporter;
import com.github.lrsegura.hybridworkcalendar.imports.ImportAnalysis;
import com.github.lrsegura.hybridworkcalendar.imports.ImportAnalysis.SkippedEvent;
import com.github.lrsegura.hybridworkcalendar.imports.ImportSource;
import com.github.lrsegura.hybridworkcalendar.imports.SkipReason;

/**
 * Content of the import dialog (RF-21): a local iCalendar file or pasted text, what its days are,
 * the years to look at, and a preview to choose from. Reading happens in the background and changes
 * nothing; any change of the input discards the preview, and an outcome that arrives late is
 * ignored. The chosen days go to the manager, which saves them or not. It is a panel so that it can
 * be tested without a display.
 */
final class ImportPanel extends JPanel {

    private static final String CANCEL_ACTION = "cancelImport";
    private static final Pattern YEAR = Pattern.compile("\\d{1,4}");
    private static final int IMPORT_COLUMN = 0;
    private static final int DATE_COLUMN = 1;
    private static final int NAME_COLUMN = 2;
    private static final int STATUS_COLUMN = 3;
    /** Events named for each reason they were left out; more are only counted. */
    private static final int MAX_NAMED_EVENTS = 3;
    private static final int MAX_SHOWN_NAME = 60;

    /** Where the calendar comes from. */
    enum SourceKind {
        FILE, TEXT
    }

    private final Messages messages;
    private final HolidayCalendar registered;
    private final PlannerDialogs.ImportAnalyzer analyzer;
    private final Supplier<Path> fileChooser;
    private final Consumer<List<RegisteredDay>> onImport;
    private final Runnable onCancel;

    private final Map<DayCategory, JRadioButton> categoryButtons = new EnumMap<>(DayCategory.class);
    private final Map<SourceKind, JRadioButton> sourceButtons = new EnumMap<>(SourceKind.class);
    private final CardLayout sourceCards = new CardLayout();
    private final JPanel sourcePanel = new JPanel(sourceCards);
    private final JTextField fileField = new JTextField(30);
    private final JButton chooseButton = new JButton();
    private final JTextArea textArea = new JTextArea(4, 40);
    private final JTextField firstYearField = new JTextField(5);
    private final JTextField lastYearField = new JTextField(5);
    private final JButton previewButton = new JButton();
    private final PreviewTableModel tableModel = new PreviewTableModel();
    private final JTable table = new JTable();
    private final JTextArea messageArea = new JTextArea(5, 0);
    private final JButton selectAllButton = new JButton();
    private final JButton clearButton = new JButton();
    private final JButton importButton = new JButton();
    private final JButton cancelButton = new JButton();

    private Path file;
    /** The analysis under way, set to true when its outcome is no longer wanted; null when there is none. */
    private AtomicBoolean pending;
    private ImportAnalysis analysis;
    private ImportPreview preview;

    /**
     * Creates the panel.
     *
     * @param category    the category proposed
     * @param registered  the days in the manager now
     * @param year        the year proposed
     * @param fileChooser asks for the file, and returns null if the user cancels
     * @param onImport    receives the chosen days
     * @param onCancel    runs on Cancel and on Escape
     */
    ImportPanel(Messages messages, DayCategory category, HolidayCalendar registered, int year,
            PlannerDialogs.ImportAnalyzer analyzer, Supplier<Path> fileChooser, Consumer<List<RegisteredDay>> onImport,
            Runnable onCancel) {
        super(new BorderLayout(0, CalendarStyle.scale(10)));
        this.messages = Objects.requireNonNull(messages, "Messages must not be null.");
        this.registered = Objects.requireNonNull(registered, "Registered days must not be null.");
        this.analyzer = Objects.requireNonNull(analyzer, "Analyzer must not be null.");
        this.fileChooser = Objects.requireNonNull(fileChooser, "File chooser must not be null.");
        this.onImport = Objects.requireNonNull(onImport, "Import handler must not be null.");
        this.onCancel = Objects.requireNonNull(onCancel, "Cancel handler must not be null.");
        setBorder(CalendarStyle.padding(16, 20, 16, 20));
        add(createInput(), BorderLayout.NORTH);
        add(createTable(), BorderLayout.CENTER);
        JPanel south = new JPanel(new BorderLayout(0, CalendarStyle.scale(8)));
        south.add(createMessageArea(), BorderLayout.CENTER);
        south.add(createButtons(), BorderLayout.SOUTH);
        add(south, BorderLayout.SOUTH);

        categoryButtons.get(category).setSelected(true);
        sourceButtons.get(SourceKind.FILE).setSelected(true);
        firstYearField.setText(messages.year(year));
        lastYearField.setText(messages.year(year));
        getInputMap(WHEN_IN_FOCUSED_WINDOW).put(KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0), CANCEL_ACTION);
        getActionMap().put(CANCEL_ACTION, action(this::cancel));
        // Only from here on: what was set above is the input, not a change of it.
        categoryButtons.values().forEach(button -> button.addItemListener(event -> inputChanged()));
        sourceButtons.values().forEach(button -> button.addItemListener(event -> inputChanged()));
        for (JTextField field : List.of(firstYearField, lastYearField)) {
            onEdit(field.getDocument(), this::inputChanged);
        }
        onEdit(textArea.getDocument(), this::inputChanged);
        inputChanged();
    }

    // ---- Construction ----------------------------------------------------------------------

    private JComponent createInput() {
        JPanel input = new JPanel();
        input.setLayout(new BoxLayout(input, BoxLayout.PAGE_AXIS));
        JPanel categories = row("import.category");
        ButtonGroup categoryGroup = new ButtonGroup();
        for (DayCategory category : DayCategory.values()) {
            categoryButtons.put(category, radio("holidays.tab." + category.name(), "import.category", categoryGroup, categories));
        }
        input.add(categories);
        JPanel sources = row("import.source");
        ButtonGroup sourceGroup = new ButtonGroup();
        for (SourceKind kind : SourceKind.values()) {
            sourceButtons.put(kind, radio("import.source." + kind.name(), "import.source", sourceGroup, sources));
        }
        input.add(sources);

        fileField.setEditable(false);
        fileField.getAccessibleContext().setAccessibleName(messages.text("import.source.FILE"));
        configure(chooseButton, "import.choose", this::chooseFile);
        JPanel filePanel = new JPanel(new BorderLayout(CalendarStyle.scale(8), 0));
        filePanel.add(fileField, BorderLayout.CENTER);
        filePanel.add(chooseButton, BorderLayout.LINE_END);
        JPanel fileCard = new JPanel(new BorderLayout());
        fileCard.add(filePanel, BorderLayout.NORTH);
        textArea.getAccessibleContext().setAccessibleName(messages.text("import.source.TEXT"));
        // Tab leaves the text for the next field, as in the rest of the dialog.
        textArea.setFocusTraversalKeys(KeyboardFocusManager.FORWARD_TRAVERSAL_KEYS, null);
        textArea.setFocusTraversalKeys(KeyboardFocusManager.BACKWARD_TRAVERSAL_KEYS, null);
        sourcePanel.add(fileCard, SourceKind.FILE.name());
        sourcePanel.add(new JScrollPane(textArea), SourceKind.TEXT.name());
        sourcePanel.setBorder(CalendarStyle.padding(2, 0, 8, 0));
        input.add(sourcePanel);

        JPanel years = row("import.years");
        firstYearField.getAccessibleContext().setAccessibleName(messages.text("import.years.first"));
        lastYearField.getAccessibleContext().setAccessibleName(messages.text("import.years.last"));
        years.add(firstYearField);
        years.add(new JLabel(messages.text("import.years.to")));
        years.add(lastYearField);
        configure(previewButton, "import.preview", this::startPreview);
        years.add(previewButton);
        firstYearField.addActionListener(event -> startPreview());
        lastYearField.addActionListener(event -> startPreview());
        input.add(years);
        for (Component child : input.getComponents()) {
            ((JComponent) child).setAlignmentX(LEFT_ALIGNMENT);
        }
        return input;
    }

    private JPanel row(String key) {
        JPanel row = new JPanel(new FlowLayout(FlowLayout.LEADING, CalendarStyle.scale(8), CalendarStyle.scale(2)));
        row.getAccessibleContext().setAccessibleName(messages.text(key));
        JLabel caption = new JLabel(messages.text(key));
        caption.putClientProperty(FlatClientProperties.STYLE_CLASS, CalendarStyle.STYLE_FIELD_CAPTION);
        row.add(caption);
        return row;
    }

    private JRadioButton radio(String key, String group, ButtonGroup buttons, JPanel row) {
        JRadioButton button = new JRadioButton(messages.text(key));
        button.setMnemonic(messages.mnemonic(key + ".mnemonic"));
        button.getAccessibleContext().setAccessibleDescription(messages.text(group));
        buttons.add(button);
        row.add(button);
        return button;
    }

    private JComponent createTable() {
        table.setModel(tableModel);
        table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        table.getTableHeader().setReorderingAllowed(false);
        table.setFillsViewportHeight(true);
        table.putClientProperty("terminateEditOnFocusLost", Boolean.TRUE);
        table.getAccessibleContext().setAccessibleName(messages.text("import.list.accessibleName"));
        DefaultTableCellRenderer text = new DefaultTableCellRenderer();
        // The names are those of the calendar: one that starts with <html> is shown as it is.
        text.putClientProperty("html.disable", Boolean.TRUE);
        table.setDefaultRenderer(String.class, text);
        table.setDefaultEditor(String.class, new NameEditor());
        TableCellRenderer check = table.getDefaultRenderer(Boolean.class);
        table.setDefaultRenderer(Boolean.class, (owner, value, selected, focused, row, column) -> {
            Component component = check.getTableCellRendererComponent(owner, value, selected, focused, row, column);
            component.setEnabled(preview.getRows().get(row).isSelectable());
            return component;
        });
        DefaultTableCellRenderer status = new DefaultTableCellRenderer() {
            @Override
            protected void setValue(Object value) {
                super.setValue(value);
                // It may be cut, with a name in it. It never begins with one, so it is never HTML.
                setToolTipText((String) value);
            }
        };
        table.getColumnModel().getColumn(STATUS_COLUMN).setCellRenderer(status);
        // Room for the longest dates, such as Wednesday, September 29, 2027, in the font of the theme.
        int dateWidth = table.getFontMetrics(table.getFont()).stringWidth(messages.longDate(LocalDate.of(2027, 9, 29)))
                + CalendarStyle.scale(12);
        int[] widths = {CalendarStyle.scale(65), dateWidth, CalendarStyle.scale(170), CalendarStyle.scale(300)};
        for (int column = 0; column < widths.length; column++) {
            table.getColumnModel().getColumn(column).setPreferredWidth(widths[column]);
        }
        table.setFocusTraversalKeys(KeyboardFocusManager.FORWARD_TRAVERSAL_KEYS, null);
        table.setFocusTraversalKeys(KeyboardFocusManager.BACKWARD_TRAVERSAL_KEYS, null);
        table.getInputMap(WHEN_ANCESTOR_OF_FOCUSED_COMPONENT).put(KeyStroke.getKeyStroke(KeyEvent.VK_SPACE, 0), "toggleDay");
        table.getActionMap().put("toggleDay", action(this::toggleSelectedRow));
        // The table would swallow Escape, which leaves a name being corrected, or else the dialog.
        table.getActionMap().put("cancel", action(() -> {
            if (table.isEditing()) {
                table.getCellEditor().cancelCellEditing();
            } else {
                cancel();
            }
        }));
        JScrollPane scrollPane = new JScrollPane(table);
        scrollPane.setPreferredSize(new Dimension(Arrays.stream(widths).sum() + CalendarStyle.scale(16),
                CalendarStyle.scale(190)));
        return scrollPane;
    }

    private JComponent createMessageArea() {
        messageArea.setEditable(false);
        messageArea.setLineWrap(true);
        messageArea.setWrapStyleWord(true);
        messageArea.setOpaque(false);
        messageArea.setFont(UIManager.getFont("Label.font"));
        messageArea.setFocusTraversalKeys(KeyboardFocusManager.FORWARD_TRAVERSAL_KEYS, null);
        messageArea.setFocusTraversalKeys(KeyboardFocusManager.BACKWARD_TRAVERSAL_KEYS, null);
        messageArea.getAccessibleContext().setAccessibleName(messages.text("status.accessibleName"));
        JScrollPane scrollPane = new JScrollPane(messageArea, JScrollPane.VERTICAL_SCROLLBAR_AS_NEEDED,
                JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
        scrollPane.setBorder(BorderFactory.createEmptyBorder());
        return scrollPane;
    }

    private JComponent createButtons() {
        configure(selectAllButton, "import.selectAll", () -> changeSelection(ImportPreview::selectAllNew));
        configure(clearButton, "import.clear", () -> changeSelection(ImportPreview::clearSelection));
        configure(importButton, "import.import", this::importSelected);
        importButton.putClientProperty(FlatClientProperties.STYLE_CLASS, CalendarStyle.STYLE_PRIMARY_BUTTON);
        cancelButton.setText(messages.text("export.cancel"));
        cancelButton.putClientProperty(FlatClientProperties.STYLE_CLASS, CalendarStyle.STYLE_SECONDARY_BUTTON);
        cancelButton.addActionListener(event -> cancel());
        JPanel selection = new JPanel(new FlowLayout(FlowLayout.LEADING, CalendarStyle.scale(8), 0));
        selection.add(selectAllButton);
        selection.add(clearButton);
        JPanel outcome = new JPanel(new FlowLayout(FlowLayout.TRAILING, CalendarStyle.scale(8), 0));
        outcome.add(importButton);
        outcome.add(cancelButton);
        JPanel buttons = new JPanel(new BorderLayout());
        buttons.add(selection, BorderLayout.LINE_START);
        buttons.add(outcome, BorderLayout.LINE_END);
        return buttons;
    }

    private void configure(JButton button, String key, Runnable action) {
        button.setText(messages.text(key));
        button.putClientProperty(FlatClientProperties.STYLE_CLASS, CalendarStyle.STYLE_SECONDARY_BUTTON);
        button.setMnemonic(messages.mnemonic(key + ".mnemonic"));
        button.setToolTipText(messages.text(key + ".tooltip"));
        button.addActionListener(event -> action.run());
    }

    private static AbstractAction action(Runnable action) {
        return new AbstractAction() {
            @Override
            public void actionPerformed(ActionEvent event) {
                action.run();
            }
        };
    }

    private static void onEdit(Document document, Runnable action) {
        document.addDocumentListener(new DocumentListener() {
            @Override
            public void insertUpdate(DocumentEvent event) {
                action.run();
            }

            @Override
            public void removeUpdate(DocumentEvent event) {
                action.run();
            }

            @Override
            public void changedUpdate(DocumentEvent event) {
                // Attributes only: the text is the same.
            }
        });
    }

    // ---- Input -----------------------------------------------------------------------------

    private void chooseFile() {
        Path chosen = fileChooser.get();
        if (chosen != null) {
            file = chosen;
            fileField.setText(chosen.toString());
            inputChanged();
        }
    }

    /** What was read is about another input: it can no longer be imported. */
    private void inputChanged() {
        abandon();
        showPreview(null, null);
        sourceCards.show(sourcePanel, selected(sourceButtons).name());
        showMessage(LocalizedMessage.of("import.guide"), false);
    }

    /** Gives up the analysis under way, if any; its outcome will be ignored. */
    private void abandon() {
        if (pending != null) {
            pending.set(true);
            pending = null;
        }
    }

    private void startPreview() {
        if (pending != null) {
            return;
        }
        Optional<ImportSource> source = source();
        if (source.isEmpty()) {
            showMessage(LocalizedMessage.of("import.problem.source." + selected(sourceButtons).name()), true);
            return;
        }
        int[] years = years();
        if (years == null) {
            return;
        }
        AtomicBoolean cancelled = new AtomicBoolean();
        pending = cancelled;
        showPreview(null, null);
        showMessage(LocalizedMessage.of("import.reading"), false);
        analyzer.analyze(source.get(), years[0], years[1], cancelled::get, read -> {
            if (pending == cancelled) {
                pending = null;
                showPreview(read, new ImportPreview(read, selected(categoryButtons), registered));
                messageArea.setForeground(CalendarStyle.color(CalendarStyle.STATUS_INFO_TEXT));
                messageArea.setText(describe(read, preview));
                messageArea.setCaretPosition(0);
            }
        }, reason -> {
            if (pending == cancelled) {
                pending = null;
                showPreview(null, null);
                showMessage(LocalizedMessage.of("import.failed", reason), true);
            }
        });
        updateButtons();
    }

    private Optional<ImportSource> source() {
        return switch (selected(sourceButtons)) {
            case FILE -> Optional.ofNullable(file).map(ImportSource.LocalFile::new);
            case TEXT -> textArea.getText().isBlank() ? Optional.empty()
                    : Optional.of(new ImportSource.PastedText(textArea.getText()));
        };
    }

    /** The first and last year typed, or null after telling what is wrong with them. */
    private int[] years() {
        String first = firstYearField.getText().strip();
        String last = lastYearField.getText().strip();
        CalendarImporter.RangeProblem problem = CalendarImporter.RangeProblem.UNSUPPORTED_YEAR;
        if (YEAR.matcher(first).matches() && YEAR.matcher(last).matches()) {
            int[] years = {Integer.parseInt(first), Integer.parseInt(last)};
            problem = CalendarImporter.rangeProblem(years[0], years[1]).orElse(null);
            if (problem == null) {
                return years;
            }
        }
        showMessage(problem == CalendarImporter.RangeProblem.TOO_LONG
                ? LocalizedMessage.of("import.problem.years.TOO_LONG", CalendarImporter.MAX_YEARS)
                : LocalizedMessage.of("import.problem.years." + problem.name()), true);
        firstYearField.requestFocusInWindow();
        return null;
    }

    private static <K> K selected(Map<K, JRadioButton> buttons) {
        // While the choice changes, the group has no button selected for a moment.
        K first = null;
        for (Map.Entry<K, JRadioButton> entry : buttons.entrySet()) {
            if (entry.getValue().isSelected()) {
                return entry.getKey();
            }
            first = first == null ? entry.getKey() : first;
        }
        return first;
    }

    // ---- Preview ---------------------------------------------------------------------------

    private void showPreview(ImportAnalysis read, ImportPreview shown) {
        if (table.isEditing()) {
            table.getCellEditor().cancelCellEditing();
        }
        analysis = read;
        preview = shown;
        tableModel.fireTableDataChanged();
        updateButtons();
    }

    private void toggleSelectedRow() {
        int row = table.getSelectedRow();
        if (preview != null && row >= 0 && !table.isEditing()) {
            select(row, !preview.getRows().get(row).isSelected());
        }
    }

    private void select(int row, boolean selected) {
        preview.setSelected(preview.getRows().get(row), selected);
        // Another name of the same date may have been left out.
        tableModel.fireTableRowsUpdated(0, tableModel.getRowCount() - 1);
        updateButtons();
    }

    private void changeSelection(Consumer<ImportPreview> change) {
        if (preview != null && tableModel.getRowCount() > 0) {
            change.accept(preview);
            tableModel.fireTableRowsUpdated(0, tableModel.getRowCount() - 1);
            updateButtons();
        }
    }

    private void correctName(int row, String name) {
        if (preview.correctName(preview.getRows().get(row), name)) {
            messageArea.setText(describe(analysis, preview));
            messageArea.setForeground(CalendarStyle.color(CalendarStyle.STATUS_INFO_TEXT));
            tableModel.fireTableRowsUpdated(0, tableModel.getRowCount() - 1);
        } else {
            showMessage(LocalizedMessage.of("holidays.problem.name", Holiday.MAX_NAME_LENGTH), true);
        }
        updateButtons();
    }

    private void importSelected() {
        if (table.isEditing()) {
            // The name being typed belongs to the days to import; if it is not valid, or nothing was
            // typed, its day stays out.
            table.getCellEditor().stopCellEditing();
        }
        if (preview != null && preview.countSelected() > 0) {
            onImport.accept(preview.getSelectedDays());
        }
    }

    /** Closes without importing; an analysis under way is given up. */
    void cancel() {
        abandon();
        onCancel.run();
    }

    private void updateButtons() {
        int selected = preview == null ? 0 : preview.countSelected();
        boolean some = preview != null && preview.count(ImportPreview.Status.NEW) > 0;
        previewButton.setEnabled(pending == null);
        selectAllButton.setEnabled(some);
        clearButton.setEnabled(selected > 0);
        importButton.setEnabled(selected > 0);
    }

    /** The counts of dates and events, and why some events were left out. */
    private String describe(ImportAnalysis read, ImportPreview shown) {
        List<String> lines = new ArrayList<>();
        lines.add(messages.format("import.count.dates", shown.countDates(), shown.countDates(ImportPreview.Status.NEW),
                shown.countDates(ImportPreview.Status.DUPLICATE), shown.countDates(ImportPreview.Status.CONFLICT),
                shown.countDates(ImportPreview.Status.CHOICE), shown.countDates(ImportPreview.Status.INVALID_NAME)));
        lines.add(messages.format("import.count.others", read.repeatedDates(), read.datesOutside()));
        lines.add(messages.format("import.count.events", read.eventCount(), read.skipped().size()));
        if (read.limitedSeries() > 0) {
            lines.add(messages.format("import.count.series", read.limitedSeries()));
        }
        Map<SkipReason, List<SkippedEvent>> byReason = new EnumMap<>(SkipReason.class);
        read.skipped().forEach(event -> byReason.computeIfAbsent(event.reason(), reason -> new ArrayList<>()).add(event));
        byReason.forEach((reason, events) -> {
            List<String> named = events.stream().limit(MAX_NAMED_EVENTS).map(this::describe).toList();
            lines.add(messages.format(events.size() > MAX_NAMED_EVENTS ? "import.skipped.andOthers" : "import.skipped",
                    messages.text("import.skip." + reason.name()), events.size(), String.join(", ", named)));
        });
        return String.join("\n", lines);
    }

    private String describe(SkippedEvent event) {
        String name = shorten(event.name().display());
        return name.isEmpty() ? messages.format("import.skipped.event", event.line())
                : messages.format("import.skipped.event.named", event.line(), name);
    }


    private static String shorten(String name) {
        return name.codePointCount(0, name.length()) <= MAX_SHOWN_NAME ? name
                : name.substring(0, name.offsetByCodePoints(0, MAX_SHOWN_NAME)) + "…";
    }

    private String describeStatus(ImportPreview.Row row) {
        String text = switch (row.status()) {
            case CONFLICT -> {
                String name = preview.getExisting(row.date()).orElseThrow().name();
                yield name.isEmpty() ? messages.text("import.status.CONFLICT.unnamed")
                        : messages.format("import.status.CONFLICT", name);
            }
            case INVALID_NAME -> messages.text("import.status.INVALID_NAME." + row.problem().orElseThrow().name());
            case NEW, CHOICE, DUPLICATE -> messages.text("import.status." + row.status().name());
        };
        // A second reason for the date, which changes nothing in the count of non-working days.
        return preview.getOther(row.date()).map(other -> messages.format("import.status.withOther", text,
                other.name().isEmpty() ? messages.text("import.other." + other.category().name())
                        : messages.format("import.other." + other.category().name() + ".named", other.name()))).orElse(text);
    }

    private void showMessage(Localizable message, boolean error) {
        messageArea.setForeground(CalendarStyle.color(
                error ? CalendarStyle.STATUS_ERROR_TEXT : CalendarStyle.STATUS_INFO_TEXT));
        messageArea.setText(messages.render(message));
        messageArea.setCaretPosition(0);
    }

    JComponent getInitialFocus() {
        return chooseButton;
    }

    // ---- Accessors for tests ---------------------------------------------------------------

    JRadioButton getCategoryButton(DayCategory category) {
        return categoryButtons.get(category);
    }

    JRadioButton getSourceButton(SourceKind kind) {
        return sourceButtons.get(kind);
    }

    JButton getChooseButton() {
        return chooseButton;
    }

    JTextField getFileField() {
        return fileField;
    }

    JTextArea getTextArea() {
        return textArea;
    }

    JTextField getFirstYearField() {
        return firstYearField;
    }

    JTextField getLastYearField() {
        return lastYearField;
    }

    JButton getPreviewButton() {
        return previewButton;
    }

    JTable getTable() {
        return table;
    }

    JButton getSelectAllButton() {
        return selectAllButton;
    }

    JButton getClearButton() {
        return clearButton;
    }

    JButton getImportButton() {
        return importButton;
    }

    JButton getCancelButton() {
        return cancelButton;
    }

    String getMessageText() {
        return messageArea.getText();
    }

    /**
     * Corrects a name. It begins with the name as shown, which is not the one in the calendar: it is
     * a correction only if the user changes it or presses Enter, and not because the editing ends by
     * itself, such as with a click elsewhere.
     */
    private static final class NameEditor extends DefaultCellEditor {

        private final JTextField field;
        private String shown = "";
        private boolean confirmed;

        NameEditor() {
            super(new JTextField());
            field = (JTextField) getComponent();
            // The name of the editors of a table, which the look and feel knows them by.
            field.setName("Table.editor");
            field.removeActionListener(delegate);
            field.addActionListener(event -> {
                confirmed = true;
                stopCellEditing();
            });
        }

        @Override
        public Component getTableCellEditorComponent(JTable owner, Object value, boolean selected, int row, int column) {
            shown = (String) value;
            confirmed = false;
            return super.getTableCellEditorComponent(owner, value, selected, row, column);
        }

        /** The correction, or null if there is none. */
        @Override
        public Object getCellEditorValue() {
            return confirmed || !field.getText().equals(shown) ? field.getText() : null;
        }
    }

    private final class PreviewTableModel extends AbstractTableModel {

        private static final List<String> COLUMNS = List.of("import.column.import", "holidays.column.date",
                "import.column.name", "import.column.status");

        @Override
        public int getRowCount() {
            return preview == null ? 0 : preview.getRows().size();
        }

        @Override
        public int getColumnCount() {
            return COLUMNS.size();
        }

        @Override
        public String getColumnName(int column) {
            return messages.text(COLUMNS.get(column));
        }

        @Override
        public Class<?> getColumnClass(int column) {
            return column == IMPORT_COLUMN ? Boolean.class : String.class;
        }

        @Override
        public boolean isCellEditable(int row, int column) {
            ImportPreview.Row shown = preview.getRows().get(row);
            return column == IMPORT_COLUMN ? shown.isSelectable() : column == NAME_COLUMN && shown.isCorrectable();
        }

        @Override
        public Object getValueAt(int row, int column) {
            ImportPreview.Row shown = preview.getRows().get(row);
            return switch (column) {
                case IMPORT_COLUMN -> shown.isSelected();
                case DATE_COLUMN -> messages.longDate(shown.date());
                case NAME_COLUMN -> shown.name();
                default -> describeStatus(shown);
            };
        }

        @Override
        public void setValueAt(Object value, int row, int column) {
            if (column == IMPORT_COLUMN) {
                select(row, (Boolean) value);
            } else if (column == NAME_COLUMN && value != null) {
                correctName(row, (String) value);
            }
        }
    }
}
