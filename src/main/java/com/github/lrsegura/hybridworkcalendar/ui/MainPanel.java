package com.github.lrsegura.hybridworkcalendar.ui;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.FontMetrics;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.event.KeyEvent;
import java.io.IOException;
import java.time.Clock;
import java.time.LocalDate;
import java.time.Month;
import java.time.YearMonth;
import java.util.Objects;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executor;
import java.util.function.Consumer;
import java.util.regex.Pattern;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JFormattedTextField;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JSpinner;
import javax.swing.JTextArea;
import javax.swing.SpinnerNumberModel;
import javax.swing.SwingConstants;
import javax.swing.SwingWorker;
import javax.swing.UIManager;

import com.formdev.flatlaf.FlatClientProperties;
import com.formdev.flatlaf.ui.FlatEmptyBorder;
import com.formdev.flatlaf.util.UIScale;
import com.github.lrsegura.hybridworkcalendar.config.ConfigLoadResult;
import com.github.lrsegura.hybridworkcalendar.config.ScheduleConfigStore;
import com.github.lrsegura.hybridworkcalendar.domain.CalendarMonth;
import com.github.lrsegura.hybridworkcalendar.domain.WorkMode;
import com.github.lrsegura.hybridworkcalendar.domain.WorkSchedule;
import com.github.lrsegura.hybridworkcalendar.ui.ChevronIcon.Direction;

/**
 * Content of the main window: the cycle settings, the month toolbar, the calendar and the legend.
 * It coordinates four separate kinds of state:
 *
 * <ul>
 *     <li>pending: the spinner values and the selected week, which change nothing by themselves;</li>
 *     <li>active: the {@link WorkSchedule} applied by the last successful Generate, if any;</li>
 *     <li>persisted: the configuration file, written only by Generate and Reset;</li>
 *     <li>presentation: the visible month (the hover is owned by the calendar panel).</li>
 * </ul>
 *
 * <p>The cycle settings section shows the pending controls and, in its header, the active cycle,
 * so the two are never confused. Month navigation lives in a separate toolbar.
 *
 * <p>File operations run on the given executor, outside the Event Dispatch Thread, one at a time:
 * Generate and Reset are disabled while one is in progress. A new state becomes active only after
 * it has been saved, so a failed write leaves both the file and the active cycle unchanged.
 *
 * <p>It is a panel rather than part of the window so that this coordination can be tested headless.
 */
final class MainPanel extends JPanel {

    private static final Pattern WHOLE_NUMBER = Pattern.compile("\\d{1,9}");
    private static final String GENERATE_TOOLTIP = "Apply the cycle, starting with the selected week as the first on-site week";
    private static final String GENERATE_DISABLED_TOOLTIP = "Select the first on-site week in the calendar first";
    private static final String SELECTED_WEEK_TOOLTIP = "Click any day of a week, or use the arrow keys and Enter, "
            + "to choose the first on-site week.";
    private static final String NO_SELECTED_WEEK_TEXT = "Click a week in the calendar";
    private static final String NO_ACTIVE_CYCLE_TEXT = "No active cycle";

    // Spacing in unscaled pixels: FlatLaf borders scale it themselves, layout gaps are scaled
    // with CalendarStyle.scale. Control heights come from the theme (controlMinimumHeight).
    /** Space between the window sides and the sections; it lines them up with the calendar cells. */
    private static final int OUTER_PADDING = 11;
    private static final int SECTION_GAP = 8;
    private static final int FIELD_GAP = 16;
    private static final int FIELD_ROW_GAP = 6;
    private static final int CAPTION_GAP = 4;
    private static final int LEGEND_ROW_GAP = 4;

