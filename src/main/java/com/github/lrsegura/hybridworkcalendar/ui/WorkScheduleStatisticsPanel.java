package com.github.lrsegura.hybridworkcalendar.ui;

import java.awt.BasicStroke;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Insets;
import java.awt.RenderingHints;
import java.awt.geom.RoundRectangle2D;
import java.text.NumberFormat;
import java.util.EnumMap;
import java.util.Map;
import java.util.Optional;

import javax.swing.BoxLayout;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.UIManager;

import com.formdev.flatlaf.FlatClientProperties;
import com.github.lrsegura.hybridworkcalendar.domain.WorkMode;
import com.github.lrsegura.hybridworkcalendar.domain.WorkScheduleStatistics;
import com.github.lrsegura.hybridworkcalendar.i18n.Messages;

/**
 * The working days and weeks planned in the period shown (RF-26), beside the calendar of the work
 * schedule, where the vacation planner has its own summary. It only shows the statistics it is
 * given: none without an active cycle, which is told instead, and zeros with an explanation when no
 * day of the period counts. Its size does not depend on what it shows, so that nothing moves while
 * the user goes from one period to another.
 */
final class WorkScheduleStatisticsPanel extends JPanel {

    /** The lines, in the order they are shown. */
    enum Metric {
        ON_SITE_DAYS, REMOTE_DAYS, ON_SITE_WEEKS, REMOTE_WEEKS, TOTAL_DAYS;

        private int of(WorkScheduleStatistics statistics) {
            return switch (this) {
                case ON_SITE_DAYS -> statistics.onSiteDays();
                case REMOTE_DAYS -> statistics.remoteDays();
                case ON_SITE_WEEKS -> statistics.onSiteWeeks();
                case REMOTE_WEEKS -> statistics.remoteWeeks();
                case TOTAL_DAYS -> statistics.totalDays();
            };
        }
    }

    // Unscaled pixels.
    private static final int ROW_GAP = 3;
    private static final int COLUMN_GAP = 8;
    private static final int BAR_HEIGHT = 10;
    private static final int BAR_ARC = 6;

    private final JLabel titleLabel = new JLabel();
    private final JPanel rowsPanel = new JPanel();
    private final Map<Metric, JLabel> captions = new EnumMap<>(Metric.class);
    private final Map<Metric, JLabel> values = new EnumMap<>(Metric.class);
    private final JPanel distributionPanel = new JPanel(new StackLayout(CalendarStyle.scale(4)));
    private final DistributionBar bar = new DistributionBar();
    private final Map<WorkMode, JLabel> shares = new EnumMap<>(WorkMode.class);
    private final JTextArea messageArea = VacationSummaryPanel.createMessageArea();
    /** Never shown: it measures the room that the longest message takes. */
    private final JTextArea longestMessage = VacationSummaryPanel.createMessageArea();
    private final JScrollPane scrollPane;

    private Messages messages;
    private WorkScheduleStatistics statistics;

