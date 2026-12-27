package com.github.lrsegura.hybridworkcalendar.export;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Path;
import java.time.Month;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDDocumentInformation;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;

/**
 * Creates the PDF document of an {@link CalendarExportRequest}: one A4 landscape page with the
 * requested month, or with the twelve months of the requested year, colored and labeled from the
 * schedule captured in the request. It uses vector shapes and real text in the standard Helvetica
 * fonts, so the document looks the same in any theme and on any screen, and its text can be
 * selected and searched.
 *
 * <p>It works only with the request: it reads no window, theme, configuration or clock, so it can
 * run on a background thread. The document holds no personal data: its metadata are the title and
 * the application name.
 */
public final class PdfCalendarExporter {

    /**
     * Writes the document to a stream, which is left open.
     *
     * @throws IOException if the stream cannot be written
     */
    public void writeTo(CalendarExportRequest request, OutputStream output) throws IOException {
        Objects.requireNonNull(request, "Request must not be null.");
        Objects.requireNonNull(output, "Output must not be null.");
        BundledFontMapper.install();
        // A new document keeps its data in memory: nothing is written outside the output.
        try (PDDocument document = new PDDocument()) {
            PDDocumentInformation information = document.getDocumentInformation();
            information.setTitle(CalendarPages.APPLICATION_NAME + " - " + request.getPeriodTitle());
            information.setCreator(CalendarPages.APPLICATION_NAME);

            PDPage page = new PDPage(PdfStyle.PAGE);
            document.addPage(page);
            try (PDPageContentStream stream = new PDPageContentStream(document, page)) {
                CalendarPages pages = new CalendarPages(new PdfCanvas(stream, PdfStyle.PAGE.getHeight()),
                        new PDType1Font(Standard14Fonts.FontName.HELVETICA),
                        new PDType1Font(Standard14Fonts.FontName.HELVETICA_BOLD), request.getMessages());
                switch (request.getScope()) {
                    case MONTH -> pages.drawMonth(printed(request.getMonth(), request), request);
                    case YEAR -> pages.drawYear(printedYear(request), request);
                }
            }
            document.save(output);
        }
    }

    /**
     * Writes the document to a file safely, as {@link ExportFiles#write} describes.
     *
     * @param destination     the PDF file to write, in an existing folder
     * @param replaceExisting true if the user agreed to replace an existing file
     * @return the published document, and whether its temporary file was left behind
     * @throws IOException if the document cannot be written; nothing is published, and an existing
     *                     file is left unchanged
     */
    public ExportFiles.Publication export(CalendarExportRequest request, Path destination, boolean replaceExisting)
            throws IOException {
        Objects.requireNonNull(request, "Request must not be null.");
        return ExportFiles.write(destination, replaceExisting, output -> writeTo(request, output));
    }

    private static List<PrintedMonth> printedYear(CalendarExportRequest request) {
        List<PrintedMonth> months = new ArrayList<>(Month.values().length);
        for (Month month : Month.values()) {
            months.add(printed(request.getYear().atMonth(month), request));
        }
        return months;
    }

    private static PrintedMonth printed(YearMonth month, CalendarExportRequest request) {
        return PrintedMonth.of(month, request.getSchedule().orElse(null), request.getOverlay(), request.getHorizon());
    }
}
