package com.github.lrsegura.hybridworkcalendar.export;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.pdfbox.text.TextPosition;

/**
 * Reads the text of a PDF document as PDFBox extracts it, with the font, size and position of each
 * piece of text, so that tests check what a reader of the document finds, and where. The size is
 * the one the text was set in; the documents draw text unscaled, so it is the size in points.
 */
final class PdfWords {

    /**
     * One piece of text drawn at once, such as a day number or a label.
     *
     * @param x        left edge, in points from the left of the page
     * @param baseline baseline, in points from the top of the page
     */
    record Word(String text, float x, float baseline, float width, float size, boolean bold) {

        float right() {
            return x + width;
        }

        float centerX() {
            return x + width / 2;
        }
    }

    private PdfWords() {
    }

    /** The text of the first page, in the order it was drawn. */
    static List<Word> of(PDDocument document) throws IOException {
        Collector collector = new Collector();
        collector.setStartPage(1);
        collector.setEndPage(1);
        collector.getText(document);
        collector.finishWord();
        return collector.words;
    }

    static List<Word> matching(List<Word> words, Predicate<Word> condition) {
        return words.stream().filter(condition).toList();
    }

    /** Groups consecutive glyphs of the same font, size and line into words. */
    private static final class Collector extends PDFTextStripper {

        private final List<Word> words = new ArrayList<>();
        private final StringBuilder text = new StringBuilder();
        private TextPosition first;
        private TextPosition last;

        Collector() throws IOException {
        }

        @Override
        protected void processTextPosition(TextPosition position) {
            if (last != null && !continues(position)) {
                finishWord();
            }
            if (first == null) {
                first = position;
            }
            text.append(position.getUnicode());
            last = position;
        }

        private boolean continues(TextPosition position) {
            return position.getFont().getName().equals(last.getFont().getName())
                    && position.getFontSize() == last.getFontSize()
                    && Math.abs(position.getYDirAdj() - last.getYDirAdj()) < 0.01f
                    && position.getXDirAdj() >= last.getXDirAdj()
                    && position.getXDirAdj() - (last.getXDirAdj() + last.getWidthDirAdj()) < 0.3f * last.getFontSize();
        }

        void finishWord() {
            if (first != null) {
                words.add(new Word(text.toString().strip(), first.getXDirAdj(), first.getYDirAdj(),
                        last.getXDirAdj() + last.getWidthDirAdj() - first.getXDirAdj(), first.getFontSize(),
                        first.getFont().getName().contains("Bold")));
            }
            text.setLength(0);
            first = null;
            last = null;
        }
    }
}
