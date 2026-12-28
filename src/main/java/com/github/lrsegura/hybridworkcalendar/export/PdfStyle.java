package com.github.lrsegura.hybridworkcalendar.export;

import org.apache.pdfbox.pdmodel.common.PDRectangle;

/**
 * The print design of the exported documents, in one place: page, margins, colors and type sizes.
 * It is fixed, so a document looks the same whatever theme, scaling, font or window size the
 * application uses. The colors keep the meaning of the Light theme (green for remote, amber for
 * on-site, gray for non-working days) on a white page; the text says the same as the colors, so a
 * document printed in black and white loses nothing. Sizes are in PDF points (1/72 inch).
 */
final class PdfStyle {

    private static final float POINTS_PER_MILLIMETER = 72f / 25.4f;

    /** ISO A4 in landscape: 297 x 210 mm, wider than high, without relying on page rotation. */
    static final PDRectangle PAGE = new PDRectangle(PDRectangle.A4.getHeight(), PDRectangle.A4.getWidth());
    static final float MARGIN = 10 * POINTS_PER_MILLIMETER;

    static final Rgb TEXT = new Rgb(0x1F2937);
    static final Rgb SECONDARY_TEXT = new Rgb(0x4B5563);
    static final Rgb REMOTE = new Rgb(0xDDF2E4);
    static final Rgb ON_SITE = new Rgb(0xFFE7C2);
    static final Rgb NON_WORKING = new Rgb(0xEDF0F3);
    /** Monday to Friday before the current date: lighter than a non-working day, with a gray number. */
    static final Rgb PAST = new Rgb(0xF7F8FA);
    /** The marks of vacation days and days off, holidays (RF-17) and company days off (RF-22), as in the Light theme. */
    static final Rgb VACATION = new Rgb(0x7C3AED);
    static final Rgb HOLIDAY = new Rgb(0x0F766E);
    static final Rgb COMPANY_DAY = new Rgb(0xBE185D);
    static final Rgb CELL_BORDER = new Rgb(0xC9D1DB);
    static final Rgb BLANK = new Rgb(0xFFFFFF);
    static final float BORDER_WIDTH = 0.6f;

    // Header and legend, shared by both documents.
    static final float APPLICATION_NAME_SIZE = 11;
    static final float LEGEND_SIZE = 9.5f;
    static final float LEGEND_SWATCH_WIDTH = 16;
    static final float LEGEND_SWATCH_HEIGHT = 11;
    static final float LEGEND_ROW_GAP = 5;

    // Monthly document.
    static final float MONTH_TITLE_SIZE = 22;
    static final float MONTH_DESCRIPTION_SIZE = 10.5f;
    static final float MONTH_WEEKDAY_SIZE = 11;
    static final float MONTH_DAY_NUMBER_SIZE = 16;
    static final float MONTH_MODE_LABEL_SIZE = 10;
    static final float MONTH_CELL_GAP = 3;
    static final float MONTH_CELL_PADDING = 7;

    static final float MONTH_STRIP_WIDTH = 3.5f;
    static final float MONTH_HOLIDAY_SIZE = 7;

    // Annual document.
    static final float YEAR_TITLE_SIZE = 20;
    static final float YEAR_DESCRIPTION_SIZE = 9.5f;
    static final float YEAR_MONTH_NAME_SIZE = 11;
    static final float YEAR_WEEKDAY_SIZE = 8;
    static final float YEAR_DAY_NUMBER_SIZE = 9.5f;
    static final float YEAR_MODE_MARK_SIZE = 8;
    static final float YEAR_STRIP_HEIGHT = 2.2f;
    static final float YEAR_HOLIDAY_SIZE = 4.5f;
    static final float YEAR_CELL_GAP = 1.5f;
    static final float YEAR_CELL_PADDING = 2.5f;
    static final float YEAR_MONTH_HORIZONTAL_GAP = 16;
    static final float YEAR_MONTH_VERTICAL_GAP = 12;

    /** Smallest size a description line may be reduced to so that it fits the page width. */
    static final float MINIMUM_DESCRIPTION_SIZE = 8;

    private PdfStyle() {
    }

    /** A color as 0xRRGGBB, with the 0-1 components PDF content streams expect. */
    record Rgb(int value) {

        float red() {
            return ((value >> 16) & 0xFF) / 255f;
        }

        float green() {
            return ((value >> 8) & 0xFF) / 255f;
        }

        float blue() {
            return (value & 0xFF) / 255f;
        }
    }
}