    private final Clock clock;
    private final ScheduleConfigStore configStore;
    private final Executor ioExecutor;
    private final CalendarPanel calendarPanel = new CalendarPanel();
    private final JSpinner remoteWeeksSpinner = createWeeksSpinner(WorkSchedule.DEFAULT_REMOTE_WEEKS);
    private final JSpinner onSiteWeeksSpinner = createWeeksSpinner(WorkSchedule.DEFAULT_ON_SITE_WEEKS);
    private final JButton generateButton = new JButton("Generate");
    private final JButton resetButton = new JButton("Reset");
    private final JLabel selectedWeekLabel = new JLabel();
    private final JLabel monthLabel = new JLabel("", SwingConstants.CENTER);
    private final JButton previousMonthButton = new JButton();
    private final JButton nextMonthButton = new JButton();
    private final JButton todayButton = new JButton("Today");
    private final JLabel activeCycleLabel = new JLabel();
    private final JTextArea statusArea = createStatusArea();

    private CalendarMonth visibleMonth;
    /** Pending reference chosen in the calendar; it does not change the active cycle by itself. */
    private LocalDate selectedWeekStart;
    /** Cycle applied by the last successful Generate or restored at startup, or null. */
    private WorkSchedule activeSchedule;
    /** True while a file operation is running; no other one may start meanwhile. */
    private boolean busy;

    /**
     * Creates the content and starts restoring the saved cycle in the background.
     *
     * @param clock       source of the current date
     * @param configStore where the applied cycle is saved
     * @param ioExecutor  runs file operations outside the Event Dispatch Thread
     */
    MainPanel(Clock clock, ScheduleConfigStore configStore, Executor ioExecutor) {
        super(new BorderLayout());
        this.clock = Objects.requireNonNull(clock, "Clock must not be null.");
        this.configStore = Objects.requireNonNull(configStore, "Configuration store must not be null.");
        this.ioExecutor = Objects.requireNonNull(ioExecutor, "Executor must not be null.");

        JPanel headerPanel = new JPanel(new BorderLayout(0, CalendarStyle.scale(SECTION_GAP)));
        headerPanel.setBorder(new FlatEmptyBorder(SECTION_GAP, OUTER_PADDING, SECTION_GAP, OUTER_PADDING));
        headerPanel.add(createConfigurationPanel(), BorderLayout.NORTH);
        headerPanel.add(createNavigationPanel(), BorderLayout.CENTER);
        add(headerPanel, BorderLayout.NORTH);
        add(calendarPanel, BorderLayout.CENTER);
        add(createFooterPanel(), BorderLayout.SOUTH);

        calendarPanel.setWeekSelectionListener(this::onWeekSelected);
        remoteWeeksSpinner.addChangeListener(event -> showPendingHint());
        onSiteWeeksSpinner.addChangeListener(event -> showPendingHint());
        generateButton.addActionListener(event -> generate());
        resetButton.addActionListener(event -> reset());

        showMonth(currentMonth());
        updateLabels();
        runInBackground(configStore::load, this::applyLoadResult,
                failure -> showError(ScheduleConfigStore.describe(failure)));
    }

    // ---- Actions ---------------------------------------------------------------------------

    private void applyLoadResult(ConfigLoadResult result) {
        switch (result.status()) {
            case RESTORED -> {
                WorkSchedule restored = result.schedule().orElseThrow();
                resetSpinner(remoteWeeksSpinner, restored.getRemoteWeeks());
                resetSpinner(onSiteWeeksSpinner, restored.getOnSiteWeeks());
                selectedWeekStart = restored.getReferenceWeekStart();
                calendarPanel.setSelectedWeekStart(selectedWeekStart);
                activate(restored);
                showInfo("Restored the saved cycle.");
            }
            case INVALID, UNAVAILABLE -> showError(result.warning().orElseThrow());
            case CREATED, NO_CYCLE -> updateLabels();
        }
    }

    private void generate() {
        if (busy) {
            return;
        }
        Integer remoteWeeks = readWeeks(remoteWeeksSpinner, "Remote weeks");
        if (remoteWeeks == null) {
            return;
        }
        Integer onSiteWeeks = readWeeks(onSiteWeeksSpinner, "On-site weeks");
        if (onSiteWeeks == null) {
            return;
        }
        if (selectedWeekStart == null) {
            showError("Select the first on-site week in the calendar before generating.");
            return;
        }
        WorkSchedule candidate;
        try {
            candidate = new WorkSchedule(selectedWeekStart, remoteWeeks, onSiteWeeks);
        } catch (IllegalArgumentException exception) {
            showError(exception.getMessage());
            return;
        }
        runInBackground(() -> {
            configStore.save(candidate);
            return null;
        }, saved -> {
            activate(candidate);
            showInfo("Calendar generated and saved.");
        }, failure -> showError("Could not save the cycle (" + ScheduleConfigStore.describe(failure)
                + "). The previous cycle is still active."));
    }

