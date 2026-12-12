package com.github.lrsegura.hybridworkcalendar.ui;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.awt.RenderingHints;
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
import javax.swing.Icon;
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
import javax.swing.border.Border;

import com.github.lrsegura.hybridworkcalendar.config.ConfigLoadResult;
import com.github.lrsegura.hybridworkcalendar.config.ScheduleConfigStore;
import com.github.lrsegura.hybridworkcalendar.domain.CalendarMonth;
import com.github.lrsegura.hybridworkcalendar.domain.WorkMode;
import com.github.lrsegura.hybridworkcalendar.domain.WorkSchedule;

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

    /** Space between the window sides and the sections; it lines them up with the calendar cells. */
    private static final int OUTER_PADDING = 11;
    private static final int SECTION_GAP = 8;
    // Sized so that the cycle settings fit on one row at the minimum window width, leaving the
    // calendar enough height to show both the day number and the work mode in every cell.
    private static final int FIELD_HEIGHT = 28;
    private static final int FIELD_GAP = 16;
    private static final int FIELD_ROW_GAP = 6;
    private static final int MINIMUM_BUTTON_WIDTH = 88;
    private static final int MINIMUM_SPINNER_WIDTH = 80;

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
    private final JButton previousMonthButton = new JButton("‹");
    private final JButton nextMonthButton = new JButton("›");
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

        JPanel headerPanel = new JPanel(new BorderLayout(0, SECTION_GAP));
        headerPanel.setBorder(BorderFactory.createEmptyBorder(SECTION_GAP, OUTER_PADDING, SECTION_GAP, OUTER_PADDING));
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
            selectedWeekLabel.setForeground(CalendarStyle.SECONDARY_TEXT);
        } else {
            selectedWeekLabel.setText(WeekRangeFormat.format(selectedWeekStart));
            selectedWeekLabel.setForeground(CalendarStyle.VALUE_TEXT);
        }

        if (activeSchedule == null) {
            activeCycleLabel.setText(NO_ACTIVE_CYCLE_TEXT);
            activeCycleLabel.setIcon(new IndicatorIcon(CalendarStyle.NO_CYCLE_INDICATOR));
        } else {
            activeCycleLabel.setText("Active: " + activeSchedule.getRemoteWeeks() + " remote + "
                    + activeSchedule.getOnSiteWeeks() + " on-site");
            activeCycleLabel.setIcon(new IndicatorIcon(CalendarStyle.ACTIVE_CYCLE_INDICATOR));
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
        showStatus(message, CalendarStyle.STATUS_INFO_TEXT);
    }

    private void showError(String message) {
        showStatus(message, CalendarStyle.STATUS_ERROR_TEXT);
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
        JLabel remoteWeeksCaption = fieldCaption("REMOTE WEEKS");
        remoteWeeksCaption.setLabelFor(remoteWeeksSpinner);
        remoteWeeksCaption.setDisplayedMnemonic(KeyEvent.VK_R);
        remoteWeeksSpinner.setToolTipText("Number of consecutive remote weeks (1 to 52)");
        textField(remoteWeeksSpinner).getAccessibleContext().setAccessibleName("Remote weeks");

        JLabel onSiteWeeksCaption = fieldCaption("ON-SITE WEEKS");
        onSiteWeeksCaption.setLabelFor(onSiteWeeksSpinner);
        onSiteWeeksCaption.setDisplayedMnemonic(KeyEvent.VK_O);
        onSiteWeeksSpinner.setToolTipText("Number of consecutive on-site weeks (1 to 52)");
        textField(onSiteWeeksSpinner).getAccessibleContext().setAccessibleName("On-site weeks");

        JComponent selectedWeekField = createSelectedWeekField();
        JLabel selectedWeekCaption = fieldCaption("FIRST ON-SITE WEEK");
        selectedWeekCaption.setLabelFor(selectedWeekField);

        // FlowLayout puts its vertical gap above the first row and below the last one too; the
        // negative insets cancel those, so the gap only separates rows when the fields wrap.
        JPanel fieldsPanel = new JPanel(new WrapLayout(FlowLayout.LEADING, 0, FIELD_ROW_GAP));
        fieldsPanel.setOpaque(false);
        fieldsPanel.setBorder(BorderFactory.createEmptyBorder(-FIELD_ROW_GAP, 0, -FIELD_ROW_GAP, 0));
        fieldsPanel.add(labeledField(remoteWeeksCaption, remoteWeeksSpinner));
        fieldsPanel.add(labeledField(onSiteWeeksCaption, onSiteWeeksSpinner));
        fieldsPanel.add(labeledField(selectedWeekCaption, selectedWeekField));

        JPanel controlsPanel = new JPanel(new BorderLayout(FIELD_GAP, 0));
        controlsPanel.setOpaque(false);
        controlsPanel.add(fieldsPanel, BorderLayout.CENTER);
        controlsPanel.add(createActionButtons(), BorderLayout.EAST);

        JPanel section = createSection(BorderFactory.createEmptyBorder(8, 16, 6, 16));
        section.setLayout(new BorderLayout(0, 6));
        section.add(controlsPanel, BorderLayout.CENTER);
        section.add(statusArea, BorderLayout.SOUTH);
        return section;
    }

    /**
     * Read-only box showing the pending selected week, the first on-site week of the cycle to
     * generate. Its width fits the widest range, so it does not change when another week is
     * selected.
     */
    private JComponent createSelectedWeekField() {
        selectedWeekLabel.setFont(selectedWeekLabel.getFont().deriveFont(Font.BOLD, CalendarStyle.FIELD_VALUE_FONT_SIZE));

        JPanel field = new JPanel(new BorderLayout());
        field.setBackground(CalendarStyle.FIELD_BACKGROUND);
        field.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(CalendarStyle.FIELD_BORDER, 1, true),
                BorderFactory.createEmptyBorder(0, 10, 0, 10)));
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
        int width = valueWidth + field.getInsets().left + field.getInsets().right + 8;
        field.setPreferredSize(new Dimension(width, FIELD_HEIGHT));
        return field;
    }

    /**
     * The active cycle above Reset and Generate, bottom-aligned with the last row of fields.
     * Generate is the primary action.
     */
    private JPanel createActionButtons() {
        activeCycleLabel.setFont(activeCycleLabel.getFont().deriveFont(Font.BOLD, CalendarStyle.FIELD_CAPTION_FONT_SIZE));
        activeCycleLabel.setForeground(CalendarStyle.VALUE_TEXT);
        activeCycleLabel.setIconTextGap(6);
        activeCycleLabel.setHorizontalAlignment(SwingConstants.TRAILING);

        generateButton.setMnemonic(KeyEvent.VK_G);
        resetButton.setToolTipText("Remove the active cycle and restore the initial settings");
        sizeControl(resetButton, MINIMUM_BUTTON_WIDTH);
        sizeControl(generateButton, MINIMUM_BUTTON_WIDTH + 16);
        stylePrimaryButton(generateButton);

        JPanel buttons = new JPanel();
        buttons.setOpaque(false);
        buttons.setLayout(new BoxLayout(buttons, BoxLayout.X_AXIS));
        buttons.add(resetButton);
        buttons.add(Box.createHorizontalStrut(8));
        buttons.add(generateButton);

        // Laid out like a field: the active cycle takes the place of a caption.
        JPanel column = new JPanel(new BorderLayout(0, 3));
        column.setOpaque(false);
        column.add(activeCycleLabel, BorderLayout.NORTH);
        column.add(buttons, BorderLayout.CENTER);

        // Keeps the column at the bottom of the fields, next to their last row.
        JPanel aligned = new JPanel(new BorderLayout());
        aligned.setOpaque(false);
        aligned.add(column, BorderLayout.SOUTH);
        return aligned;
    }

    /**
     * Gives the primary action a solid color while it is enabled. When disabled it returns to the
     * look-and-feel colors, so that its disabled state stays recognizable.
     */
    private static void stylePrimaryButton(JButton button) {
        button.addPropertyChangeListener("enabled", event -> applyPrimaryColors(button));
        applyPrimaryColors(button);
    }

    private static void applyPrimaryColors(JButton button) {
        if (button.isEnabled()) {
            button.setBackground(CalendarStyle.PRIMARY_BUTTON_BACKGROUND);
            button.setForeground(CalendarStyle.PRIMARY_BUTTON_TEXT);
        } else {
            button.setBackground(UIManager.getColor("Button.background"));
            button.setForeground(UIManager.getColor("Button.foreground"));
        }
    }

    // ---- Construction: month toolbar -------------------------------------------------------

    /**
     * Builds the month toolbar: a title on the left, the month between its arrows in the center,
     * and Today on the right. Both sides get the same width so the month stays centered.
     */
    private JPanel createNavigationPanel() {
        previousMonthButton.setToolTipText("Previous month");
        previousMonthButton.getAccessibleContext().setAccessibleName("Previous month");
        previousMonthButton.addActionListener(event -> showMonth(visibleMonth.previous()));

        nextMonthButton.setToolTipText("Next month");
        nextMonthButton.getAccessibleContext().setAccessibleName("Next month");
        nextMonthButton.addActionListener(event -> showMonth(visibleMonth.next()));

        todayButton.setToolTipText("Go to the current month");
        todayButton.addActionListener(event -> showMonth(currentMonth()));

        for (JButton arrow : new JButton[] {previousMonthButton, nextMonthButton}) {
            arrow.setFont(arrow.getFont().deriveFont(Font.PLAIN, CalendarStyle.NAVIGATION_ARROW_FONT_SIZE));
            arrow.setMargin(new Insets(0, 4, 0, 4));
            sizeControl(arrow, 44);
        }
        sizeControl(todayButton, 80);

        monthLabel.setFont(monthLabel.getFont().deriveFont(Font.BOLD, CalendarStyle.MONTH_FONT_SIZE));
        monthLabel.setForeground(CalendarStyle.SECTION_TITLE_TEXT);
        // As wide as the longest month name, so the arrows do not move between months.
        FontMetrics monthMetrics = monthLabel.getFontMetrics(monthLabel.getFont());
        int monthWidth = 0;
        for (Month month : Month.values()) {
            monthWidth = Math.max(monthWidth,
                    monthMetrics.stringWidth(new CalendarMonth(YearMonth.of(2026, month)).getDisplayName()));
        }
        monthLabel.setPreferredSize(new Dimension(monthWidth + 16, FIELD_HEIGHT));

        JPanel monthSwitcher = new JPanel(new FlowLayout(FlowLayout.CENTER, 8, 0));
        monthSwitcher.setOpaque(false);
        monthSwitcher.add(previousMonthButton);
        monthSwitcher.add(monthLabel);
        monthSwitcher.add(nextMonthButton);

        JLabel title = sectionTitle("Calendar");
        JPanel leading = new JPanel(new BorderLayout());
        leading.setOpaque(false);
        leading.add(title, BorderLayout.WEST);
        JPanel trailing = new JPanel(new BorderLayout());
        trailing.setOpaque(false);
        trailing.add(todayButton, BorderLayout.EAST);
        int sideWidth = Math.max(leading.getPreferredSize().width, trailing.getPreferredSize().width);
        for (JPanel side : new JPanel[] {leading, trailing}) {
            Dimension size = new Dimension(sideWidth, side.getPreferredSize().height);
            side.setPreferredSize(size);
            side.setMinimumSize(size);
        }

        JPanel toolbar = createSection(BorderFactory.createEmptyBorder(4, 16, 4, 16));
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
        JPanel legendRow = new JPanel(new WrapLayout(FlowLayout.LEADING, 0, 2));
        legendRow.add(legendEntry(DayCell.modeName(WorkMode.REMOTE),
                DayCell.modeBackground(WorkMode.REMOTE), CalendarStyle.CELL_BORDER, 1));
        legendRow.add(legendEntry(DayCell.modeName(WorkMode.ON_SITE),
                DayCell.modeBackground(WorkMode.ON_SITE), CalendarStyle.CELL_BORDER, 1));
        legendRow.add(legendEntry("Non-working days",
                CalendarStyle.NON_WORKING_DAY_BACKGROUND, CalendarStyle.CELL_BORDER, 1));
        legendRow.add(legendEntry("Today", CalendarStyle.WORKING_DAY_BACKGROUND, CalendarStyle.TODAY_BORDER, 2));
        legendRow.add(legendEntry("Selected week",
                CalendarStyle.WORKING_DAY_BACKGROUND, CalendarStyle.ROW_SELECTION_BORDER, 3));

        JPanel footerPanel = new JPanel(new BorderLayout());
        footerPanel.setBorder(BorderFactory.createEmptyBorder(0, OUTER_PADDING, 6, OUTER_PADDING));
        footerPanel.add(legendRow, BorderLayout.CENTER);
        return footerPanel;
    }

    // ---- Construction: shared helpers ------------------------------------------------------

    private static JSpinner createWeeksSpinner(int initialValue) {
        JSpinner spinner = new JSpinner(
                new SpinnerNumberModel(initialValue, WorkSchedule.MIN_WEEKS, WorkSchedule.MAX_WEEKS, 1));
        JFormattedTextField field = textField(spinner);
        field.setColumns(3);
        field.setFont(field.getFont().deriveFont(Font.BOLD, CalendarStyle.FIELD_VALUE_FONT_SIZE));
        field.setHorizontalAlignment(SwingConstants.LEADING);
        sizeControl(spinner, MINIMUM_SPINNER_WIDTH);
        return spinner;
    }

    private static JFormattedTextField textField(JSpinner spinner) {
        return ((JSpinner.DefaultEditor) spinner.getEditor()).getTextField();
    }

    /** Gives a control the common field height and at least the given width. */
    private static void sizeControl(JComponent control, int minimumWidth) {
        Dimension preferred = control.getPreferredSize();
        Dimension size = new Dimension(Math.max(preferred.width, minimumWidth), FIELD_HEIGHT);
        control.setPreferredSize(size);
        control.setMinimumSize(size);
        control.setMaximumSize(size);
    }

    /** A white section with a light rounded outline. */
    private static JPanel createSection(Border padding) {
        JPanel section = new JPanel();
        section.setBackground(CalendarStyle.SECTION_BACKGROUND);
        section.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(CalendarStyle.SECTION_BORDER, 1, true), padding));
        return section;
    }

    private static JLabel sectionTitle(String text) {
        JLabel title = new JLabel(text);
        title.setFont(title.getFont().deriveFont(Font.BOLD, CalendarStyle.SECTION_TITLE_FONT_SIZE));
        title.setForeground(CalendarStyle.SECTION_TITLE_TEXT);
        return title;
    }

    private static JLabel fieldCaption(String text) {
        JLabel caption = new JLabel(text);
        caption.setFont(caption.getFont().deriveFont(Font.BOLD, CalendarStyle.FIELD_CAPTION_FONT_SIZE));
        caption.setForeground(CalendarStyle.FIELD_CAPTION_TEXT);
        return caption;
    }

    /** A caption above its control, with room on the right and below for the next field or row. */
    private static JPanel labeledField(JLabel caption, JComponent control) {
        JPanel field = new JPanel(new BorderLayout(0, 3));
        field.setOpaque(false);
        field.setBorder(BorderFactory.createEmptyBorder(0, 0, 0, FIELD_GAP));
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

    private static JLabel legendEntry(String text, Color fill, Color outline, int outlineWidth) {
        JLabel entry = new JLabel(text, new SwatchIcon(fill, outline, outlineWidth), SwingConstants.LEADING);
        entry.setIconTextGap(6);
        entry.setBorder(BorderFactory.createEmptyBorder(0, 0, 0, 20));
        return entry;
    }

    /** Small filled circle that tells at a glance whether a cycle is active. */
    private record IndicatorIcon(Color color) implements Icon {

        private static final int SIZE = 9;

        @Override
        public void paintIcon(Component component, Graphics graphics, int x, int y) {
            Graphics2D dot = (Graphics2D) graphics.create();
            try {
                dot.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                dot.setColor(color);
                dot.fillOval(x, y, SIZE, SIZE);
            } finally {
                dot.dispose();
            }
        }

        @Override
        public int getIconWidth() {
            return SIZE;
        }

        @Override
        public int getIconHeight() {
            return SIZE;
        }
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
