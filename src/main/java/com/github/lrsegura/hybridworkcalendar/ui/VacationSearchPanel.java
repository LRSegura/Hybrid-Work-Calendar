package com.github.lrsegura.hybridworkcalendar.ui;

import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.FontMetrics;
import java.awt.KeyboardFocusManager;
import java.awt.event.ActionEvent;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.Supplier;

import javax.swing.AbstractAction;
import javax.swing.BorderFactory;
import javax.swing.DefaultListCellRenderer;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.JTextArea;
import javax.swing.KeyStroke;
import javax.swing.ListSelectionModel;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import javax.swing.table.AbstractTableModel;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.TableCellRenderer;
import javax.swing.table.TableColumn;

import com.formdev.flatlaf.FlatClientProperties;
import com.github.lrsegura.hybridworkcalendar.domain.HolidayCalendar;
import com.github.lrsegura.hybridworkcalendar.domain.VacationObjective;
import com.github.lrsegura.hybridworkcalendar.domain.VacationRequest;
import com.github.lrsegura.hybridworkcalendar.domain.VacationResult;
import com.github.lrsegura.hybridworkcalendar.domain.VacationResult.WorkModeDays;
import com.github.lrsegura.hybridworkcalendar.domain.VacationSearch;
import com.github.lrsegura.hybridworkcalendar.domain.WorkSchedule;
import com.github.lrsegura.hybridworkcalendar.i18n.LocalizedMessage;
import com.github.lrsegura.hybridworkcalendar.i18n.Localizable;
import com.github.lrsegura.hybridworkcalendar.i18n.Messages;

/**
 * Content of the Find best dates dialog (RF-17): the range of possible starts, what to look for,
 * and up to ten results, the best first. Use this start hands one over; nothing else leaves the
 * panel, and nothing is saved.
 *
 * <p>The search runs on the Event Dispatch Thread: its range and its days are bounded, so the
 * longest one takes some milliseconds. Its results are removed when a control changes. A cycle or
 * holidays still being saved when the dialog opened may be applied while it is open: a result is
 * handed over only if they are those it was calculated with, and otherwise the search runs again.
 */
final class VacationSearchPanel extends JPanel {

    static final int MAX_RESULTS = 10;

    private static final String CANCEL_ACTION = "cancelSearch";
    private static final String USE_ACTION = "useSelectedStart";
    private static final List<String> COLUMNS = List.of("start", "end", "return", "daysOff", "calendarDays", "holidays",
            "onSite", "remote");
    /** The columns before this one hold dates, and the others numbers. */
    private static final int FIRST_NUMBER_COLUMN = 3;
    /** The columns from this one on are about the work modes of a hybrid cycle. */
    private static final int FIRST_MODE_COLUMN = 6;

    /** What a result depends on besides the controls. */
    record Inputs(HolidayCalendar holidays, WorkSchedule schedule) {

        Inputs {
            Objects.requireNonNull(holidays, "Holidays must not be null.");
        }

        /** Whether there is a hybrid cycle, without which on-site days cannot be compared. */
        boolean hasCycle() {
            return WorkSchedule.hybridCycleOf(schedule) != null;
        }
    }

    private final Messages messages;
    private final int days;
    private final Supplier<Inputs> inputs;
    private final Consumer<VacationRequest> onUse;
    private final Runnable onCancel;

    private final DateField firstField;
    private final DateField lastField;
    private final JComboBox<VacationObjective> objectiveComboBox = new JComboBox<>();
    private final JLabel noScheduleLabel = new JLabel();
    private final JButton searchButton = new JButton();
    private final JButton useButton = new JButton();
    private final JButton cancelButton = new JButton();
    private final JTextArea messageArea = new JTextArea(2, 0);
    private final ResultTableModel tableModel = new ResultTableModel();
    private final JTable table = new JTable();
    /** The columns about work modes, which are not shown while the active schedule is not hybrid. */
    private final List<TableColumn> modeColumns = new ArrayList<>();