    private void activate(WorkSchedule schedule) {
        activeSchedule = schedule;
        calendarPanel.setWorkSchedule(activeSchedule);
        updateLabels();
    }

    private void reset() {
        if (busy) {
            return;
        }
        runInBackground(() -> {
            configStore.saveWithoutCycle();
            return null;
        }, saved -> resetInMemory(), failure -> showError("Could not reset the saved configuration ("
                + ScheduleConfigStore.describe(failure) + "). The current cycle and selection were not changed."));
    }

    private void resetInMemory() {
        activeSchedule = null;
        selectedWeekStart = null;
        calendarPanel.setWorkSchedule(null);
        calendarPanel.setSelectedWeekStart(null);
        resetSpinner(remoteWeeksSpinner, WorkSchedule.DEFAULT_REMOTE_WEEKS);
        resetSpinner(onSiteWeeksSpinner, WorkSchedule.DEFAULT_ON_SITE_WEEKS);
        showMonth(currentMonth());
        updateLabels();
        showInfo(" ");
    }

    private void onWeekSelected(LocalDate weekStart) {
        selectedWeekStart = weekStart;
        updateLabels();
        showPendingHint();
    }

    private void showMonth(CalendarMonth month) {
        visibleMonth = month;
        monthLabel.setText(month.getDisplayName());
        calendarPanel.showMonth(month, LocalDate.now(clock));
    }

    private CalendarMonth currentMonth() {
        return new CalendarMonth(YearMonth.now(clock));
    }

    /**
     * Runs a file operation on the I/O executor and handles its outcome on the Event Dispatch
     * Thread. Unexpected (non-I/O) failures are programming errors and are rethrown.
     */
    private <T> void runInBackground(Callable<T> operation, Consumer<T> onSuccess, Consumer<IOException> onFailure) {
        setBusy(true);
        SwingWorker<T, Void> worker = new SwingWorker<>() {
            @Override
            protected T doInBackground() throws Exception {
                return operation.call();
            }

            @Override
            protected void done() {
                setBusy(false);
                T result;
                try {
                    result = get();
                } catch (InterruptedException exception) {
                    Thread.currentThread().interrupt();
                    return;
                } catch (ExecutionException exception) {
                    if (exception.getCause() instanceof IOException ioException) {
                        onFailure.accept(ioException);
                        return;
                    }
                    throw new IllegalStateException("Unexpected failure in a configuration operation.",
                            exception.getCause());
                }
                onSuccess.accept(result);
            }
        };
        ioExecutor.execute(worker);
    }

    private void setBusy(boolean busy) {
        this.busy = busy;
        updateLabels();
    }

    // ---- Validation ------------------------------------------------------------------------

    /**
     * Reads and confirms the text being edited in a spinner. Swing number formatters accept
     * input such as {@code 2.5} or {@code 2abc} and silently truncate it, so the text is checked
     * strictly here before it becomes the spinner value.
     *
     * @return the number of weeks, or null after showing an error
     */
    private Integer readWeeks(JSpinner spinner, String fieldName) {
        String text = textField(spinner).getText().strip();
        if (WHOLE_NUMBER.matcher(text).matches()) {
            int weeks = Integer.parseInt(text);
            if (weeks >= WorkSchedule.MIN_WEEKS && weeks <= WorkSchedule.MAX_WEEKS) {
                spinner.setValue(weeks);
                return weeks;
            }
        }
        showError(fieldName + " must be a whole number between " + WorkSchedule.MIN_WEEKS
                + " and " + WorkSchedule.MAX_WEEKS + ".");
        textField(spinner).requestFocusInWindow();
        return null;
    }

    private static void resetSpinner(JSpinner spinner, int value) {
        spinner.setValue(value);
        // Setting the model value does not replace invalid text still being edited.
        textField(spinner).setValue(value);
    }

