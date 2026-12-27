package com.github.lrsegura.hybridworkcalendar.ui;

import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.awt.event.ActionEvent;
import java.awt.event.KeyEvent;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Consumer;
import javax.swing.AbstractAction;
import javax.swing.BoxLayout;
import javax.swing.ButtonGroup;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JRadioButton;
import javax.swing.KeyStroke;

import com.formdev.flatlaf.FlatClientProperties;
import com.formdev.flatlaf.util.UIScale;
import com.github.lrsegura.hybridworkcalendar.export.EventCategory;
import com.github.lrsegura.hybridworkcalendar.export.ExportScope;
import com.github.lrsegura.hybridworkcalendar.export.ICalendarExportRequest;
import com.github.lrsegura.hybridworkcalendar.export.WorkdayFilter;
import com.github.lrsegura.hybridworkcalendar.i18n.Messages;

/**
 * Content of the Export to iCalendar dialog (RF-15): the period (the cursor's month or its year)
 * and the workdays to include, each a group of standard radio buttons, check boxes for what to
 * include (the work schedule, the vacation days and the holidays, RF-17), the suggested file name,
 * and Export... and Cancel. Escape cancels. It is a panel so that it can be tested without a
 * display; {@link ICalendarExportDialogs} shows it in a modal dialog.
 *
 * <p>The labels name the actual period, such as {@code Month — January 2027} and
 * {@code Year — 2027}, so that the choice is clear in either view.
 */
final class ICalendarOptionsPanel extends JPanel {

    /** In English; the panel shows its texts in the language of the export. */
    static final String PERIOD_HEADING = "Export period";
    static final String WORKDAYS_HEADING = "Include workdays";
    static final String FILE_NAME_CAPTION = "Suggested file name:";
    static final String EXPORT = "Export...";
    static final String CANCEL = "Cancel";

    private static final String CANCEL_ACTION = "cancelICalendarExport";

    private final ICalendarExportAction.Snapshot snapshot;
    private final Messages messages;
    private final Map<ExportScope, JRadioButton> periodButtons = new EnumMap<>(ExportScope.class);
    private final Map<EventCategory, JCheckBox> categoryButtons = new EnumMap<>(EventCategory.class);
    private final Map<WorkdayFilter, JRadioButton> filterButtons = new EnumMap<>(WorkdayFilter.class);
    /** Whether to include company days off in the periods that have some. */
    private boolean companyDaysWanted;
    private final JLabel fileNameLabel = new JLabel();
    private final JButton exportButton = new JButton();
    private final JButton cancelButton = new JButton();

