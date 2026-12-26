package com.github.lrsegura.hybridworkcalendar.export;

import java.io.IOException;

import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.font.PDFont;

import com.github.lrsegura.hybridworkcalendar.export.PdfStyle.Rgb;

/**
 * Draws vector shapes and real text on one page, measuring from the top-left corner as the
 * layouts do; PDF itself measures from the bottom-left corner. Text is never rasterized, so it
 * stays selectable and searchable.
 */
final class PdfCanvas {

    private final PDPageContentStream stream;
    private final float pageHeight;

    PdfCanvas(PDPageContentStream stream, float pageHeight) {
        this.stream = stream;
        this.pageHeight = pageHeight;
    }

    /** A rectangle measured from the top-left corner of the page. */
    record Box(float x, float y, float width, float height) {

        float right() {
            return x + width;
        }

        float bottom() {
            return y + height;
        }
    }

    void fill(Box box, Rgb color) throws IOException {
        stream.setNonStrokingColor(color.red(), color.green(), color.blue());
        stream.addRect(box.x(), pageHeight - box.bottom(), box.width(), box.height());
        stream.fill();
    }

    /** Outlines a box; the line is centered on its edges, like the cell borders of the window. */
    void outline(Box box, Rgb color, float lineWidth) throws IOException {
        stream.setStrokingColor(color.red(), color.green(), color.blue());
        stream.setLineWidth(lineWidth);
        stream.addRect(box.x(), pageHeight - box.bottom(), box.width(), box.height());
        stream.stroke();
    }

    /** Fills the diamond that touches the middle of each side of a box. */
    void fillDiamond(Box box, Rgb color) throws IOException {
        stream.setNonStrokingColor(color.red(), color.green(), color.blue());
        float middleX = box.x() + box.width() / 2;
        float middleY = pageHeight - (box.y() + box.height() / 2);
        stream.moveTo(middleX, pageHeight - box.y());
        stream.lineTo(box.right(), middleY);
        stream.lineTo(middleX, pageHeight - box.bottom());
        stream.lineTo(box.x(), middleY);
        stream.closePath();
        stream.fill();
    }

    /**
     * Writes one line of text.
     *
     * @param x        left edge of the text
     * @param baseline baseline, measured from the top of the page
     */
    void text(String text, PDFont font, float size, Rgb color, float x, float baseline) throws IOException {
        stream.beginText();
        stream.setFont(font, size);
        stream.setNonStrokingColor(color.red(), color.green(), color.blue());
        stream.newLineAtOffset(x, pageHeight - baseline);
        stream.showText(text);
        stream.endText();
    }

    void textEndingAt(String text, PDFont font, float size, Rgb color, float right, float baseline) throws IOException {
        text(text, font, size, color, right - width(text, font, size), baseline);
    }

    void textCenteredIn(Box box, String text, PDFont font, float size, Rgb color, float baseline) throws IOException {
        text(text, font, size, color, box.x() + (box.width() - width(text, font, size)) / 2, baseline);
    }

    /** Width of a line of text, from the font metrics. */
    static float width(String text, PDFont font, float size) throws IOException {
        return font.getStringWidth(text) / 1000f * size;
    }

    /** Height of the capital letters and digits above the baseline. */
    static float capHeight(PDFont font, float size) {
        return font.getFontDescriptor().getCapHeight() / 1000f * size;
    }

    /** Baseline that centers digits and capitals vertically in a box. */
    static float centeredBaseline(Box box, PDFont font, float size) {
        return box.y() + (box.height() + capHeight(font, size)) / 2;
    }
}