    // ---- Labels and messages ---------------------------------------------------------------

    private void updateLabels() {
        if (selectedWeekStart == null) {
            selectedWeekLabel.setText(NO_SELECTED_WEEK_TEXT);
            selectedWeekLabel.setForeground(CalendarStyle.color(CalendarStyle.SECONDARY_TEXT));
        } else {
            selectedWeekLabel.setText(WeekRangeFormat.format(selectedWeekStart));
            selectedWeekLabel.setForeground(UIManager.getColor("Label.foreground"));
        }

        if (activeSchedule == null) {
            activeCycleLabel.setText(NO_ACTIVE_CYCLE_TEXT);
            activeCycleLabel.setIcon(new IndicatorIcon(CalendarStyle.color(CalendarStyle.NO_CYCLE_INDICATOR)));
        } else {
            activeCycleLabel.setText("Active: " + activeSchedule.getRemoteWeeks() + " remote + "
                    + activeSchedule.getOnSiteWeeks() + " on-site");
            activeCycleLabel.setIcon(new IndicatorIcon(CalendarStyle.color(CalendarStyle.ACTIVE_CYCLE_INDICATOR)));
        }
        // The short summary is completed by a full sentence, with the first on-site week, for
        // the tooltip and screen readers.
        String activeCycleDescription = activeCycleDescription();
        activeCycleLabel.setToolTipText(activeCycleDescription);
        activeCycleLabel.getAccessibleContext().setAccessibleDescription(activeCycleDescription);

        generateButton.setEnabled(selectedWeekStart != null && !busy);
        generateButton.setToolTipText(selectedWeekStart == null ? GENERATE_DISABLED_TOOLTIP : GENERATE_TOOLTIP);
        resetButton.setEnabled(!busy);
    }

    private String activeCycleDescription() {
        return "Active cycle: " + (activeSchedule == null ? "None" : describe(activeSchedule));
    }

    private void showPendingHint() {
        if (selectedWeekStart == null) {
            return;
        }
        boolean pendingDiffers = activeSchedule == null
                || !selectedWeekStart.equals(activeSchedule.getReferenceWeekStart())
                || !Objects.equals(remoteWeeksSpinner.getValue(), activeSchedule.getRemoteWeeks())
                || !Objects.equals(onSiteWeeksSpinner.getValue(), activeSchedule.getOnSiteWeeks());
        if (pendingDiffers) {
            showInfo("Press Generate to apply the cycle.");
        }
    }

    private void showInfo(String message) {
        showStatus(message, CalendarStyle.color(CalendarStyle.STATUS_INFO_TEXT));
    }

    private void showError(String message) {
        showStatus(message, CalendarStyle.color(CalendarStyle.STATUS_ERROR_TEXT));
    }

    private void showStatus(String message, Color color) {
        statusArea.setForeground(color);
        statusArea.setText(message);
        statusArea.revalidate();
    }

    static String describe(WorkSchedule schedule) {
        return countOf(schedule.getRemoteWeeks(), "remote week") + " + "
                + countOf(schedule.getOnSiteWeeks(), "on-site week")
                + ", starting with the week of " + WeekRangeFormat.format(schedule.getReferenceWeekStart());
    }

    private static String countOf(int count, String unit) {
        return count + " " + unit + (count == 1 ? "" : "s");
    }

    // ---- Construction: cycle settings ------------------------------------------------------