    WorkScheduleStatisticsPanel(Messages messages) {
        super(new BorderLayout());
        setBorder(CalendarStyle.padding(0, 4, 6, 11));
        titleLabel.putClientProperty(FlatClientProperties.STYLE_CLASS, CalendarStyle.STYLE_OPTIONS_HEADING);
        titleLabel.setBorder(CalendarStyle.padding(0, 0, 6, 0));
        rowsPanel.setOpaque(false);
        rowsPanel.setLayout(new BoxLayout(rowsPanel, BoxLayout.PAGE_AXIS));
        for (Metric metric : Metric.values()) {
            JLabel caption = new JLabel();
            JLabel value = new JLabel();
            caption.setLabelFor(value);
            captions.put(metric, caption);
            values.put(metric, value);
            JPanel row = VacationSummaryPanel.createRow(caption, value);
            row.setBorder(CalendarStyle.padding(ROW_GAP, 0, ROW_GAP, 0));
            rowsPanel.add(row);
        }
        JPanel sharesPanel = new JPanel(new BorderLayout(CalendarStyle.scale(COLUMN_GAP), 0));
        sharesPanel.setOpaque(false);
        for (WorkMode mode : WorkMode.values()) {
            JLabel share = new JLabel();
            share.putClientProperty(FlatClientProperties.STYLE_CLASS, CalendarStyle.STYLE_OPTIONS_HINT);
            shares.put(mode, share);
        }
        // In the order of the bar.
        sharesPanel.add(shares.get(WorkMode.ON_SITE), BorderLayout.LINE_START);
        sharesPanel.add(shares.get(WorkMode.REMOTE), BorderLayout.LINE_END);
        distributionPanel.setOpaque(false);
        distributionPanel.setBorder(CalendarStyle.padding(6, 0, 0, 0));
        distributionPanel.add(bar);
        distributionPanel.add(sharesPanel);
        messageArea.setBorder(CalendarStyle.padding(ROW_GAP, 0, 0, 0));
        longestMessage.setBorder(CalendarStyle.padding(ROW_GAP, 0, 0, 0));

        // The scroll pane asks for one size: that of the width it always has at least, since the
        // message would be higher in the width of the other lines alone.
        JPanel content = new JPanel(new StackLayout(0)) {
            @Override
            public Dimension getPreferredSize() {
                int width = contentWidth();
                return new Dimension(width, Reflow.sizeFor(this, width, false).height);
            }
        };
        content.setOpaque(false);
        content.add(titleLabel);
        content.add(rowsPanel);
        content.add(distributionPanel);
        content.add(messageArea);
        scrollPane = VacationSummaryPanel.addSection(this, content);
        refreshTheme();
        applyLanguage(messages);
    }

    /** Shows the statistics of a period, or that there are none without an active hybrid cycle. */
    void show(Optional<WorkScheduleStatistics> shown) {
        statistics = shown.orElse(null);
        refresh();
    }

    private void refresh() {
        boolean available = statistics != null;
        boolean distributed = available && statistics.totalDays() > 0;
        for (Metric metric : Metric.values()) {
            values.get(metric).setText(available ? Integer.toString(metric.of(statistics)) : "");
        }
        shares.get(WorkMode.ON_SITE).setText(distributed ? share(WorkMode.ON_SITE, statistics.onSiteThousandths()) : "");
        shares.get(WorkMode.REMOTE).setText(distributed ? share(WorkMode.REMOTE, 1000 - statistics.onSiteThousandths()) : "");
        String distribution = distributed
                ? shares.get(WorkMode.ON_SITE).getText() + ", " + shares.get(WorkMode.REMOTE).getText() : null;
        bar.setToolTipText(distribution);
        bar.getAccessibleContext().setAccessibleDescription(distribution);
        messageArea.setText(distributed ? "" : messages.text(available ? "statistics.none" : "cycle.none"));
        rowsPanel.setVisible(available);
        distributionPanel.setVisible(distributed);
        messageArea.setVisible(!distributed);
        revalidate();
        repaint();
    }

    /** A share with at most one decimal, written as the language shown does. */
    private String share(WorkMode mode, int thousandths) {
        NumberFormat format = NumberFormat.getNumberInstance(messages.getLocale());
        format.setMaximumFractionDigits(1);
        return messages.format("statistics.share." + mode.name(), format.format(thousandths / 10.0));
    }

    void applyLanguage(Messages messages) {
        this.messages = messages;
        titleLabel.setText(messages.text("statistics.title"));
        String scope = messages.text("statistics.title.tooltip");
        titleLabel.setToolTipText(scope);
        getAccessibleContext().setAccessibleName(titleLabel.getText());
        getAccessibleContext().setAccessibleDescription(scope);
        for (Metric metric : Metric.values()) {
            String key = "statistics.metric." + metric.name();
            String meaning = messages.text(key + ".tooltip");
            captions.get(metric).setText(messages.text(key));
            captions.get(metric).setToolTipText(meaning);
            values.get(metric).setToolTipText(meaning);
            values.get(metric).getAccessibleContext().setAccessibleDescription(meaning);
        }
        bar.getAccessibleContext().setAccessibleName(messages.text("statistics.distribution"));
        longestMessage.setText(messages.text("statistics.none"));
        refresh();
    }

    void refreshTheme() {
        for (JTextArea area : new JTextArea[] {messageArea, longestMessage}) {
            area.setFont(UIManager.getFont("Label.font"));
            area.setForeground(CalendarStyle.color(CalendarStyle.STATUS_INFO_TEXT));
        }
    }

