package com.github.lrsegura.hybridworkcalendar.ui;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.net.MalformedURLException;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

import javax.imageio.ImageIO;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.ParserConfigurationException;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.FieldSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NamedNodeMap;
import org.w3c.dom.NodeList;
import org.xml.sax.SAXException;

/**
 * The application icon resources and their loading for the main window. No window is created:
 * everything runs headless.
 */
class ApplicationIconsTest {

    private static final String ICON_FOLDER = "/com/github/lrsegura/hybridworkcalendar/ui/icons/";
    private static final List<Integer> SIZES = ApplicationIcons.SIZES;

    /** Palette of the design (SVG sources). */
    private static final int BACKGROUND = 0x263548;
    private static final int CALENDAR = 0xF8FAFC;
    private static final int HEADER = 0x64748B;
    private static final int REMOTE = 0x48A879;
    private static final int ON_SITE = 0xDB9147;
    private static final int SYMBOL = 0xFFFFFF;

    // ---- Resources -------------------------------------------------------------------------

    @Test
    @DisplayName("Every size from 16 to 512 pixels is declared")
    void declaresEveryRequiredSize() {
        assertEquals(List.of(16, 32, 48, 64, 128, 256, 512), SIZES);
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = {"app-icon.svg", "app-icon-16.svg", "app-icon-16.png", "app-icon-32.png",
            "app-icon-48.png", "app-icon-64.png", "app-icon-128.png", "app-icon-256.png", "app-icon-512.png"})
    @DisplayName("Every icon resource is on the classpath")
    void resourceExists(String fileName) {
        assertNotNull(ApplicationIconsTest.class.getResource(ICON_FOLDER + fileName), fileName);
    }

    @ParameterizedTest(name = "{0} px")
    @FieldSource("SIZES")
    @DisplayName("Each PNG file loads from the classpath with its declared square size")
    void pngHasDeclaredSize(int size) throws IOException {
        BufferedImage image = readResource(size);
        assertAll(
                () -> assertEquals(size, image.getWidth(), "width"),
                () -> assertEquals(size, image.getHeight(), "height"));
    }

    @ParameterizedTest(name = "{0} px")
    @FieldSource("SIZES")
    @DisplayName("Each PNG file has an alpha channel and transparent corners")
    void pngIsTransparentOutsideTheTile(int size) throws IOException {
        BufferedImage image = readResource(size);
        int last = size - 1;
        assertAll(
                () -> assertTrue(image.getColorModel().hasAlpha(), "alpha channel"),
                () -> assertEquals(0, alpha(image, 0, 0), "top left"),
                () -> assertEquals(0, alpha(image, last, 0), "top right"),
                () -> assertEquals(0, alpha(image, 0, last), "bottom left"),
                () -> assertEquals(0, alpha(image, last, last), "bottom right"),
                () -> assertEquals(255, alpha(image, size / 2, size / 2), "center"));
    }

    @ParameterizedTest(name = "{0} px")
    @ValueSource(ints = {32, 48, 64, 128, 256, 512})
    @DisplayName("The sizes rendered from the master SVG keep a transparent margin around the tile")
    void masterSizesHaveTransparentMargin(int size) throws IOException {
        BufferedImage image = readResource(size);
        // The tile starts 16 of 256 units in: the outer pixel row and column are empty.
        int middle = size / 2;
        int last = size - 1;
        assertAll(
                () -> assertEquals(0, alpha(image, middle, 0), "top"),
                () -> assertEquals(0, alpha(image, middle, last), "bottom"),
                () -> assertEquals(0, alpha(image, 0, middle), "left"),
                () -> assertEquals(0, alpha(image, last, middle), "right"));
    }

    @ParameterizedTest(name = "{0} px")
    @ValueSource(ints = {64, 128, 256, 512})
    @DisplayName("The sizes rendered from the master SVG use its palette in each area")
    void masterSizesUseThePalette(int size) throws IOException {
        BufferedImage image = readResource(size);
        // Points in the 256-unit grid of app-icon.svg, each inside one shape and away from edges.
        assertColors(image, size / 256.0, Map.of(
                new Point(28, 128), BACKGROUND,
                new Point(128, 112), CALENDAR,
                new Point(128, 80), HEADER,
                new Point(60, 160), REMOTE,
                new Point(76, 176), SYMBOL,
                new Point(140, 160), ON_SITE,
                new Point(148, 180), SYMBOL));
    }

    @Test
    @DisplayName("The 16-pixel version uses the same palette in each area")
    void smallVersionUsesThePalette() throws IOException {
        // Pixels of app-icon-16.svg, which is drawn one unit per pixel.
        assertColors(readResource(16), 1, Map.of(
                new Point(0, 8), BACKGROUND,
                new Point(8, 5), CALENDAR,
                new Point(8, 3), HEADER,
                new Point(1, 10), REMOTE,
                new Point(3, 11), SYMBOL,
                new Point(8, 10), ON_SITE,
                new Point(9, 9), SYMBOL));
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = {"app-icon.svg", "app-icon-16.svg"})
    @DisplayName("The SVG sources are square and self-contained")
    void svgSourceIsSquareAndSelfContained(String fileName) throws Exception {
        Element svg = parseSvg(fileName).getDocumentElement();
        String[] viewBox = svg.getAttribute("viewBox").trim().split("\\s+");
        List<String> forbidden = new ArrayList<>();
        collectExternalContent(svg, forbidden);
        assertAll(
                () -> assertEquals("svg", svg.getLocalName()),
                () -> assertEquals(4, viewBox.length, "viewBox"),
                () -> assertEquals(viewBox[2], viewBox[3], "square viewBox"),
                () -> assertEquals(List.of(), forbidden, "embedded images, text or external references"));
    }