    /**
     * Builds the cycle settings section: the pending controls on the left, the active cycle with
     * Reset and Generate on the right, and the status line below. The controls wrap onto more rows
     * when the window is narrow, and the buttons stay aligned with the last row.
     *
     * <p>A separate title row would leave the calendar too little height at the minimum window
     * size, so the active cycle sits where the captions are, above the actions it results from.
     */
    private JPanel createConfigurationPanel() {
        JLabel remoteWeeksCaption = fieldCaption("Remote weeks");
        remoteWeeksCaption.setLabelFor(remoteWeeksSpinner);
        remoteWeeksCaption.setDisplayedMnemonic(KeyEvent.VK_R);
        remoteWeeksSpinner.setToolTipText("Number of consecutive remote weeks (1 to 52)");
        textField(remoteWeeksSpinner).getAccessibleContext().setAccessibleName("Remote weeks");

        JLabel onSiteWeeksCaption = fieldCaption("On-site weeks");
        onSiteWeeksCaption.setLabelFor(onSiteWeeksSpinner);
        onSiteWeeksCaption.setDisplayedMnemonic(KeyEvent.VK_O);
        onSiteWeeksSpinner.setToolTipText("Number of consecutive on-site weeks (1 to 52)");
        textField(onSiteWeeksSpinner).getAccessibleContext().setAccessibleName("On-site weeks");

        JComponent selectedWeekField = createSelectedWeekField();
        JLabel selectedWeekCaption = fieldCaption("First on-site week");
        selectedWeekCaption.setLabelFor(selectedWeekLabel);

        // FlowLayout puts its vertical gap above the first row and below the last one too; the
        // negative insets cancel those, so the gap only separates rows when the fields wrap.
        JPanel fieldsPanel = new JPanel(new WrapLayout(FlowLayout.LEADING, 0, CalendarStyle.scale(FIELD_ROW_GAP)));
        fieldsPanel.setOpaque(false);
        fieldsPanel.setBorder(new FlatEmptyBorder(-FIELD_ROW_GAP, 0, -FIELD_ROW_GAP, 0));
        fieldsPanel.add(labeledField(remoteWeeksCaption, remoteWeeksSpinner));
        fieldsPanel.add(labeledField(onSiteWeeksCaption, onSiteWeeksSpinner));
        fieldsPanel.add(labeledField(selectedWeekCaption, selectedWeekField));

        JPanel controlsPanel = new JPanel(new BorderLayout(CalendarStyle.scale(FIELD_GAP), 0));
        controlsPanel.setOpaque(false);
        controlsPanel.add(fieldsPanel, BorderLayout.CENTER);
        controlsPanel.add(createActionButtons(), BorderLayout.EAST);

        JPanel section = createSection(CalendarStyle.STYLE_SECTION);
        section.setLayout(new BorderLayout(0, CalendarStyle.scale(4)));
        section.add(controlsPanel, BorderLayout.CENTER);
        section.add(statusArea, BorderLayout.SOUTH);
        return section;
    }

    /**
     * Read-only box showing the pending selected week, the first on-site week of the cycle to
     * generate. It is a filled label, without a caret or focus, so it does not look editable.
     * Its width fits the widest range, so it does not change when another week is selected, and
     * it is as tall as the spinners next to it.
     */
    private JComponent createSelectedWeekField() {
        JPanel field = new JPanel(new BorderLayout());
        field.putClientProperty(FlatClientProperties.STYLE_CLASS, CalendarStyle.STYLE_READ_ONLY_FIELD);
        field.setFocusable(false);
        field.add(selectedWeekLabel, BorderLayout.CENTER);
        field.setToolTipText(SELECTED_WEEK_TOOLTIP);
        selectedWeekLabel.setToolTipText(SELECTED_WEEK_TOOLTIP);
        field.getAccessibleContext().setAccessibleName("Selected week, the first on-site week");

        // Measure a year of ranges, including one across two years, to find the widest.
        FontMetrics valueMetrics = selectedWeekLabel.getFontMetrics(selectedWeekLabel.getFont());
        int valueWidth = valueMetrics.stringWidth(NO_SELECTED_WEEK_TEXT);
        for (LocalDate weekStart = LocalDate.of(2025, 12, 28); weekStart.getYear() < 2027; weekStart = weekStart.plusWeeks(1)) {
            valueWidth = Math.max(valueWidth, valueMetrics.stringWidth(WeekRangeFormat.format(weekStart)));
        }
        int width = valueWidth + field.getInsets().left + field.getInsets().right + CalendarStyle.scale(8);

        // FlatLaf reserves room for the focus ring around spinners and buttons. The field has no
        // focus ring, so it leaves the same room empty around itself to line up with them.
        int focusWidth = UIScale.scale(UIManager.getInt("Component.focusWidth"));
        int height = remoteWeeksSpinner.getPreferredSize().height - 2 * focusWidth;
        field.setPreferredSize(new Dimension(width, height));
        JPanel aligned = new JPanel(new BorderLayout());
        aligned.setOpaque(false);
        aligned.setBorder(BorderFactory.createEmptyBorder(focusWidth, focusWidth, focusWidth, focusWidth));
        aligned.add(field, BorderLayout.CENTER);
        return aligned;
    }

