package com.github.lrsegura.hybridworkcalendar.export;

import java.io.IOException;
import java.time.DayOfWeek;
import java.time.Month;
import java.util.List;

import org.apache.pdfbox.pdmodel.font.PDFont;

import com.github.lrsegura.hybridworkcalendar.domain.CalendarMonth;
import com.github.lrsegura.hybridworkcalendar.domain.WorkSchedule;
import com.github.lrsegura.hybridworkcalendar.export.PdfCanvas.Box;
import com.github.lrsegura.hybridworkcalendar.export.PdfStyle.Rgb;
import com.github.lrsegura.hybridworkcalendar.i18n.Messages;

/**
 * Lays out and draws the single page of an exported document: a header with the period and the
 * schedule, the calendar, and a legend at the bottom. The monthly page holds one large month; the
 * annual page holds the twelve months of the year in four columns and three rows. Both use the
 * same {@link PrintedMonth} classification and the same colors and labels, in the language of the
 * {@link Messages} given: only the application name is never translated.
 *
 * <p>The sizes are fixed, so every text is measured against the room it gets. A text that would
 * not fit is a layout error and fails the export rather than overflowing a cell or the page.
 */
final class CalendarPages {

    static final String APPLICATION_NAME = "Hybrid Work Calendar";

    /** Sunday first, like {@link CalendarMonth}. */
    private static final List<DayOfWeek> WEEK = List.of(DayOfWeek.SUNDAY, DayOfWeek.MONDAY, DayOfWeek.TUESDAY,
            DayOfWeek.WEDNESDAY, DayOfWeek.THURSDAY, DayOfWeek.FRIDAY, DayOfWeek.SATURDAY);
    private static final int MONTH_COLUMNS = 4;
    private static final float LEGEND_ENTRY_GAP = 22;
    private static final float LEGEND_LABEL_GAP = 5;

    private final PdfCanvas canvas;
    private final PDFont regular;
    private final PDFont bold;
    private final Messages messages;

    CalendarPages(PdfCanvas canvas, PDFont regular, PDFont bold, Messages messages) {
        this.canvas = canvas;
        this.regular = regular;
        this.bold = bold;
        this.messages = messages;
    }

    // ---- Monthly page --------------------------------------------------------------------

    void drawMonth(PrintedMonth month, String title, WorkSchedule schedule) throws IOException {
        float headerBottom = drawHeader(title, PdfStyle.MONTH_TITLE_SIZE, schedule, PdfStyle.MONTH_DESCRIPTION_SIZE);
        float legendTop = drawLegend(false);

        float usableWidth = PdfStyle.PAGE.getWidth() - 2 * PdfStyle.MARGIN;
        float gap = PdfStyle.MONTH_CELL_GAP;
        float cellWidth = (usableWidth - (CalendarMonth.DAYS_PER_WEEK - 1) * gap) / CalendarMonth.DAYS_PER_WEEK;

        float weekdayTop = headerBottom + 10;
        float weekdayHeight = PdfStyle.MONTH_WEEKDAY_SIZE + 7;
        for (int column = 0; column < CalendarMonth.DAYS_PER_WEEK; column++) {
            DayOfWeek day = WEEK.get(column);
            Box heading = new Box(PdfStyle.MARGIN + column * (cellWidth + gap), weekdayTop, cellWidth, weekdayHeight);
            canvas.textCenteredIn(heading, messages.standaloneDayName(day), bold,
                    PdfStyle.MONTH_WEEKDAY_SIZE, weekdayColor(day),
                    PdfCanvas.centeredBaseline(heading, bold, PdfStyle.MONTH_WEEKDAY_SIZE));
        }

        float gridTop = weekdayTop + weekdayHeight + 2;
        float gridBottom = legendTop - 12;
        float cellHeight = (gridBottom - gridTop - (CalendarMonth.WEEK_COUNT - 1) * gap) / CalendarMonth.WEEK_COUNT;
        for (int row = 0; row < CalendarMonth.WEEK_COUNT; row++) {
            for (int column = 0; column < CalendarMonth.DAYS_PER_WEEK; column++) {
                Box cell = new Box(PdfStyle.MARGIN + column * (cellWidth + gap), gridTop + row * (cellHeight + gap),
                        cellWidth, cellHeight);
                drawLargeCell(cell, month.getDay(row, column));
            }
        }
    }