    private List<VacationResult> results = List.of();
    /** What the results were calculated with. */
    private Inputs searched;

    /**
     * Creates the panel.
     *
     * @param days     the vacation days to spend
     * @param first    the first possible start shown first
     * @param last     the last possible start shown first
     * @param inputs   the registered holidays and the active schedule now
     * @param onUse    receives the chosen vacation
     * @param onCancel runs on Cancel and on Escape
     */
    VacationSearchPanel(Messages messages, int days, LocalDate first, LocalDate last, Supplier<Inputs> inputs,
            Consumer<VacationRequest> onUse, Runnable onCancel) {
        super(new BorderLayout(0, CalendarStyle.scale(10)));
        this.messages = Objects.requireNonNull(messages, "Messages must not be null.");
        this.days = days;
        this.inputs = Objects.requireNonNull(inputs, "Inputs must not be null.");
        this.onUse = Objects.requireNonNull(onUse, "Use handler must not be null.");
        this.onCancel = Objects.requireNonNull(onCancel, "Cancel handler must not be null.");
        firstField = new DateField(messages, messages.text("search.first"));
        lastField = new DateField(messages, messages.text("search.last"));
        firstField.setDate(first);
        lastField.setDate(last);

        setBorder(CalendarStyle.padding(16, 20, 16, 20));
        add(createForm(), BorderLayout.NORTH);
        add(createTable(), BorderLayout.CENTER);
        add(createButtons(), BorderLayout.SOUTH);
        showObjectives(inputs.get());

        firstField.onChange(this::discardResults);
        lastField.onChange(this::discardResults);
        objectiveComboBox.addActionListener(event -> discardResults());
        getInputMap(WHEN_IN_FOCUSED_WINDOW).put(KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0), CANCEL_ACTION);
        getActionMap().put(CANCEL_ACTION, action(onCancel));
        discardResults();
    }

    // ---- Construction ----------------------------------------------------------------------

    private JComponent createForm() {
        objectiveComboBox.setRenderer(new DefaultListCellRenderer() {
            @Override
            public Component getListCellRendererComponent(JList<?> list, Object value, int index, boolean isSelected,
                    boolean cellHasFocus) {
                return super.getListCellRendererComponent(list,
                        value == null ? "" : messages.text("search.objective." + ((VacationObjective) value).name()),
                        index, isSelected, cellHasFocus);
            }
        });
        JPanel fields = new JPanel(new FlowLayout(FlowLayout.LEADING, 0, 0));
        fields.add(field("search.first", firstField, firstField.getDayField()));
        fields.add(field("search.last", lastField, lastField.getDayField()));
        fields.add(field("search.objective", objectiveComboBox, objectiveComboBox));
        JPanel searchCell = new JPanel(new BorderLayout());
        configure(searchButton, "search.search", CalendarStyle.STYLE_SECONDARY_BUTTON, this::search);
        searchCell.add(searchButton, BorderLayout.SOUTH);
        fields.add(searchCell);

        JLabel explanation = hint(messages.format("search.explanation",
                messages.plural("search.days", days), VacationSearch.MAX_RANGE_DAYS));
        noScheduleLabel.putClientProperty(FlatClientProperties.STYLE_CLASS, CalendarStyle.STYLE_OPTIONS_HINT);
        JPanel hints = new JPanel(new BorderLayout(0, CalendarStyle.scale(2)));
        hints.add(explanation, BorderLayout.NORTH);
        hints.add(noScheduleLabel, BorderLayout.SOUTH);

        JPanel form = new JPanel(new BorderLayout(0, CalendarStyle.scale(8)));
        form.add(hints, BorderLayout.NORTH);
        form.add(fields, BorderLayout.CENTER);
        return form;
    }

    private static JLabel hint(String text) {
        JLabel label = new JLabel(text);
        label.putClientProperty(FlatClientProperties.STYLE_CLASS, CalendarStyle.STYLE_OPTIONS_HINT);
        return label;
    }

    private JPanel field(String key, JComponent control, JComponent focused) {
        JLabel caption = new JLabel(messages.text(key));
        caption.putClientProperty(FlatClientProperties.STYLE_CLASS, CalendarStyle.STYLE_FIELD_CAPTION);
        caption.setDisplayedMnemonic(messages.mnemonic(key + ".mnemonic"));
        caption.setLabelFor(focused);
        JPanel field = new JPanel(new BorderLayout(0, CalendarStyle.scale(4)));
        field.setBorder(CalendarStyle.padding(0, 0, 0, 12));
        field.add(caption, BorderLayout.NORTH);
        field.add(control, BorderLayout.CENTER);
        return field;
    }

    private JComponent createTable() {
        // Not in the field initializer: the column names need the messages.
        table.setModel(tableModel);
        table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        table.getTableHeader().setReorderingAllowed(false);
        table.setFillsViewportHeight(true);
        table.getAccessibleContext().setAccessibleName(messages.text("search.results.accessibleName"));
        FontMetrics metrics = table.getFontMetrics(table.getFont());
        DefaultTableCellRenderer numberRenderer = new DefaultTableCellRenderer();
        numberRenderer.setHorizontalAlignment(SwingConstants.RIGHT);
        int width = 0;
        for (int column = 0; column < COLUMNS.size(); column++) {
            String widest = column < FIRST_NUMBER_COLUMN ? messages.compactDate(LocalDate.of(2026, 9, 30)) : "999";
            int columnWidth = Math.max(metrics.stringWidth(widest), metrics.stringWidth(tableModel.getColumnName(column)))
                    + CalendarStyle.scale(20);
            TableColumn tableColumn = table.getColumnModel().getColumn(column);
            tableColumn.setPreferredWidth(columnWidth);
            boolean number = column >= FIRST_NUMBER_COLUMN;
            tableColumn.setHeaderRenderer(headerRenderer(number ? SwingConstants.RIGHT : SwingConstants.LEFT));
            if (number) {
                tableColumn.setCellRenderer(numberRenderer);
            }
            modeColumns.add(tableColumn);
            width += columnWidth;
        }
        modeColumns.subList(0, FIRST_MODE_COLUMN).clear();
        // Tab leaves the table, and Enter uses the selected result instead of moving down.
        table.setFocusTraversalKeys(KeyboardFocusManager.FORWARD_TRAVERSAL_KEYS, null);
        table.setFocusTraversalKeys(KeyboardFocusManager.BACKWARD_TRAVERSAL_KEYS, null);
        table.getInputMap(WHEN_ANCESTOR_OF_FOCUSED_COMPONENT).put(KeyStroke.getKeyStroke(KeyEvent.VK_ENTER, 0), USE_ACTION);
        table.getActionMap().put(USE_ACTION, action(this::use));
        // The table would swallow Escape, which cancels the dialog.
        table.getActionMap().put("cancel", action(onCancel));
        table.getSelectionModel().addListSelectionListener(event -> updateButtons());
        table.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent event) {
                if (event.getClickCount() == 2 && SwingUtilities.isLeftMouseButton(event)) {
                    use();
                }
            }
        });
        JScrollPane scrollPane = new JScrollPane(table);
        scrollPane.setPreferredSize(new Dimension(width + CalendarStyle.scale(20),
                table.getRowHeight() * MAX_RESULTS + CalendarStyle.scale(36)));

        messageArea.setEditable(false);
        messageArea.setFocusable(false);
        messageArea.setOpaque(false);
        messageArea.setLineWrap(true);
        messageArea.setWrapStyleWord(true);
        messageArea.setFont(UIManager.getFont("Label.font"));
        messageArea.setBorder(BorderFactory.createEmptyBorder());
        messageArea.getAccessibleContext().setAccessibleName(messages.text("status.accessibleName"));
        JPanel content = new JPanel(new BorderLayout(0, CalendarStyle.scale(8)));
        content.add(messageArea, BorderLayout.NORTH);
        content.add(scrollPane, BorderLayout.CENTER);
        return content;
    }

    /** The headings of the theme, aligned like the cells below them. */
    private static TableCellRenderer headerRenderer(int alignment) {
        return (table, value, isSelected, hasFocus, row, column) -> {
            Component heading = table.getTableHeader().getDefaultRenderer()
                    .getTableCellRendererComponent(table, value, isSelected, hasFocus, row, column);
            if (heading instanceof JLabel label) {
                // The theme shares one component among all the headings.
                label.setHorizontalAlignment(alignment);
            }
            return heading;
        };
    }

    private JComponent createButtons() {
        configure(useButton, "search.use", CalendarStyle.STYLE_PRIMARY_BUTTON, this::use);
        cancelButton.setText(messages.text("export.cancel"));
        cancelButton.putClientProperty(FlatClientProperties.STYLE_CLASS, CalendarStyle.STYLE_SECONDARY_BUTTON);
        cancelButton.addActionListener(event -> onCancel.run());
        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.TRAILING, CalendarStyle.scale(8), 0));
        buttons.add(useButton);
        buttons.add(cancelButton);
        return buttons;
    }

    private void configure(JButton button, String key, String style, Runnable action) {
        button.setText(messages.text(key));
        button.setMnemonic(messages.mnemonic(key + ".mnemonic"));
        button.setToolTipText(messages.text(key + ".tooltip"));
        button.putClientProperty(FlatClientProperties.STYLE_CLASS, style);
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

    // ---- Search ----------------------------------------------------------------------------

    /**
     * Offers what can be looked for: on-site days only with a hybrid cycle, and first then. What
     * was chosen is kept if it still can.
     */
    private void showObjectives(Inputs current) {
        boolean hasCycle = current.hasCycle();
        noScheduleLabel.setText(messages.text(current.schedule() == null ? "search.noSchedule" : "search.notHybrid"));
        noScheduleLabel.setVisible(!hasCycle);
        showModeColumns(hasCycle || current.schedule() == null);
        if (objectiveComboBox.getItemCount() == (hasCycle ? 3 : 2)) {
            return;
        }
        Object chosen = objectiveComboBox.getSelectedItem();
        objectiveComboBox.removeAllItems();
        if (hasCycle) {
            objectiveComboBox.addItem(VacationObjective.ON_SITE_DAYS);
        }
        objectiveComboBox.addItem(VacationObjective.CONTINUOUS_DAYS_OFF);
        objectiveComboBox.addItem(VacationObjective.WEEKDAY_HOLIDAYS);
        if (chosen != null && (hasCycle || chosen != VacationObjective.ON_SITE_DAYS)) {
            objectiveComboBox.setSelectedItem(chosen);
        }
    }

    /** Without a schedule the columns stay, with no values: a cycle can be applied meanwhile. */
    private void showModeColumns(boolean shown) {
        if (shown == (table.getColumnCount() > FIRST_MODE_COLUMN)) {
            return;
        }
        for (TableColumn column : modeColumns) {
            if (shown) {
                table.addColumn(column);
            } else {
                table.removeColumn(column);
            }
        }
    }

    private void search() {
        search(null);
    }

    /** Searches with the current holidays and schedule; a note goes before the outcome. */
    private void search(Localizable note) {
        Inputs current = inputs.get();
        showObjectives(current);
        LocalDate first = firstField.getDate();
        LocalDate last = lastField.getDate();
        LocalizedMessage problem = first == null || last == null ? LocalizedMessage.of("search.problem.date")
                : VacationSearch.rangeProblem(first, last).map(range -> LocalizedMessage.of(
                        "search.problem." + range.name(), VacationSearch.MAX_RANGE_DAYS)).orElse(null);
        if (problem != null) {
            show(List.of(), current, problem, true);
            return;
        }
        VacationObjective objective = (VacationObjective) objectiveComboBox.getSelectedItem();
        List<VacationResult> found = new VacationSearch(first, last, days, objective)
                .run(current.holidays(), current.schedule());
        LocalizedMessage outcome = found.isEmpty() ? LocalizedMessage.of("search.none")
                : LocalizedMessage.of("search.found", Math.min(MAX_RESULTS, found.size()), found.size(),
                        LocalizedMessage.of("search.order." + objective.name()
                                + (current.hasCycle() ? "" : ".noSchedule")));
        show(found.subList(0, Math.min(MAX_RESULTS, found.size())), current,
                note == null ? outcome : LocalizedMessage.of("status.twoSentences", note, outcome), false);
        if (!results.isEmpty()) {
            table.getSelectionModel().setSelectionInterval(0, 0);
        }
    }

    /** Hands over the selected result, or searches again if it is out of date. */
    private void use() {
        Optional<VacationResult> selected = getSelected();
        if (selected.isEmpty()) {
            return;
        }
        if (!inputs.get().equals(searched)) {
            search(LocalizedMessage.of("search.changed"));
            return;
        }
        onUse.accept(selected.get().request());
    }

    private void discardResults() {
        show(List.of(), null, LocalizedMessage.of("search.guide"), false);
    }

    private void show(List<VacationResult> shown, Inputs with, Localizable message, boolean error) {
        results = shown;
        searched = with;
        tableModel.fireTableDataChanged();
        messageArea.setForeground(CalendarStyle.color(
                error ? CalendarStyle.STATUS_ERROR_TEXT : CalendarStyle.STATUS_INFO_TEXT));
        messageArea.setText(messages.render(message));
        updateButtons();
    }

    private void updateButtons() {
        useButton.setEnabled(getSelected().isPresent());
    }

    private Optional<VacationResult> getSelected() {
        int row = table.getSelectedRow();
        return row < 0 || row >= results.size() ? Optional.empty() : Optional.of(results.get(row));
    }

    JComponent getInitialFocus() {
        return firstField.getDayField();
    }

    // ---- Accessors for tests ---------------------------------------------------------------

    DateField getFirstField() {
        return firstField;
    }

    DateField getLastField() {
        return lastField;
    }

    JComboBox<VacationObjective> getObjectiveComboBox() {
        return objectiveComboBox;
    }

    JButton getSearchButton() {
        return searchButton;
    }

    JButton getUseButton() {
        return useButton;
    }

    JButton getCancelButton() {
        return cancelButton;
    }

    JTable getTable() {
        return table;
    }

    List<VacationResult> getResults() {
        return results;
    }

    String getMessageText() {
        return messageArea.getText();
    }

    boolean isNoScheduleHintShown() {
        return noScheduleLabel.isVisible();
    }

    String getNoScheduleText() {
        return noScheduleLabel.getText();
    }

    private final class ResultTableModel extends AbstractTableModel {

        @Override
        public int getRowCount() {
            return results.size();
        }

        @Override
        public int getColumnCount() {
            return COLUMNS.size();
        }

        @Override
        public String getColumnName(int column) {
            return messages.text("search.column." + COLUMNS.get(column));
        }

        @Override
        public Object getValueAt(int row, int column) {
            VacationResult result = results.get(row);
            // Without a schedule the work modes are unknown, which is not zero.
            return switch (column) {
                case 0 -> messages.compactDate(result.start());
                case 1 -> messages.compactDate(result.end());
                case 2 -> messages.compactDate(result.returnToWork());
                case 3 -> Integer.toString(result.continuousDaysOff());
                case 4 -> Integer.toString(result.calendarDays());
                case 5 -> Integer.toString(result.weekdayHolidays());
                case 6 -> result.workModeDays().map(WorkModeDays::onSite).map(String::valueOf).orElse("\u2013");
                default -> result.workModeDays().map(WorkModeDays::remote).map(String::valueOf).orElse("\u2013");
            };
        }
    }
}