    /**
     * The active cycle above Reset and Generate, bottom-aligned with the last row of fields.
     * Generate is the primary action.
     */
    private JPanel createActionButtons() {
        activeCycleLabel.putClientProperty(FlatClientProperties.STYLE_CLASS, CalendarStyle.STYLE_ACTIVE_CYCLE);
        // FlatLaf scales the gap between icon and text itself.
        activeCycleLabel.setIconTextGap(6);
        activeCycleLabel.setHorizontalAlignment(SwingConstants.TRAILING);

        generateButton.setMnemonic(KeyEvent.VK_G);
        // The primary style comes from the theme; FlatLaf keeps its own disabled look.
        generateButton.putClientProperty(FlatClientProperties.STYLE_CLASS, CalendarStyle.STYLE_PRIMARY_BUTTON);
        resetButton.setToolTipText("Remove the active cycle and restore the initial settings");
        resetButton.putClientProperty(FlatClientProperties.STYLE_CLASS, CalendarStyle.STYLE_SECONDARY_BUTTON);

        JPanel buttons = new JPanel();
        buttons.setOpaque(false);
        buttons.setLayout(new BoxLayout(buttons, BoxLayout.X_AXIS));
        buttons.add(resetButton);
        buttons.add(Box.createHorizontalStrut(CalendarStyle.scale(8)));
        buttons.add(generateButton);

        // Laid out like a field: the active cycle takes the place of a caption.
        JPanel column = new JPanel(new BorderLayout(0, CalendarStyle.scale(CAPTION_GAP)));
        column.setOpaque(false);
        column.add(activeCycleLabel, BorderLayout.NORTH);
        column.add(buttons, BorderLayout.CENTER);

        // Keeps the column at the bottom of the fields, next to their last row.
        JPanel aligned = new JPanel(new BorderLayout());
        aligned.setOpaque(false);
        aligned.add(column, BorderLayout.SOUTH);
        return aligned;
    }

    // ---- Construction: month toolbar -------------------------------------------------------

