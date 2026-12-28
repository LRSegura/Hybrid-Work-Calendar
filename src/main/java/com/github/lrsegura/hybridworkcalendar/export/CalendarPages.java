package com.github.lrsegura.hybridworkcalendar.export;

import java.io.IOException;
import java.time.DayOfWeek;
import java.time.Month;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import org.apache.pdfbox.pdmodel.font.PDFont;

import com.github.lrsegura.hybridworkcalendar.domain.CalendarMonth;
import com.github.lrsegura.hybridworkcalendar.domain.CalendarOverlay.DayStatus;
import com.github.lrsegura.hybridworkcalendar.domain.CalendarOverlay.VacationDay;
import com.github.lrsegura.hybridworkcalendar.domain.DayCategory;
import com.github.lrsegura.hybridworkcalendar.domain.VacationResult;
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
 * <p>Holidays, vacation days (RF-17) and company days off (RF-22) are marks over the
 * classification: a filled strip for a vacation day, a hollow one for a day off that spends none, a
 * diamond for a holiday and a square for a company day off; a date may have both of the last two.
 * The names the user gave them are not printed: the standard fonts cannot write every character.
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
    private static final float LEGEND_MINIMUM_GAP = 8;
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

    void drawMonth(PrintedMonth month, CalendarExportRequest request) throws IOException {
        float headerBottom = drawHeader(request, PdfStyle.MONTH_TITLE_SIZE, PdfStyle.MONTH_DESCRIPTION_SIZE);
        float legendTop = drawLegend(List.of(month), false);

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

        float strip = PdfStyle.MONTH_STRIP_WIDTH;
        drawVacation(new Box(cell.x() + 1.5f, cell.y() + 2, strip, cell.height() - 4), day.status().vacation());
        float top = cell.y() + padding;
        float available = cell.width() - 2 * padding - PdfCanvas.width(number, bold, PdfStyle.MONTH_DAY_NUMBER_SIZE) - 4;
        for (PlanLabel plan : planLabels(day.status())) {
            float labelWidth = PdfCanvas.width(plan.text(), regular, PdfStyle.MONTH_MODE_LABEL_SIZE);
            float markWidth = plan.category() == null ? 0 : PdfStyle.MONTH_HOLIDAY_SIZE + 3;
            requireFit(plan.text(), markWidth + labelWidth, available);
            canvas.textEndingAt(plan.text(), regular, PdfStyle.MONTH_MODE_LABEL_SIZE, PdfStyle.TEXT, cell.right() - padding,
                    top + PdfCanvas.capHeight(regular, PdfStyle.MONTH_MODE_LABEL_SIZE));
            if (plan.category() != null) {
                float size = PdfStyle.MONTH_HOLIDAY_SIZE;
                drawDayMark(new Box(cell.right() - padding - labelWidth - markWidth, top, size, size), plan.category());
            }
            top += 1.3f * PdfStyle.MONTH_MODE_LABEL_SIZE;
        }
        if (!hasLabel(day.kind())) {
            return;
        }

        // On-site days, the exception in most cycles, are labeled in bold.
        PDFont labelFont = day.kind() == PrintedMonth.Kind.ON_SITE ? bold : regular;
        String label = label(day.kind());
        requireFit(label, PdfCanvas.width(label, labelFont, PdfStyle.MONTH_MODE_LABEL_SIZE), cell.width() - 2 * padding);
        // The descenders of the label, such as the y of "Non-working day", stay inside the padding.
        float labelBaseline = cell.bottom() - padding - 0.25f * PdfStyle.MONTH_MODE_LABEL_SIZE;
        canvas.text(label, labelFont, PdfStyle.MONTH_MODE_LABEL_SIZE, textColor(day.kind()), cell.x() + padding,
                labelBaseline);
    }

    /** A word of a large cell, and the category whose mark goes before it, or null for a vacation day. */
    private record PlanLabel(String text, DayCategory category) {
    }

    /** The words for the registered days of a date, one below the other, or for its vacation day. A date never has both. */
    private List<PlanLabel> planLabels(DayStatus status) {
        List<PlanLabel> labels = new ArrayList<>();
        status.holiday().ifPresent(day -> labels.add(new PlanLabel(messages.text("pdf.label.holiday"), day.category())));
        status.companyDay().ifPresent(day -> labels.add(new PlanLabel(messages.text("pdf.label.companyDay"), day.category())));
        if (status.vacation() == VacationDay.CHARGED) {
            labels.add(new PlanLabel(messages.text("pdf.label.vacation"), null));
        }
        return labels;
    }

    /** A diamond for a public holiday, and a square that looks as large for a company day off. */
    private void drawDayMark(Box box, DayCategory category) throws IOException {
        switch (category) {
            case PUBLIC_HOLIDAY -> canvas.fillDiamond(box, PdfStyle.HOLIDAY);
            case COMPANY_DAY_OFF -> {
                float inset = box.width() / 8;
                canvas.fill(new Box(box.x() + inset, box.y() + inset, box.width() - 2 * inset, box.height() - 2 * inset),
                        PdfStyle.COMPANY_DAY);
            }
        }
    }

    /** A filled strip for a vacation day, a hollow one for a day off that spends none. */
    private void drawVacation(Box strip, VacationDay day) throws IOException {
        if (day == VacationDay.CHARGED) {
            canvas.fill(strip, PdfStyle.VACATION);
        } else if (day == VacationDay.DAY_OFF) {
            float line = 0.5f;
            canvas.outline(new Box(strip.x() + line / 2, strip.y() + line / 2, strip.width() - line, strip.height() - line),
                    PdfStyle.VACATION, line);
        }
    }

    // ---- Annual page ---------------------------------------------------------------------

    void drawYear(List<PrintedMonth> months, CalendarExportRequest request) throws IOException {
        if (months.size() != Month.values().length) {
            throw new IllegalArgumentException("A year has twelve months, not " + months.size() + ".");
        }
        float headerBottom = drawHeader(request, PdfStyle.YEAR_TITLE_SIZE, PdfStyle.YEAR_DESCRIPTION_SIZE);
        float legendTop = drawLegend(months, true);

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
        // Below the digits and in a corner, which the number and the mark leave free.
        float strip = PdfStyle.YEAR_STRIP_HEIGHT;
        drawVacation(new Box(cell.x() + 1, cell.bottom() - 1 - strip, cell.width() - 2, strip), day.status().vacation());
        float size = PdfStyle.YEAR_HOLIDAY_SIZE;
        if (day.status().holiday().isPresent()) {
            drawDayMark(new Box(cell.right() - size - 0.5f, cell.y() + 0.5f, size, size), DayCategory.PUBLIC_HOLIDAY);
        }
        if (day.status().companyDay().isPresent()) {
            // Its visible edge, inside its box, is at the corner, away from the day number.
            float corner = 0.5f - size / 8;
            drawDayMark(new Box(cell.x() + corner, cell.y() + corner, size, size), DayCategory.COMPANY_DAY_OFF);
        }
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
     * describe the schedule, or one that says there is none, one that says that the cycle has no
     * workday in the period, if it is so, and one for the whole vacation if any of it is in the
     * period.
     *
     * @return the bottom of the header
     */
    private float drawHeader(CalendarExportRequest request, float titleSize, float descriptionSize) throws IOException {
        String title = request.getPeriodTitle();
        List<String> lines = new ArrayList<>(request.getSchedule()
                .map(schedule -> ScheduleDescription.lines(schedule, messages))
                .orElseGet(() -> List.of(messages.text("pdf.schedule.none"))));
        if (request.getHybridCycle().isPresent() && !request.hasWorkdays()) {
            lines.add(messages.text("pdf.schedule.noWorkdays"));
        }
        if (request.showsVacation()) {
            VacationResult vacation = request.getOverlay().vacation().orElseThrow();
            lines.add(messages.format(request.isSimulation() ? "pdf.vacation.simulation" : "pdf.vacation.saved",
                    vacation.start().toString(), vacation.end().toString(), vacation.returnToWork().toString(),
                    messages.plural("pdf.vacation.days", vacation.chargedDates().size())));
        }
        float usableWidth = PdfStyle.PAGE.getWidth() - 2 * PdfStyle.MARGIN;
        float titleBaseline = PdfStyle.MARGIN + PdfCanvas.capHeight(bold, titleSize);
        canvas.text(title, bold, titleSize, PdfStyle.TEXT, PdfStyle.MARGIN, titleBaseline);
        canvas.textEndingAt(APPLICATION_NAME, bold, PdfStyle.APPLICATION_NAME_SIZE, PdfStyle.SECONDARY_TEXT,
                PdfStyle.MARGIN + usableWidth, titleBaseline);
        requireFit(title + " " + APPLICATION_NAME, PdfCanvas.width(title, bold, titleSize) + 20
                + PdfCanvas.width(APPLICATION_NAME, bold, PdfStyle.APPLICATION_NAME_SIZE), usableWidth);

        float baseline = titleBaseline + 0.4f * titleSize;
        for (String line : lines) {
            float size = fittingSize(line, regular, descriptionSize, usableWidth);
            baseline += size * 1.5f;
            canvas.text(line, regular, size, PdfStyle.TEXT, PdfStyle.MARGIN, baseline);
        }
        return baseline + 0.3f * descriptionSize;
    }

    /**
     * Draws the legend on the bottom margin: a sample of each classification and mark of the page
     * and its meaning.
     *
     * @param withMarks true on the annual page, where working days carry a letter instead of words
     * @return the top of the legend
     */
    private float drawLegend(List<PrintedMonth> months, boolean withMarks) throws IOException {
        List<LegendEntry> entries = new ArrayList<>();
        List<PrintedMonth.Day> days = months.stream().flatMap(month -> month.getDays().stream()).toList();
        if (days.stream().anyMatch(day -> day.kind() == PrintedMonth.Kind.REMOTE || day.kind() == PrintedMonth.Kind.ON_SITE)) {
            for (PrintedMonth.Kind kind : List.of(PrintedMonth.Kind.REMOTE, PrintedMonth.Kind.ON_SITE)) {
                String mark = mark(kind);
                entries.add(new LegendEntry(background(kind), withMarks ? mark : null, DayStatus.NONE,
                        withMarks ? messages.format("pdf.legend.withMark", label(kind), mark) : label(kind)));
            }
        }
        entries.add(new LegendEntry(PdfStyle.NON_WORKING, null, DayStatus.NONE, messages.text("pdf.legend.nonWorking")));
        for (PrintedMonth.Kind kind : List.of(PrintedMonth.Kind.PAST, PrintedMonth.Kind.BEFORE_CYCLE)) {
            if (days.stream().anyMatch(day -> day.kind() == kind)) {
                entries.add(new LegendEntry(background(kind), null, DayStatus.NONE, messages.text("pdf.legend." + kind.name())));
            }
        }
        for (VacationDay vacation : List.of(VacationDay.CHARGED, VacationDay.DAY_OFF)) {
            days.stream().map(PrintedMonth.Day::status).filter(status -> status.vacation() == vacation).findFirst()
                    .ifPresent(status -> entries.add(new LegendEntry(PdfStyle.BLANK, null,
                            new DayStatus(Optional.empty(), Optional.empty(), vacation),
                            messages.text("pdf.legend." + vacation.name()))));
        }
        days.stream().map(PrintedMonth.Day::status).filter(status -> status.holiday().isPresent()).findFirst()
                .ifPresent(status -> entries.add(new LegendEntry(PdfStyle.BLANK, null,
                        new DayStatus(status.holiday(), Optional.empty(), VacationDay.NONE),
                        messages.text("pdf.legend.holiday"))));
        days.stream().map(PrintedMonth.Day::status).filter(status -> status.companyDay().isPresent()).findFirst()
                .ifPresent(status -> entries.add(new LegendEntry(PdfStyle.BLANK, null,
                        new DayStatus(Optional.empty(), status.companyDay(), VacationDay.NONE),
                        messages.text("pdf.legend.companyDay"))));

        float bottom = PdfStyle.PAGE.getHeight() - PdfStyle.MARGIN;
        float available = PdfStyle.PAGE.getWidth() - 2 * PdfStyle.MARGIN;
        if (legendWidth(entries) + (entries.size() - 1) * LEGEND_MINIMUM_GAP <= available) {
            return drawLegendRow(entries, bottom, available);
        }
        // With every entry they do not fit side by side: the marks go below the classifications.
        List<LegendEntry> marks = entries.stream().filter(entry -> !entry.status().equals(DayStatus.NONE)).toList();
        float marksTop = drawLegendRow(marks, bottom, available);
        return drawLegendRow(entries.subList(0, entries.size() - marks.size()), marksTop - PdfStyle.LEGEND_ROW_GAP, available);
    }

    private float legendWidth(List<LegendEntry> entries) throws IOException {
        float width = 0;
        for (LegendEntry entry : entries) {
            width += PdfStyle.LEGEND_SWATCH_WIDTH + LEGEND_LABEL_GAP
                    + PdfCanvas.width(entry.label(), regular, PdfStyle.LEGEND_SIZE);
        }
        return width;
    }

    /** @return the top of the row */
    private float drawLegendRow(List<LegendEntry> entries, float bottom, float available) throws IOException {
        float used = legendWidth(entries);
        requireFit("legend", used + (entries.size() - 1) * LEGEND_MINIMUM_GAP, available);
        // With many entries, Spanish needs the gaps a little closer.
        float gap = Math.min(LEGEND_ENTRY_GAP, (available - used) / Math.max(1, entries.size() - 1));
        float top = bottom - PdfStyle.LEGEND_SWATCH_HEIGHT;
        float x = PdfStyle.MARGIN;
        for (LegendEntry entry : entries) {
            x = drawLegendEntry(x, top, entry) + gap;
        }
        return top;
    }

    /** A sample of the legend: a classification with its letter, or a mark, and the meaning. */
    private record LegendEntry(Rgb color, String mark, DayStatus status, String label) {
    }

    /** @return where the entry ends */
    private float drawLegendEntry(float x, float top, LegendEntry entry) throws IOException {
        String mark = entry.mark();
        String label = entry.label();
        Box swatch = new Box(x, top, PdfStyle.LEGEND_SWATCH_WIDTH, PdfStyle.LEGEND_SWATCH_HEIGHT);
        canvas.fill(swatch, entry.color());
        canvas.outline(swatch, PdfStyle.CELL_BORDER, PdfStyle.BORDER_WIDTH);
        float strip = PdfStyle.YEAR_STRIP_HEIGHT;
        drawVacation(new Box(swatch.x() + 2, swatch.y() + (swatch.height() - strip) / 2, swatch.width() - 4, strip),
                entry.status().vacation());
        if (entry.status().holiday().isPresent() || entry.status().companyDay().isPresent()) {
            float size = PdfStyle.MONTH_HOLIDAY_SIZE;
            drawDayMark(new Box(swatch.x() + (swatch.width() - size) / 2, swatch.y() + (swatch.height() - size) / 2,
                    size, size), entry.status().holiday().isPresent() ? DayCategory.PUBLIC_HOLIDAY : DayCategory.COMPANY_DAY_OFF);
        }
        if (mark != null) {
            canvas.textCenteredIn(swatch, mark, bold, PdfStyle.YEAR_MODE_MARK_SIZE, PdfStyle.TEXT,
                    PdfCanvas.centeredBaseline(swatch, bold, PdfStyle.YEAR_MODE_MARK_SIZE));
        }
        float labelX = swatch.right() + LEGEND_LABEL_GAP;
        canvas.text(label, regular, PdfStyle.LEGEND_SIZE, PdfStyle.TEXT, labelX,
                PdfCanvas.centeredBaseline(swatch, regular, PdfStyle.LEGEND_SIZE));
        return labelX + PdfCanvas.width(label, regular, PdfStyle.LEGEND_SIZE);
    }

    // ---- Classification ------------------------------------------------------------------

    private static Rgb background(PrintedMonth.Kind kind) {
        return switch (kind) {
            case BLANK, UNSCHEDULED, BEFORE_CYCLE -> PdfStyle.BLANK;
            case PAST -> PdfStyle.PAST;
            case NON_WORKING -> PdfStyle.NON_WORKING;
            case REMOTE -> PdfStyle.REMOTE;
            case ON_SITE -> PdfStyle.ON_SITE;
        };
    }

    private static Rgb textColor(PrintedMonth.Kind kind) {
        return kind == PrintedMonth.Kind.NON_WORKING || kind == PrintedMonth.Kind.PAST ? PdfStyle.SECONDARY_TEXT
                : PdfStyle.TEXT;
    }

    /** Whether the month page says in words what a date is; a date without a work mode has only its number. */
    private static boolean hasLabel(PrintedMonth.Kind kind) {
        return switch (kind) {
            case REMOTE, ON_SITE, NON_WORKING -> true;
            case BLANK, PAST, UNSCHEDULED, BEFORE_CYCLE -> false;
        };
    }

    private String label(PrintedMonth.Kind kind) {
        return switch (kind) {
            case BLANK, PAST, UNSCHEDULED, BEFORE_CYCLE -> throw new IllegalArgumentException("Nothing to label: " + kind + ".");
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
            case BLANK, NON_WORKING, PAST, UNSCHEDULED, BEFORE_CYCLE -> null;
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
