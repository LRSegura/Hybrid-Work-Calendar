package com.github.lrsegura.hybridworkcalendar.export;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;

import org.apache.fontbox.FontBoxFont;
import org.apache.fontbox.ttf.TTFParser;
import org.apache.fontbox.ttf.TrueTypeFont;
import org.apache.pdfbox.io.RandomAccessReadBuffer;
import org.apache.pdfbox.pdmodel.font.CIDFontMapping;
import org.apache.pdfbox.pdmodel.font.FontMapper;
import org.apache.pdfbox.pdmodel.font.FontMapping;
import org.apache.pdfbox.pdmodel.font.FontMappers;
import org.apache.pdfbox.pdmodel.font.PDCIDSystemInfo;
import org.apache.pdfbox.pdmodel.font.PDFontDescriptor;
import org.apache.pdfbox.pdmodel.font.PDType1Font;

/**
 * Font mapper that never looks at the fonts installed on the system.
 *
 * <p>The documents use the standard Helvetica fonts, which are not embedded: their metrics come
 * with PDFBox, and every PDF reader provides them. PDFBox still asks its font mapper for a
 * substitute font program whenever such a font is created. Its default mapper then scans every
 * font installed on the system, which takes seconds, and writes a cache file to the user's home
 * folder: an export would write outside the chosen file. This mapper answers with Liberation Sans,
 * a Helvetica-compatible font that PDFBox bundles, so an export reads nothing from the system
 * fonts and writes nothing but the chosen file. The substitute is only used to draw a document on
 * screen, which the application never does; tests that render pages use it too.
 */
final class BundledFontMapper implements FontMapper {

    /** Liberation Sans, under the SIL Open Font License as described in PDFBox's license file. */
    private static final String FONT_RESOURCE = "/org/apache/pdfbox/resources/ttf/LiberationSans-Regular.ttf";

    private static boolean installed;

    private final TrueTypeFont font;

    private BundledFontMapper(TrueTypeFont font) {
        this.font = font;
    }

    /**
     * Makes this the font mapper of PDFBox, which has a single one for the whole application. It
     * is installed once, before the first document is created.
     *
     * @throws UncheckedIOException if the bundled font cannot be read
     */
    static synchronized void install() {
        if (!installed) {
            FontMappers.set(new BundledFontMapper(readFont()));
            installed = true;
        }
    }

    private static TrueTypeFont readFont() {
        try (InputStream input = PDType1Font.class.getResourceAsStream(FONT_RESOURCE)) {
            if (input == null) {
                throw new IOException("PDFBox does not bundle " + FONT_RESOURCE + ".");
            }
            return new TTFParser().parse(new RandomAccessReadBuffer(input));
        } catch (IOException exception) {
            throw new UncheckedIOException("The font for PDF documents could not be read.", exception);
        }
    }

    // Each mapping is reported as an exact match, not a fallback, so PDFBox logs no warning.

    @Override
    public FontMapping<TrueTypeFont> getTrueTypeFont(String baseFont, PDFontDescriptor fontDescriptor) {
        return new FontMapping<>(font, false);
    }

    @Override
    public FontMapping<FontBoxFont> getFontBoxFont(String baseFont, PDFontDescriptor fontDescriptor) {
        return new FontMapping<>(font, false);
    }

    @Override
    public CIDFontMapping getCIDFont(String baseFont, PDFontDescriptor fontDescriptor, PDCIDSystemInfo cidSystemInfo) {
        return new CIDFontMapping(null, font, false);
    }
}