    /**
     * Creates the panel.
     *
     * @param snapshot what the export started from: the cursor names the periods
     * @param initial  the choices selected at first
     * @param onExport receives the chosen options when Export... is pressed
     * @param onCancel runs on Cancel or Escape
     */
    ICalendarOptionsPanel(ICalendarExportAction.Snapshot snapshot, ICalendarExportAction.Options initial,
            Consumer<ICalendarExportAction.Options> onExport, Runnable onCancel) {
        super(new BorderLayout());
        this.snapshot = Objects.requireNonNull(snapshot, "Snapshot must not be null.");
        this.messages = snapshot.messages();
        String periodHeading = messages.text("ics.options.period");
        String workdaysHeading = messages.text("ics.options.workdays");
        Objects.requireNonNull(initial, "Initial options must not be null.");
        Objects.requireNonNull(onExport, "Export handler must not be null.");
        Objects.requireNonNull(onCancel, "Cancel handler must not be null.");

        JPanel form = new JPanel(new GridBagLayout());
        form.setBorder(CalendarStyle.padding(16, 20, 12, 20));
        int row = 0;
        form.add(heading(periodHeading), headingCell(row++, 0));
        JPanel periods = group(periodHeading);
        ButtonGroup periodGroup = new ButtonGroup();
        for (ExportScope scope : ExportScope.values()) {
            JRadioButton button = radio(periodLabel(scope), messages.mnemonic("ics.period." + scope.name() + ".mnemonic"),
                    periodHeading);
            button.addItemListener(event -> {
                showFileName();
                updateCompanyDays();
            });
            periodGroup.add(button);
            periodButtons.put(scope, button);
            periods.add(button);
        }
        form.add(periods, groupCell(row++));

        String contentHeading = messages.text("ics.options.content");
        form.add(heading(contentHeading), headingCell(row++, UIScale.scale(10)));
        JPanel contents = group(contentHeading);
        for (EventCategory category : EventCategory.values()) {
            boolean simulated = category == EventCategory.VACATION && snapshot.plan().simulation();
            String key = "ics.category." + category.name();
            JCheckBox button = new JCheckBox(messages.text(simulated ? key + ".simulation" : key));
            button.setMnemonic(messages.mnemonic(key + ".mnemonic"));
            button.getAccessibleContext().setAccessibleDescription(contentHeading);
            button.setEnabled(snapshot.isAvailable(category));
            if (!button.isEnabled()) {
                // A schedule that is not hybrid is active, but it has no cycle.
                boolean notHybrid = category == EventCategory.WORK_SCHEDULE && snapshot.schedule() != null;
                button.setToolTipText(messages.text(notHybrid ? "ics.workSchedule.notHybrid" : key + ".unavailable"));
            }
            button.addItemListener(event -> updateEnabled());
            categoryButtons.put(category, button);
            contents.add(button);
        }
        form.add(contents, groupCell(row++));
        if (!snapshot.plan().isEmpty()) {
            JLabel precedence = new JLabel(messages.text("ics.options.precedence"));
            precedence.putClientProperty(FlatClientProperties.STYLE_CLASS, CalendarStyle.STYLE_OPTIONS_HINT);
            precedence.setBorder(CalendarStyle.padding(4, 16, 0, 0));
            form.add(precedence, groupCell(row++));
        }

        form.add(heading(workdaysHeading), headingCell(row++, UIScale.scale(10)));
        JPanel filters = group(workdaysHeading);
        ButtonGroup filterGroup = new ButtonGroup();
        for (WorkdayFilter filter : WorkdayFilter.values()) {
            // Each mnemonic is underlined at its first occurrence: in English, the "a" of "and" for
            // On-site and remote days, whose "O" belongs to On-site days only.
            JRadioButton button = radio(filterLabel(filter, messages),
                    messages.mnemonic("ics.filter." + filter.name() + ".mnemonic"), workdaysHeading);
            filterGroup.add(button);
            filterButtons.put(filter, button);
            filters.add(button);
        }
        form.add(filters, groupCell(row++));

        JPanel fileName = new JPanel(new FlowLayout(FlowLayout.LEADING, UIScale.scale(6), 0));
        JLabel caption = new JLabel(messages.text("ics.options.fileName"));
        caption.putClientProperty(FlatClientProperties.STYLE_CLASS, CalendarStyle.STYLE_OPTIONS_HINT);
        caption.setLabelFor(fileNameLabel);
        fileName.add(caption);
        fileName.add(fileNameLabel);
        fileNameLabel.getAccessibleContext().setAccessibleName(messages.text("ics.options.fileName.accessibleName"));
        GridBagConstraints fileNameCell = groupCell(row);
        fileNameCell.insets = new Insets(UIScale.scale(12), 0, 0, 0);
        form.add(fileName, fileNameCell);
        add(form, BorderLayout.CENTER);

        exportButton.setText(messages.text("ics.options.export"));
        exportButton.setMnemonic(messages.mnemonic("ics.options.export.mnemonic"));
        cancelButton.setText(messages.text("ics.options.cancel"));
        exportButton.addActionListener(event -> onExport.accept(getSelectedOptions()));
        cancelButton.addActionListener(event -> onCancel.run());
        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.TRAILING, UIScale.scale(8), 0));
        buttons.setBorder(CalendarStyle.padding(0, 20, 16, 14));
        buttons.add(exportButton);
        buttons.add(cancelButton);
        add(buttons, BorderLayout.SOUTH);

        getInputMap(WHEN_IN_FOCUSED_WINDOW).put(KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0), CANCEL_ACTION);
        getActionMap().put(CANCEL_ACTION, new AbstractAction() {
            @Override
            public void actionPerformed(ActionEvent event) {
                onCancel.run();
            }
        });

        companyDaysWanted = initial.categories().contains(EventCategory.COMPANY_DAYS_OFF);
        JCheckBox companyDays = categoryButtons.get(EventCategory.COMPANY_DAYS_OFF);
        // Only the user's clicks: the box is also cleared while the period has no company days.
        companyDays.addActionListener(event -> companyDaysWanted = companyDays.isSelected());
        periodButtons.get(initial.scope()).setSelected(true);
        filterButtons.get(initial.filter()).setSelected(true);
        initial.categories().stream().filter(category -> category != EventCategory.COMPANY_DAYS_OFF)
                .forEach(category -> categoryButtons.get(category).setSelected(snapshot.isAvailable(category)));
        updateCompanyDays();
        updateEnabled();
        showFileName();
    }

    /**
     * Company days off can be included only in a period that has some. The choice made for one
     * period is back when it is selected again.
     */
    private void updateCompanyDays() {
        ExportScope scope = selected(periodButtons);
        JCheckBox button = categoryButtons.get(EventCategory.COMPANY_DAYS_OFF);
        if (scope == null || button == null) {
            // Still being built, or between the two periods.
            return;
        }
        boolean available = snapshot.isAvailable(EventCategory.COMPANY_DAYS_OFF, scope);
        button.setEnabled(available);
        button.setSelected(available && companyDaysWanted);
        button.setToolTipText(available ? null : messages.text("ics.category.COMPANY_DAYS_OFF.unavailable"));
    }

    /** The filter is about workdays only, and an export includes something. */
    private void updateEnabled() {
        filterButtons.values().forEach(button ->
                button.setEnabled(categoryButtons.get(EventCategory.WORK_SCHEDULE).isSelected()));
        exportButton.setEnabled(!selectedCategories().isEmpty());
    }

    private Set<EventCategory> selectedCategories() {
        Set<EventCategory> selected = EnumSet.noneOf(EventCategory.class);
        categoryButtons.forEach((category, button) -> {
            if (button.isSelected()) {
                selected.add(category);
            }
        });
        return selected;
    }

    /** The options selected now; at least one category is, whenever Export... can be pressed. */
    ICalendarExportAction.Options getSelectedOptions() {
        return new ICalendarExportAction.Options(selected(periodButtons), selected(filterButtons),
                selectedCategories());
    }

    /** What has the focus when the dialog opens: the selected period. */
    JComponent getInitialFocus() {
        return periodButtons.get(selected(periodButtons));
    }

    JRadioButton getPeriodButton(ExportScope scope) {
        return periodButtons.get(scope);
    }

    JCheckBox getCategoryButton(EventCategory category) {
        return categoryButtons.get(category);
    }

    JRadioButton getFilterButton(WorkdayFilter filter) {
        return filterButtons.get(filter);
    }

    JLabel getFileNameLabel() {
        return fileNameLabel;
    }

    JButton getExportButton() {
        return exportButton;
    }

    JButton getCancelButton() {
        return cancelButton;
    }

    /** The label of a period: {@code Month — January 2027} or {@code Year — 2027}, in English. */
    String periodLabel(ExportScope scope) {
        return messages.format("ics.period." + scope.name(), snapshot.period(scope).getPeriodName());
    }

    /** The label of a filter in English, such as {@code On-site days only}. */
    static String filterLabel(WorkdayFilter filter) {
        return filterLabel(filter, Messages.english());
    }

    static String filterLabel(WorkdayFilter filter, Messages messages) {
        return messages.text("ics.filter." + filter.name());
    }

    /** The file name the save dialog suggests for the selected period, whatever the filter. */
    private void showFileName() {
        ExportScope scope = selected(periodButtons);
        if (scope != null) {
            fileNameLabel.setText(snapshot.period(scope).getDefaultFileName(ICalendarExportRequest.EXTENSION));
        }
    }

    private static <K> K selected(Map<K, JRadioButton> buttons) {
        for (Map.Entry<K, JRadioButton> entry : buttons.entrySet()) {
            if (entry.getValue().isSelected()) {
                return entry.getKey();
            }
        }
        return null;
    }

    private static JLabel heading(String text) {
        JLabel label = new JLabel(text);
        label.putClientProperty(FlatClientProperties.STYLE_CLASS, CalendarStyle.STYLE_OPTIONS_HEADING);
        return label;
    }

    /** A group of radio buttons, named after its heading for assistive technologies. */
    private static JPanel group(String heading) {
        JPanel group = new JPanel();
        group.setLayout(new BoxLayout(group, BoxLayout.PAGE_AXIS));
        group.setBorder(CalendarStyle.padding(2, 12, 0, 0));
        group.getAccessibleContext().setAccessibleName(heading);
        return group;
    }

    private static JRadioButton radio(String text, char mnemonic, String group) {
        JRadioButton button = new JRadioButton(text);
        button.setMnemonic(mnemonic);
        button.getAccessibleContext().setAccessibleDescription(group);
        return button;
    }

    private static GridBagConstraints headingCell(int row, int top) {
        GridBagConstraints cell = groupCell(row);
        cell.insets = new Insets(top, 0, UIScale.scale(2), 0);
        return cell;
    }

    private static GridBagConstraints groupCell(int row) {
        GridBagConstraints cell = new GridBagConstraints();
        cell.gridx = 0;
        cell.gridy = row;
        cell.anchor = GridBagConstraints.LINE_START;
        cell.fill = GridBagConstraints.HORIZONTAL;
        cell.weightx = 1;
        return cell;
    }
}
