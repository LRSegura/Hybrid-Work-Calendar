package com.github.lrsegura.hybridworkcalendar.ui;

import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.FontMetrics;
import java.time.LocalDate;
import java.util.EnumMap;
import java.util.Map;
import java.util.Optional;

import javax.swing.BorderFactory;
import javax.swing.BoxLayout;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.UIManager;
import javax.swing.text.DefaultCaret;

import com.formdev.flatlaf.FlatClientProperties;
import com.github.lrsegura.hybridworkcalendar.domain.VacationOutcome;
import com.github.lrsegura.hybridworkcalendar.domain.VacationRequest;
import com.github.lrsegura.hybridworkcalendar.domain.VacationResult;
import com.github.lrsegura.hybridworkcalendar.domain.VacationResult.WorkModeDays;
import com.github.lrsegura.hybridworkcalendar.i18n.LocalizedMessage;
import com.github.lrsegura.hybridworkcalendar.i18n.LocalizedValue;
import com.github.lrsegura.hybridworkcalendar.i18n.Messages;

/**
 * The dates and statistics of the simulated vacation, beside the calendar, so that they take none
 * of its height. It shows either a valid result or what is missing or wrong, never both, always
 * from the current {@link PlannerState}. The lines about on-site and remote days are left out while
 * the active schedule is not hybrid (RF-18), which makes them not applicable rather than unknown.
 * The line about company days off (RF-22) is there while any is registered.
 */
final class VacationSummaryPanel extends JPanel {

    /** The lines of a result, in the order they are shown. */
    enum Metric {
        START, END, RETURN, USED, CALENDAR_DAYS, DAYS_OFF, HOLIDAYS, COMPANY_DAYS, ON_SITE, REMOTE
    }

    private final JLabel stateLabel = new JLabel();
    private final JTextArea messageArea = createMessageArea();
    private final JPanel rowsPanel = new JPanel();
    private final JScrollPane scrollPane;
    private final Map<Metric, JLabel> captions = new EnumMap<>(Metric.class);
    private final Map<Metric, JLabel> values = new EnumMap<>(Metric.class);
    private final Map<Metric, JPanel> rows = new EnumMap<>(Metric.class);

    private Messages messages;
    private PlannerState state;
    private boolean messageIsError;

    VacationSummaryPanel(PlannerState state, Messages messages) {
        super(new BorderLayout());
        this.state = state;
        this.messages = messages;
        setBorder(CalendarStyle.padding(0, 4, 6, 11));

        stateLabel.putClientProperty(FlatClientProperties.STYLE_CLASS, CalendarStyle.STYLE_OPTIONS_HEADING);
        stateLabel.setBorder(CalendarStyle.padding(0, 0, 6, 0));
        rowsPanel.setOpaque(false);
        rowsPanel.setLayout(new BoxLayout(rowsPanel, BoxLayout.PAGE_AXIS));
        for (Metric metric : Metric.values()) {
            JLabel caption = new JLabel();
            JLabel value = new JLabel();
            captions.put(metric, caption);
            values.put(metric, value);
            JPanel row = createRow(caption, value);
            rows.put(metric, row);
            rowsPanel.add(row);
        }

        JPanel content = new JPanel(new BorderLayout());
        content.setOpaque(false);
        content.add(stateLabel, BorderLayout.NORTH);
        JPanel body = new JPanel(new BorderLayout());
        body.setOpaque(false);
        body.add(messageArea, BorderLayout.NORTH);
        body.add(rowsPanel, BorderLayout.CENTER);
        JPanel top = new JPanel(new BorderLayout());
        top.setOpaque(false);
        top.add(body, BorderLayout.NORTH);
        content.add(top, BorderLayout.CENTER);

        scrollPane = addSection(this, content);
        refreshTheme();
        applyLanguage(messages);
    }

    // ---- What a summary beside the calendar is made of -------------------------------------

    /** A text that wraps and cannot be edited. */
    static JTextArea createMessageArea() {
        JTextArea area = new JTextArea();
        area.setEditable(false);
        area.setFocusable(false);
        area.setOpaque(false);
        area.setLineWrap(true);
        area.setWrapStyleWord(true);
        area.setBorder(BorderFactory.createEmptyBorder());
        // The default caret would scroll the summary whenever the message changes.
        ((DefaultCaret) area.getCaret()).setUpdatePolicy(DefaultCaret.NEVER_UPDATE);
        return area;
    }