    /** The width of every line with its widest value, whatever is shown. */
    private int contentWidth() {
        int width = titleLabel.getPreferredSize().width;
        for (Metric metric : Metric.values()) {
            JLabel value = values.get(metric);
            width = Math.max(width, captions.get(metric).getPreferredSize().width + CalendarStyle.scale(COLUMN_GAP)
                    + value.getFontMetrics(value.getFont()).stringWidth("999"));
        }
        // The layout keeps a gap after the first share and another before the second.
        int both = 2 * CalendarStyle.scale(COLUMN_GAP);
        for (Map.Entry<WorkMode, JLabel> share : shares.entrySet()) {
            both += share.getValue().getFontMetrics(share.getValue().getFont()).stringWidth(share(share.getKey(), 999));
        }
        return Math.max(width, both);
    }

    /** The same whatever it shows, with room for the scroll bar beside the content. */
    @Override
    public Dimension getPreferredSize() {
        int width = contentWidth();
        Insets outer = getInsets();
        Insets section = scrollPane.getParent().getInsets();
        Insets distribution = distributionPanel.getInsets();
        JLabel share = shares.get(WorkMode.ON_SITE);
        int distributed = distribution.top + distribution.bottom + CalendarStyle.scale(BAR_HEIGHT + 4)
                + share.getFontMetrics(share.getFont()).getHeight();
        int height = titleLabel.getPreferredSize().height + rowsPanel.getPreferredSize().height
                + Math.max(distributed, Reflow.textHeight(longestMessage, width));
        return new Dimension(width + scrollPane.getVerticalScrollBar().getPreferredSize().width
                + outer.left + outer.right + section.left + section.right,
                height + outer.top + outer.bottom + section.top + section.bottom);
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

    // ---- Accessors for tests ---------------------------------------------------------------

    JScrollPane getScrollPane() {
        return scrollPane;
    }

    JLabel getTitleLabel() {
        return titleLabel;
    }

    JLabel getCaptionLabel(Metric metric) {
        return captions.get(metric);
    }

    JLabel getValueLabel(Metric metric) {
        return values.get(metric);
    }

    /** The share of a work mode, or an empty text while there is no distribution. */
    String getShareText(WorkMode mode) {
        return shares.get(mode).getText();
    }

    JPanel getBar() {
        return bar;
    }

    /** Why there are no values, or no distribution; an empty text otherwise. */
    String getMessageText() {
        return messageArea.getText();
    }

    // ---- Distribution ----------------------------------------------------------------------

    /** The on-site and remote days as parts of a bar, in the colors of the calendar. The shares below say the same. */
    private final class DistributionBar extends JPanel {

        private DistributionBar() {
            super(null);
            setOpaque(false);
        }

        @Override
        public Dimension getPreferredSize() {
            return new Dimension(0, CalendarStyle.scale(BAR_HEIGHT));
        }

        @Override
        protected void paintComponent(Graphics graphics) {
            if (statistics == null || statistics.totalDays() == 0) {
                return;
            }
            Graphics2D painter = (Graphics2D) graphics.create();
            try {
                painter.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                int onSite = Math.round((float) getWidth() * statistics.onSiteDays() / statistics.totalDays());
                float line = CalendarStyle.scale(1f);
                float arc = CalendarStyle.scale((float) BAR_ARC);
                RoundRectangle2D shape = new RoundRectangle2D.Float(line / 2, line / 2, getWidth() - line,
                        getHeight() - line, arc, arc);
                Graphics2D parts = (Graphics2D) painter.create();
                parts.clip(shape);
                parts.setColor(DayCell.modeBackground(WorkMode.ON_SITE));
                parts.fillRect(0, 0, onSite, getHeight());
                parts.setColor(DayCell.modeBackground(WorkMode.REMOTE));
                parts.fillRect(onSite, 0, getWidth() - onSite, getHeight());
                parts.dispose();
                painter.setColor(CalendarStyle.color(CalendarStyle.CELL_BORDER));
                painter.setStroke(new BasicStroke(line));
                painter.draw(shape);
            } finally {
                painter.dispose();
            }
        }
    }
}