    /**
     * Builds the month toolbar: the month between its arrows in the center and Today on the
     * right. An empty side as wide as Today balances it, so the month stays centered.
     */
    private JPanel createNavigationPanel() {
        Color arrowColor = UIManager.getColor("Button.foreground");
        previousMonthButton.setIcon(new ChevronIcon(Direction.LEFT, arrowColor));
        nextMonthButton.setIcon(new ChevronIcon(Direction.RIGHT, arrowColor));
        previousMonthButton.setToolTipText("Previous month");
        previousMonthButton.getAccessibleContext().setAccessibleName("Previous month");
        previousMonthButton.addActionListener(event -> showMonth(visibleMonth.previous()));

        nextMonthButton.setToolTipText("Next month");
        nextMonthButton.getAccessibleContext().setAccessibleName("Next month");
        nextMonthButton.addActionListener(event -> showMonth(visibleMonth.next()));

        todayButton.setToolTipText("Go to the current month");
        todayButton.addActionListener(event -> showMonth(currentMonth()));
        todayButton.putClientProperty(FlatClientProperties.STYLE_CLASS, CalendarStyle.STYLE_SECONDARY_BUTTON);

        for (JButton arrow : new JButton[] {previousMonthButton, nextMonthButton}) {
            arrow.putClientProperty(FlatClientProperties.STYLE_CLASS, CalendarStyle.STYLE_MONTH_ARROW);
        }

        monthLabel.putClientProperty(FlatClientProperties.STYLE_CLASS, CalendarStyle.STYLE_MONTH_TITLE);
        // As wide as the longest month name, so the arrows do not move between months.
        FontMetrics monthMetrics = monthLabel.getFontMetrics(monthLabel.getFont());
        int monthWidth = 0;
        for (Month month : Month.values()) {
            monthWidth = Math.max(monthWidth,
                    monthMetrics.stringWidth(new CalendarMonth(YearMonth.of(2026, month)).getDisplayName()));
        }
        monthLabel.setPreferredSize(new Dimension(monthWidth + CalendarStyle.scale(24), monthMetrics.getHeight()));

        JPanel monthSwitcher = new JPanel(new FlowLayout(FlowLayout.CENTER, CalendarStyle.scale(4), 0));
        monthSwitcher.setOpaque(false);
        monthSwitcher.add(previousMonthButton);
        monthSwitcher.add(monthLabel);
        monthSwitcher.add(nextMonthButton);

        JPanel leading = new JPanel(new BorderLayout());
        leading.setOpaque(false);
        JPanel trailing = new JPanel(new BorderLayout());
        trailing.setOpaque(false);
        trailing.add(todayButton, BorderLayout.EAST);
        int sideWidth = Math.max(leading.getPreferredSize().width, trailing.getPreferredSize().width);
        for (JPanel side : new JPanel[] {leading, trailing}) {
            Dimension size = new Dimension(sideWidth, side.getPreferredSize().height);
            side.setPreferredSize(size);
            side.setMinimumSize(size);
        }

        JPanel toolbar = createSection(CalendarStyle.STYLE_TOOLBAR_SECTION);
        toolbar.setLayout(new GridBagLayout());
        GridBagConstraints constraints = new GridBagConstraints();
        constraints.gridy = 0;
        constraints.weightx = 1;
        constraints.anchor = GridBagConstraints.LINE_START;
        toolbar.add(leading, constraints);
        constraints.weightx = 0;
        constraints.anchor = GridBagConstraints.CENTER;
        toolbar.add(monthSwitcher, constraints);
        constraints.weightx = 1;
        constraints.anchor = GridBagConstraints.LINE_END;
        toolbar.add(trailing, constraints);
        return toolbar;
    }

    // ---- Construction: legend --------------------------------------------------------------

    private JPanel createFooterPanel() {
        Color cellBorder = CalendarStyle.color(CalendarStyle.CELL_BORDER);
        Color workingDay = CalendarStyle.color(CalendarStyle.WORKING_DAY_BACKGROUND);
        // As in the settings, the negative insets keep the row gap only between wrapped rows.
        JPanel legendRow = new JPanel(new WrapLayout(FlowLayout.LEADING, 0, CalendarStyle.scale(LEGEND_ROW_GAP)));
        legendRow.setBorder(new FlatEmptyBorder(-LEGEND_ROW_GAP, 0, -LEGEND_ROW_GAP, 0));
        legendRow.add(legendEntry(DayCell.modeName(WorkMode.REMOTE),
                DayCell.modeBackground(WorkMode.REMOTE), cellBorder, 1f));
        legendRow.add(legendEntry(DayCell.modeName(WorkMode.ON_SITE),
                DayCell.modeBackground(WorkMode.ON_SITE), cellBorder, 1f));
        legendRow.add(legendEntry("Non-working days",
                CalendarStyle.color(CalendarStyle.NON_WORKING_DAY_BACKGROUND), cellBorder, 1f));
        legendRow.add(legendEntry("Today", workingDay, CalendarStyle.color(CalendarStyle.TODAY_OUTLINE), 2f));
        legendRow.add(legendEntry("Selected week",
                workingDay, CalendarStyle.color(CalendarStyle.WEEK_SELECTION_OUTLINE), 2.5f));

        JPanel footerPanel = new JPanel(new BorderLayout());
        footerPanel.setBorder(new FlatEmptyBorder(2, OUTER_PADDING + 2, 8, OUTER_PADDING));
        footerPanel.add(legendRow, BorderLayout.CENTER);
        return footerPanel;
    }

    // ---- Construction: shared helpers ------------------------------------------------------