    /** A line with its value at the end. */
    static JPanel createRow(JLabel caption, JLabel value) {
        caption.putClientProperty(FlatClientProperties.STYLE_CLASS, CalendarStyle.STYLE_OPTIONS_HINT);
        value.putClientProperty(FlatClientProperties.STYLE_CLASS, CalendarStyle.STYLE_OPTIONS_HEADING);
        JPanel row = new JPanel(new BorderLayout(CalendarStyle.scale(8), 0));
        row.setOpaque(false);
        row.add(caption, BorderLayout.CENTER);
        row.add(value, BorderLayout.LINE_END);
        return row;
    }

    /** Fills a summary with a framed section whose content scrolls when it does not fit. */
    static JScrollPane addSection(JPanel summary, JPanel content) {
        JScrollPane scrollPane = new JScrollPane(content, JScrollPane.VERTICAL_SCROLLBAR_AS_NEEDED,
                JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
        scrollPane.setBorder(BorderFactory.createEmptyBorder());
        scrollPane.setOpaque(false);
        scrollPane.getViewport().setOpaque(false);
        JPanel section = new JPanel(new BorderLayout());
        section.putClientProperty(FlatClientProperties.STYLE_CLASS, CalendarStyle.STYLE_SECTION);
        section.add(scrollPane, BorderLayout.CENTER);
        summary.add(section, BorderLayout.CENTER);
        return scrollPane;
    }

    /** Shows the current state. */
    void refresh() {
        Optional<VacationResult> result = state.getDraftOutcome()
                .filter(VacationResult.class::isInstance).map(VacationResult.class::cast);
        stateLabel.setText(messages.text(state.getDraftRequest().isEmpty() ? "planner.state.none"
                : !state.isDraftSaved() ? "planner.state.draft"
                : result.filter(plan -> plan.isCompleted(state.getHorizon())).isPresent() ? "planner.state.completed"
                : result.filter(plan -> plan.isInProgress(state.getHorizon())).isPresent() ? "planner.state.inProgress"
                : "planner.state.saved"));
        boolean notHybrid = state.getSchedule() != null && !state.getSchedule().isHybrid();
        rows.get(Metric.ON_SITE).setVisible(!notHybrid);
        rows.get(Metric.REMOTE).setVisible(!notHybrid);
        // One line more, only for who registers these days, takes its height from the gaps.
        boolean companyDays = !state.getHolidays().getCompanyDays().isEmpty();
        rows.get(Metric.COMPANY_DAYS).setVisible(companyDays);
        int gap = companyDays ? 2 : 3;
        rows.values().forEach(row -> row.setBorder(CalendarStyle.padding(gap, 0, gap, 0)));
        rowsPanel.setVisible(result.isPresent());
        messageArea.setVisible(result.isEmpty());
        result.ifPresentOrElse(this::showResult, this::showProblem);
        revalidate();
        repaint();
    }

    private void showResult(VacationResult result) {
        messageArea.setText("");
        show(Metric.START, messages.compactDate(result.start()));
        show(Metric.END, messages.compactDate(result.end()));
        show(Metric.RETURN, messages.compactDate(result.returnToWork()));
        show(Metric.USED, Integer.toString(result.chargedDates().size()));
        show(Metric.CALENDAR_DAYS, Integer.toString(result.calendarDays()));
        show(Metric.DAYS_OFF, Integer.toString(result.continuousDaysOff()));
        show(Metric.HOLIDAYS, Integer.toString(result.weekdayHolidays()));
        show(Metric.COMPANY_DAYS, Integer.toString(result.weekdayCompanyDays()));
        // Without a cycle that covers every vacation day these are unknown, which is not zero; the
        // lines are hidden with a schedule that is not hybrid.
        String unavailable = messages.text("planner.unavailable");
        String reason = result.workModeDays().isPresent() ? null
                : messages.text(state.getSchedule() == null ? "cycle.none" : "planner.unavailable.uncovered");
        for (Metric metric : new Metric[] {Metric.ON_SITE, Metric.REMOTE}) {
            values.get(metric).setToolTipText(reason);
            values.get(metric).getAccessibleContext().setAccessibleDescription(reason);
        }
        show(Metric.ON_SITE, result.workModeDays().map(WorkModeDays::onSite).map(String::valueOf).orElse(unavailable));
        show(Metric.REMOTE, result.workModeDays().map(WorkModeDays::remote).map(String::valueOf).orElse(unavailable));
        String restDates = messages.format("planner.metric.DAYS_OFF.dates", messages.compactDate(result.restStart()),
                messages.compactDate(result.restEnd()));
        values.get(Metric.DAYS_OFF).setToolTipText(restDates);
        values.get(Metric.DAYS_OFF).getAccessibleContext().setAccessibleDescription(restDates);
    }

    private void show(Metric metric, String value) {
        values.get(metric).setText(value);
    }

    private void showProblem() {
        values.values().forEach(value -> value.setText(""));
        LocalizedMessage problem = problemOf(state);
        messageIsError = problem != null;
        messageArea.setText(messages.render(problem != null ? problem : LocalizedMessage.of("planner.guide.start")));
        applyMessageColor();
    }

    /** What is wrong with the simulation, or null if it only lacks a start or is valid. */
    static LocalizedMessage problemOf(PlannerState state) {
        if (state.getDraftDays() == null) {
            return LocalizedMessage.of("planner.invalid.days", VacationRequest.MIN_DAYS, VacationRequest.MAX_DAYS);
        }
        return state.getDraftOutcome().map(VacationSummaryPanel::problemOf).orElse(null);
    }

    /** Why a request has no result, or null if it has one. */
    static LocalizedMessage problemOf(VacationOutcome outcome) {
        return outcome instanceof VacationOutcome.Invalid invalid
                ? LocalizedMessage.of("planner.invalid." + invalid.problem().name(),
                        LocalizedValue.mediumDateInSentence(invalid.request().start()))
                : null;
    }

    void applyLanguage(Messages messages) {
        this.messages = messages;
        for (Metric metric : Metric.values()) {
            String key = "planner.metric." + metric.name();
            JLabel caption = captions.get(metric);
            caption.setText(messages.text(key));
            caption.setToolTipText(messages.text(key + ".tooltip"));
            caption.setLabelFor(values.get(metric));
        }
        refresh();
    }

    void refreshTheme() {
        messageArea.setFont(UIManager.getFont("Label.font"));
        applyMessageColor();
    }

    private void applyMessageColor() {
        messageArea.setForeground(CalendarStyle.color(
                messageIsError ? CalendarStyle.STATUS_ERROR_TEXT : CalendarStyle.STATUS_INFO_TEXT));
    }

    /**
     * A width that fits every line with a value, beside the scroll bar too, so the calendar keeps
     * its width while planning.
     */
    @Override
    public Dimension getPreferredSize() {
        Dimension size = super.getPreferredSize();
        int width = 0;
        for (Metric metric : Metric.values()) {
            JLabel value = values.get(metric);
            FontMetrics metrics = value.getFontMetrics(value.getFont());
            String widest = switch (metric) {
                case START, END, RETURN -> messages.compactDate(LocalDate.of(2026, 9, 30));
                case ON_SITE, REMOTE -> messages.text("planner.unavailable");
                default -> "9999";
            };
            width = Math.max(width, captions.get(metric).getPreferredSize().width + metrics.stringWidth(widest));
        }
        // The gap of a row, the insets of the section, those of this panel, and room for wider dates.
        size.width = width + CalendarStyle.scale(8 + 34 + 15 + 6)
                + scrollPane.getVerticalScrollBar().getPreferredSize().width;
        return size;
    }

    /** Some lines; the others are reached by scrolling. */
    @Override
    public Dimension getMinimumSize() {
        Dimension preferred = getPreferredSize();
        return new Dimension(preferred.width, Math.min(preferred.height, CalendarStyle.scale(110)));
    }

    @Override
    public boolean isMinimumSizeSet() {
        return true;
    }

    JScrollPane getScrollPane() {
        return scrollPane;
    }

    String getStateText() {
        return stateLabel.getText();
    }

    /** The guidance or problem shown, or an empty text while a result is shown. */
    String getMessageText() {
        return messageArea.getText();
    }

    boolean isShown(Metric metric) {
        return rowsPanel.isVisible() && rows.get(metric).isVisible();
    }

    JLabel getValueLabel(Metric metric) {
        return values.get(metric);
    }

    /** The value of a line, or an empty text without a valid result. */
    String getValue(Metric metric) {
        return values.get(metric).getText();
    }
}