    /** A day number at the top left, and the classification in words at the bottom left. */
    private void drawLargeCell(Box cell, PrintedMonth.Day day) throws IOException {
        canvas.fill(cell, background(day.kind()));
        canvas.outline(cell, PdfStyle.CELL_BORDER, PdfStyle.BORDER_WIDTH);
        if (day.kind() == PrintedMonth.Kind.BLANK) {
            return;
        }
        float padding = PdfStyle.MONTH_CELL_PADDING;
        String number = Integer.toString(day.date().getDayOfMonth());
        canvas.text(number, bold, PdfStyle.MONTH_DAY_NUMBER_SIZE, textColor(day.kind()), cell.x() + padding,
                cell.y() + padding + PdfCanvas.capHeight(bold, PdfStyle.MONTH_DAY_NUMBER_SIZE));

        // On-site days, the exception in most cycles, are labeled in bold.
        PDFont labelFont = day.kind() == PrintedMonth.Kind.ON_SITE ? bold : regular;
        String label = label(day.kind());
        requireFit(label, PdfCanvas.width(label, labelFont, PdfStyle.MONTH_MODE_LABEL_SIZE), cell.width() - 2 * padding);
        // The descenders of the label, such as the y of "Non-working day", stay inside the padding.
        float labelBaseline = cell.bottom() - padding - 0.25f * PdfStyle.MONTH_MODE_LABEL_SIZE;
        canvas.text(label, labelFont, PdfStyle.MONTH_MODE_LABEL_SIZE, textColor(day.kind()), cell.x() + padding,
                labelBaseline);
    }

    // ---- Annual page ---------------------------------------------------------------------

    void drawYear(List<PrintedMonth> months, String title, WorkSchedule schedule) throws IOException {
        if (months.size() != Month.values().length) {
            throw new IllegalArgumentException("A year has twelve months, not " + months.size() + ".");
        }
        float headerBottom = drawHeader(title, PdfStyle.YEAR_TITLE_SIZE, schedule, PdfStyle.YEAR_DESCRIPTION_SIZE);
        float legendTop = drawLegend(true);

        float usableWidth = PdfStyle.PAGE.getWidth() - 2 * PdfStyle.MARGIN;
        int rows = months.size() / MONTH_COLUMNS;
        float areaTop = headerBottom + 10;
        float areaBottom = legendTop - 10;
        float monthWidth = (usableWidth - (MONTH_COLUMNS - 1) * PdfStyle.YEAR_MONTH_HORIZONTAL_GAP) / MONTH_COLUMNS;
        float monthHeight = (areaBottom - areaTop - (rows - 1) * PdfStyle.YEAR_MONTH_VERTICAL_GAP) / rows;
        // Chronological, row by row: January to April on the first row.
        for (int index = 0; index < months.size(); index++) {
            int column = index % MONTH_COLUMNS;
            int row = index / MONTH_COLUMNS;
            Box block = new Box(PdfStyle.MARGIN + column * (monthWidth + PdfStyle.YEAR_MONTH_HORIZONTAL_GAP),
                    areaTop + row * (monthHeight + PdfStyle.YEAR_MONTH_VERTICAL_GAP), monthWidth, monthHeight);
            drawCompactMonth(block, months.get(index));
        }
    }

    private void drawCompactMonth(Box block, PrintedMonth month) throws IOException {
        canvas.text(messages.standaloneMonthName(month.getYearMonth().getMonth()), bold, PdfStyle.YEAR_MONTH_NAME_SIZE, PdfStyle.TEXT, block.x(),
                block.y() + PdfCanvas.capHeight(bold, PdfStyle.YEAR_MONTH_NAME_SIZE));

        float gap = PdfStyle.YEAR_CELL_GAP;
        float cellWidth = (block.width() - (CalendarMonth.DAYS_PER_WEEK - 1) * gap) / CalendarMonth.DAYS_PER_WEEK;
        float weekdayTop = block.y() + PdfStyle.YEAR_MONTH_NAME_SIZE + 4;
        float weekdayHeight = PdfStyle.YEAR_WEEKDAY_SIZE + 3;
        for (int column = 0; column < CalendarMonth.DAYS_PER_WEEK; column++) {
            DayOfWeek day = WEEK.get(column);
            Box heading = new Box(block.x() + column * (cellWidth + gap), weekdayTop, cellWidth, weekdayHeight);
            canvas.textCenteredIn(heading, shortDayName(day), bold, PdfStyle.YEAR_WEEKDAY_SIZE, weekdayColor(day),
                    PdfCanvas.centeredBaseline(heading, bold, PdfStyle.YEAR_WEEKDAY_SIZE));
        }

        float gridTop = weekdayTop + weekdayHeight + 1;
        float cellHeight = (block.bottom() - gridTop - (CalendarMonth.WEEK_COUNT - 1) * gap) / CalendarMonth.WEEK_COUNT;
        for (int row = 0; row < CalendarMonth.WEEK_COUNT; row++) {
            for (int column = 0; column < CalendarMonth.DAYS_PER_WEEK; column++) {
                Box cell = new Box(block.x() + column * (cellWidth + gap), gridTop + row * (cellHeight + gap),
                        cellWidth, cellHeight);
                drawCompactCell(cell, month.getDay(row, column));
            }
        }
    }