    // ---- Loading ---------------------------------------------------------------------------

    @Test
    @DisplayName("The window receives every size, from smallest to largest")
    void loadsEverySizeForTheWindow() {
        List<BufferedImage> images = ApplicationIcons.load();
        assertEquals(SIZES, images.stream().map(BufferedImage::getWidth).toList());
    }

    @Test
    @DisplayName("Missing sizes are left out and the available ones are still used")
    void missingSizesAreLeftOut() {
        Set<String> available = Set.of(ApplicationIcons.fileName(16), ApplicationIcons.fileName(256));
        List<BufferedImage> images = ApplicationIcons.load(
                fileName -> available.contains(fileName) ? classpathResource(fileName) : null);
        assertEquals(List.of(16, 256), images.stream().map(BufferedImage::getWidth).toList());
    }

    @Test
    @DisplayName("Without any icon the list is empty, so the platform's default icon is used")
    void noIconLeavesThePlatformDefault() {
        assertEquals(List.of(), ApplicationIcons.load(fileName -> null));
    }

    @Test
    @DisplayName("Files that are not images, or cannot be read, are left out")
    void invalidFilesAreLeftOut(@TempDir Path folder) throws IOException {
        Files.copy(classpathResource(ApplicationIcons.fileName(32)).openStream(),
                folder.resolve(ApplicationIcons.fileName(32)));
        Files.writeString(folder.resolve(ApplicationIcons.fileName(48)), "not a PNG image");
        Files.write(folder.resolve(ApplicationIcons.fileName(64)), new byte[0]);
        // The other sizes point to files that do not exist, so opening them fails.
        List<BufferedImage> images = ApplicationIcons.load(fileName -> fileUrl(folder.resolve(fileName)));
        assertEquals(List.of(32), images.stream().map(BufferedImage::getWidth).toList());
    }

    @Test
    @DisplayName("The loaded list cannot be modified")
    void loadedListIsUnmodifiable() {
        List<BufferedImage> images = ApplicationIcons.load();
        assertFalse(images.isEmpty());
        assertThrows(UnsupportedOperationException.class, images::clear);
    }

    // ---- Support ---------------------------------------------------------------------------

    private record Point(int x, int y) {
    }

    private static BufferedImage readResource(int size) throws IOException {
        URL resource = classpathResource(ApplicationIcons.fileName(size));
        assertNotNull(resource, ApplicationIcons.fileName(size));
        BufferedImage image = ImageIO.read(resource);
        assertNotNull(image, "decodable " + ApplicationIcons.fileName(size));
        return image;
    }

    private static URL classpathResource(String fileName) {
        return ApplicationIconsTest.class.getResource(ICON_FOLDER + fileName);
    }

    private static URL fileUrl(Path file) {
        try {
            return file.toUri().toURL();
        } catch (MalformedURLException exception) {
            throw new UncheckedIOException(exception);
        }
    }

    private static int alpha(BufferedImage image, int x, int y) {
        return image.getRGB(x, y) >>> 24;
    }

    /** Checks that the pixel under each point, scaled to the image, has exactly that opaque color. */
    private static void assertColors(BufferedImage image, double scale, Map<Point, Integer> expected) {
        assertAll(expected.entrySet().stream().map(entry -> () -> {
            Point point = entry.getKey();
            int x = (int) (point.x() * scale);
            int y = (int) (point.y() * scale);
            assertEquals(String.format("#FF%06X", entry.getValue()), String.format("#%08X", image.getRGB(x, y)),
                    "pixel " + x + "," + y + " of " + image.getWidth() + " px");
        }));
    }

    private static Document parseSvg(String fileName)
            throws ParserConfigurationException, SAXException, IOException {
        DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
        factory.setNamespaceAware(true);
        // The sources declare no DTD; refusing one keeps the parser from resolving anything.
        factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
        try (InputStream input = classpathResource(fileName).openStream()) {
            return factory.newDocumentBuilder().parse(input);
        }
    }

    /** Collects raster images, text, scripts and links to other files anywhere in the document. */
    private static void collectExternalContent(Element element, List<String> found) {
        if (Set.of("image", "text", "foreignObject", "script", "style").contains(element.getLocalName())) {
            found.add("<" + element.getLocalName() + ">");
        }
        NamedNodeMap attributes = element.getAttributes();
        for (int index = 0; index < attributes.getLength(); index++) {
            String name = attributes.item(index).getLocalName();
            String value = attributes.item(index).getNodeValue();
            if ("href".equals(name) || value.contains("url(") || "font-family".equals(name)) {
                found.add(element.getLocalName() + "@" + name);
            }
        }
        NodeList children = element.getChildNodes();
        for (int index = 0; index < children.getLength(); index++) {
            if (children.item(index) instanceof Element child) {
                collectExternalContent(child, found);
            }
        }
    }
}
