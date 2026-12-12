package com.github.lrsegura.hybridworkcalendar.ui;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.lang.System.Logger;
import java.lang.System.Logger.Level;
import java.net.URL;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Function;

import javax.imageio.ImageIO;
import javax.imageio.stream.MemoryCacheImageInputStream;

/**
 * Loads the application icon from the {@code ui/icons} resources, in every size the operating
 * system may choose from for the window decoration, the task bar or the window switcher.
 *
 * <p>The PNG files are rendered from the vector sources in the same folder ({@code app-icon.svg},
 * and {@code app-icon-16.svg} for 16 × 16); nothing is rendered or scaled at run time. The icon is
 * the same in every theme, so it is loaded once, when the window is created, and a theme change
 * never touches it.
 */
final class ApplicationIcons {

    /** Sizes, in pixels, of the square PNG files, from smallest to largest. */
    static final List<Integer> SIZES = List.of(16, 32, 48, 64, 128, 256, 512);

    /** Folder of the icon resources, relative to this class's package. */
    static final String FOLDER = "icons/";

    private static final Logger LOGGER = System.getLogger(ApplicationIcons.class.getName());

    private ApplicationIcons() {
    }

    /** Returns the file name of the PNG file of one size, for example {@code app-icon-32.png}. */
    static String fileName(int size) {
        return "app-icon-" + size + ".png";
    }

    /**
     * Loads the icon in every available size from the classpath, which works the same from the
     * compiled classes and from the JAR.
     *
     * @return the images from smallest to largest, without the sizes that are missing or cannot
     *         be read (each one is logged as a warning); empty if none can be loaded, which leaves
     *         the platform's default icon
     */
    static List<BufferedImage> load() {
        return load(fileName -> ApplicationIcons.class.getResource(FOLDER + fileName));
    }

    /**
     * Loads the icon in every available size.
     *
     * @param locator finds a PNG file by its {@linkplain #fileName(int) file name}, or returns
     *                null if it does not exist; tests use it to simulate missing or invalid files
     */
    static List<BufferedImage> load(Function<String, URL> locator) {
        List<BufferedImage> images = new ArrayList<>();
        for (int size : SIZES) {
            read(locator, fileName(size)).ifPresent(images::add);
        }
        if (images.isEmpty()) {
            LOGGER.log(Level.WARNING, "No application icon could be loaded; the platform's default icon is used.");
        }
        return List.copyOf(images);
    }

    private static Optional<BufferedImage> read(Function<String, URL> locator, String fileName) {
        URL resource = locator.apply(fileName);
        if (resource == null) {
            LOGGER.log(Level.WARNING, "The application icon " + fileName + " is missing.");
            return Optional.empty();
        }
        // A memory cache keeps ImageIO from writing a temporary cache file for each image.
        try (InputStream input = resource.openStream()) {
            BufferedImage image = ImageIO.read(new MemoryCacheImageInputStream(input));
            if (image == null) {
                LOGGER.log(Level.WARNING, "The application icon " + fileName + " is not a readable image.");
            }
            return Optional.ofNullable(image);
        } catch (IOException exception) {
            LOGGER.log(Level.WARNING, "The application icon " + fileName + " could not be read.", exception);
            return Optional.empty();
        }
    }
}