    /**
     * The day number on the left and, on working days, the mark of the work mode on the right.
     * Slots of adjacent months stay empty, without outline, as in the annual view.
     */
    private void drawCompactCell(Box cell, PrintedMonth.Day day) throws IOException {
        if (day.kind() == PrintedMonth.Kind.BLANK) {
            return;
        }
        canvas.fill(cell, background(day.kind()));
        canvas.outline(cell, PdfStyle.CELL_BORDER, PdfStyle.BORDER_WIDTH);
        float padding = PdfStyle.YEAR_CELL_PADDING;
        String number = Integer.toString(day.date().getDayOfMonth());
        canvas.text(number, regular, PdfStyle.YEAR_DAY_NUMBER_SIZE, textColor(day.kind()), cell.x() + padding,
                PdfCanvas.centeredBaseline(cell, regular, PdfStyle.YEAR_DAY_NUMBER_SIZE));
        String mark = mark(day.kind());
        if (mark == null) {
            return;
        }
        float numberWidth = PdfCanvas.width(number, regular, PdfStyle.YEAR_DAY_NUMBER_SIZE);
        float markWidth = PdfCanvas.width(mark, bold, PdfStyle.YEAR_MODE_MARK_SIZE);
        requireFit(number + " " + mark, numberWidth + 1 + markWidth, cell.width() - 2 * padding);
        canvas.textEndingAt(mark, bold, PdfStyle.YEAR_MODE_MARK_SIZE, PdfStyle.TEXT, cell.right() - padding,
                PdfCanvas.centeredBaseline(cell, bold, PdfStyle.YEAR_MODE_MARK_SIZE));
    }

    // ---- Header and legend ---------------------------------------------------------------

    /**
     * Draws the period title with the application name on its right, then the two lines that
     * describe the schedule.
     *
     * @return the bottom of the header
     */
    private float drawHeader(String title, float titleSize, WorkSchedule schedule, float descriptionSize)
            throws IOException {
        float usableWidth = PdfStyle.PAGE.getWidth() - 2 * PdfStyle.MARGIN;
        float titleBaseline = PdfStyle.MARGIN + PdfCanvas.capHeight(bold, titleSize);
        canvas.text(title, bold, titleSize, PdfStyle.TEXT, PdfStyle.MARGIN, titleBaseline);
        canvas.textEndingAt(APPLICATION_NAME, bold, PdfStyle.APPLICATION_NAME_SIZE, PdfStyle.SECONDARY_TEXT,
                PdfStyle.MARGIN + usableWidth, titleBaseline);
        requireFit(title + " " + APPLICATION_NAME, PdfCanvas.width(title, bold, titleSize) + 20
                + PdfCanvas.width(APPLICATION_NAME, bold, PdfStyle.APPLICATION_NAME_SIZE), usableWidth);

        float baseline = titleBaseline + 0.4f * titleSize;
        for (String line : ScheduleDescription.lines(schedule, messages)) {
            float size = fittingSize(line, regular, descriptionSize, usableWidth);
            baseline += size * 1.5f;
            canvas.text(line, regular, size, PdfStyle.TEXT, PdfStyle.MARGIN, baseline);
        }
        return baseline + 0.3f * descriptionSize;
    }