    private static JSpinner createWeeksSpinner(int initialValue) {
        JSpinner spinner = new JSpinner(
                new SpinnerNumberModel(initialValue, WorkSchedule.MIN_WEEKS, WorkSchedule.MAX_WEEKS, 1));
        spinner.putClientProperty(FlatClientProperties.STYLE_CLASS, CalendarStyle.STYLE_CYCLE_WEEKS);
        JFormattedTextField field = textField(spinner);
        field.setColumns(3);
        field.setHorizontalAlignment(SwingConstants.LEADING);
        return spinner;
    }

    private static JFormattedTextField textField(JSpinner spinner) {
        return ((JSpinner.DefaultEditor) spinner.getEditor()).getTextField();
    }

    /** A panel styled by the theme as a section: white, with a subtle rounded outline. */
    private static JPanel createSection(String styleClass) {
        JPanel section = new JPanel();
        section.putClientProperty(FlatClientProperties.STYLE_CLASS, styleClass);
        return section;
    }

    private static JLabel fieldCaption(String text) {
        JLabel caption = new JLabel(text);
        caption.putClientProperty(FlatClientProperties.STYLE_CLASS, CalendarStyle.STYLE_FIELD_CAPTION);
        return caption;
    }

    /** A caption above its control, with room on the right for the next field. */
    private static JPanel labeledField(JLabel caption, JComponent control) {
        JPanel field = new JPanel(new BorderLayout(0, CalendarStyle.scale(CAPTION_GAP)));
        field.setOpaque(false);
        field.setBorder(new FlatEmptyBorder(0, 0, 0, FIELD_GAP));
        field.add(caption, BorderLayout.NORTH);
        field.add(control, BorderLayout.CENTER);
        return field;
    }

    private static JTextArea createStatusArea() {
        JTextArea area = new JTextArea(" ");
        area.setEditable(false);
        area.setFocusable(false);
        area.setOpaque(false);
        area.setLineWrap(true);
        area.setWrapStyleWord(true);
        area.setFont(UIManager.getFont("Label.font"));
        area.setBorder(BorderFactory.createEmptyBorder());
        area.getAccessibleContext().setAccessibleName("Status");
        return area;
    }

    private static JLabel legendEntry(String text, Color fill, Color outline, float outlineWidth) {
        JLabel entry = new JLabel(text, new SwatchIcon(fill, outline, outlineWidth), SwingConstants.LEADING);
        entry.putClientProperty(FlatClientProperties.STYLE_CLASS, CalendarStyle.STYLE_LEGEND);
        entry.setIconTextGap(8);
        entry.setBorder(new FlatEmptyBorder(0, 0, 0, 24));
        return entry;
    }

    // ---- Accessors for tests ---------------------------------------------------------------

    CalendarPanel getCalendarPanel() {
        return calendarPanel;
    }

    JSpinner getRemoteWeeksSpinner() {
        return remoteWeeksSpinner;
    }

    JSpinner getOnSiteWeeksSpinner() {
        return onSiteWeeksSpinner;
    }

    JButton getGenerateButton() {
        return generateButton;
    }

    JButton getResetButton() {
        return resetButton;
    }

    JButton getPreviousMonthButton() {
        return previousMonthButton;
    }

    JButton getNextMonthButton() {
        return nextMonthButton;
    }

    JButton getTodayButton() {
        return todayButton;
    }

    CalendarMonth getVisibleMonth() {
        return visibleMonth;
    }

    LocalDate getSelectedWeekStart() {
        return selectedWeekStart;
    }

    WorkSchedule getActiveSchedule() {
        return activeSchedule;
    }

    boolean isBusy() {
        return busy;
    }

    String getMonthText() {
        return monthLabel.getText();
    }

    /** Text of the selected week field: a week range or {@value #NO_SELECTED_WEEK_TEXT}. */
    String getSelectedWeekText() {
        return selectedWeekLabel.getText();
    }

    /** Full sentence about the active cycle, given as the tooltip and accessible description. */
    String getActiveCycleText() {
        return activeCycleDescription();
    }

    /** Short visible summary of the active cycle, such as {@code Active: 3 remote + 1 on-site}. */
    String getActiveCycleSummaryText() {
        return activeCycleLabel.getText();
    }

    String getStatusText() {
        return statusArea.getText();
    }

    Color getStatusColor() {
        return statusArea.getForeground();
    }
}