    /**
     * Draws the legend on the bottom margin: a sample of each classification and its meaning.
     *
     * @param withMarks true on the annual page, where working days carry a letter instead of words
     * @return the top of the legend
     */
    private float drawLegend(boolean withMarks) throws IOException {
        float bottom = PdfStyle.PAGE.getHeight() - PdfStyle.MARGIN;
        float top = bottom - PdfStyle.LEGEND_SWATCH_HEIGHT;
        float x = PdfStyle.MARGIN;
        for (PrintedMonth.Kind kind : List.of(PrintedMonth.Kind.REMOTE, PrintedMonth.Kind.ON_SITE)) {
            String mark = mark(kind);
            x = drawLegendEntry(x, top, background(kind), withMarks ? mark : null,
                    withMarks ? messages.format("pdf.legend.withMark", label(kind), mark) : label(kind));
        }
        x = drawLegendEntry(x, top, PdfStyle.NON_WORKING, null, messages.text("pdf.legend.nonWorking"));
        requireFit("legend", x - LEGEND_ENTRY_GAP - PdfStyle.MARGIN, PdfStyle.PAGE.getWidth() - 2 * PdfStyle.MARGIN);
        return top;
    }

    /** @return where the next entry starts */
    private float drawLegendEntry(float x, float top, Rgb color, String mark, String label) throws IOException {
        Box swatch = new Box(x, top, PdfStyle.LEGEND_SWATCH_WIDTH, PdfStyle.LEGEND_SWATCH_HEIGHT);
        canvas.fill(swatch, color);
        canvas.outline(swatch, PdfStyle.CELL_BORDER, PdfStyle.BORDER_WIDTH);
        if (mark != null) {
            canvas.textCenteredIn(swatch, mark, bold, PdfStyle.YEAR_MODE_MARK_SIZE, PdfStyle.TEXT,
                    PdfCanvas.centeredBaseline(swatch, bold, PdfStyle.YEAR_MODE_MARK_SIZE));
        }
        float labelX = swatch.right() + LEGEND_LABEL_GAP;
        canvas.text(label, regular, PdfStyle.LEGEND_SIZE, PdfStyle.TEXT, labelX,
                PdfCanvas.centeredBaseline(swatch, regular, PdfStyle.LEGEND_SIZE));
        return labelX + PdfCanvas.width(label, regular, PdfStyle.LEGEND_SIZE) + LEGEND_ENTRY_GAP;
    }

    // ---- Classification ------------------------------------------------------------------

    private static Rgb background(PrintedMonth.Kind kind) {
        return switch (kind) {
            case BLANK -> PdfStyle.BLANK;
            case NON_WORKING -> PdfStyle.NON_WORKING;
            case REMOTE -> PdfStyle.REMOTE;
            case ON_SITE -> PdfStyle.ON_SITE;
        };
    }

    private static Rgb textColor(PrintedMonth.Kind kind) {
        return kind == PrintedMonth.Kind.NON_WORKING ? PdfStyle.SECONDARY_TEXT : PdfStyle.TEXT;
    }

    private String label(PrintedMonth.Kind kind) {
        return switch (kind) {
            case BLANK -> throw new IllegalArgumentException("A blank slot has no label.");
            case NON_WORKING -> messages.text("pdf.label.nonWorking");
            case REMOTE -> messages.text("pdf.label.REMOTE");
            case ON_SITE -> messages.text("pdf.label.ON_SITE");
        };
    }

    /**
     * The letter of a working day on the annual page, the initial of its label: R and O in
     * English, R and P (Remoto, Presencial) in Spanish. Non-working days have none.
     */
    private String mark(PrintedMonth.Kind kind) {
        return switch (kind) {
            case REMOTE -> messages.text("pdf.mark.REMOTE");
            case ON_SITE -> messages.text("pdf.mark.ON_SITE");
            case BLANK, NON_WORKING -> null;
        };
    }

    private static Rgb weekdayColor(DayOfWeek day) {
        return day == DayOfWeek.SATURDAY || day == DayOfWeek.SUNDAY ? PdfStyle.SECONDARY_TEXT : PdfStyle.TEXT;
    }

    /** {@code Su}, {@code Mo}... as in the annual view. */
    private String shortDayName(DayOfWeek day) {
        return messages.compactDayName(day);
    }

    /** The preferred size, or a smaller one down to the minimum, so that a line fits its width. */
    private static float fittingSize(String text, PDFont font, float preferred, float maximumWidth) throws IOException {
        float size = preferred;
        while (PdfCanvas.width(text, font, size) > maximumWidth && size > PdfStyle.MINIMUM_DESCRIPTION_SIZE) {
            size = Math.max(PdfStyle.MINIMUM_DESCRIPTION_SIZE, size - 0.5f);
        }
        requireFit(text, PdfCanvas.width(text, font, size), maximumWidth);
        return size;
    }

    private static void requireFit(String text, float width, float available) {
        if (width > available) {
            throw new IllegalStateException("\"" + text + "\" needs " + width + " pt but has " + available + " pt.");
        }
    }
}
