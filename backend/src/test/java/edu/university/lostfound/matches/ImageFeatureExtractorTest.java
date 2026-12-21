package edu.university.lostfound.matches;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.AffineTransform;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Base64;
import java.util.Optional;

import javax.imageio.ImageIO;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ImageFeatureExtractorTest {

    // A tiny WebP photo of a watch, generated once so the test proves the WebP
    // reader on the classpath can decode real image bytes.
    private static final String WATCH_WEBP_BASE64 =
            "UklGRngDAABXRUJQVlA4IGwDAABwEwCdASpgAGAAPm0wk0WkIyGY7AQAQAbEs4BoECKvY3XVb6+1Puu2M+IDjE/wHgtdq8/F/veTL6H/8XuDfyL+g9Uj9qvYW/Vg4qFw1/Rg3KZoQn/29J2qFoC4+VtAl732fGjhHj3tycS6fu1OKKVfGdXw7T3eZHUPQW98FF7KHftvAzVmd4oqura2rCh+C6ffQf9S8RhhAw72Ql2oZ6mcOQvSgAD++fEC5P0su42OKeHwZ/2xAye3MRpK1/FqUP9Tj7Dv60XrE0nkBcJNkpfI0N4japwYo3IldcOgP9zku7a5ernz5T51JeFu1QZMJiVYAU9o8kgTF8qdALHlPKTWrNz6oKxMTROkSwspmuEf0SItgbEo7Qb9Fvc/zroj49f/JN34u9l5Kgu/D1cPTi+2JkUBh00/scYUpYr/dEMOOOgA5+wlmYoiPX768o3lo+K2C8pnk+rxgPj20FNjglWFJt11FkA6e1Effps1UhEH78377ZbRtraCOIshty4lGDY5mYxZwbNlKdhufGo6dlwZtkh4Ltm+P17uQ3lJ9fL/4mP820sZYBqthquvgfdIjOKKgmCH7lQ2f/+kYj3sBBuSR7wRhiVOozIp4JvUbBIP39NoRbwCM63xckPBQcMfk987kxVY/jtJwr31kZorvdVLAzhT4/7f/8A7PYCggGTXome2wMsQ5/On/Z9iG0Oi8lxKv7HfFZSbAMnTnj+8RHIyBQn9/88v9Xi/vnLJVUdROFtGeh/n/oyTslXZYDcP8rjgk+Hw1sZrPqT6+q7CM2rFCH1D3Fu85ZcDn/1jv+0+nviktehghMrwyDOq4S5r3Cuq8CIWCz6UPFSjl24iN5UnHBxVpdjbJxkattNX73E1K2sf/RaGYgnqVAIi0I4b5QnFm+rZG9wRWoMqfkpUbX09t0v5366XEeCBadBh+PxuCm30iHaBlpjdBsfUQZc0hoin9DmaUegvIGfSU3yzUlT9rjHbH3tHNZ8ZPlvNn9oMVJ1GLy3/rxvIBj1NMVr9dy4iH+4Y3ThOj7rus98fFAKV6d/Zujw8g//8MTmhvPMzwpjHC1niiX4MUtDMOu7vpg0o2Ik33Fv9o4O6FrMP91EHyvliakc0n6JP6Pqs3J26Vh0p5PABDG3hu28WvQ6xKUU7Z4USRjNl3VAAAAA=";

    private final ImageFeatureExtractor extractor = new ImageFeatureExtractor();

    @Test
    void identicalPhotosProduceAFullVisualSimilarity() {
        BufferedImage photo = watchPhoto(320, 240, 0.0, 1.0, new Color(236, 231, 222));
        ImageFeatureExtractor.VisualFeature left = extractor.extract(photo);
        ImageFeatureExtractor.VisualFeature right = extractor.extract(copy(photo));

        double similarity = extractor.similarity(left, right);
        assertTrue(similarity >= 0.99, "Identical photos should be nearly identical: " + similarity);
    }

    @Test
    void jpegCompressionAndDifferentResolutionKeepTheSameWatchSimilar() throws IOException {
        BufferedImage photo = watchPhoto(320, 240, 0.0, 1.0, new Color(236, 231, 222));
        BufferedImage smaller = copy(photo);
        BufferedImage resized = new BufferedImage(160, 120, BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = resized.createGraphics();
        try {
            graphics.setRenderingHint(
                    RenderingHints.KEY_INTERPOLATION,
                    RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            graphics.drawImage(smaller, 0, 0, 160, 120, null);
        } finally {
            graphics.dispose();
        }
        byte[] jpeg = jpegBytes(photo);
        BufferedImage decodedJpeg = ImageIO.read(new ByteArrayInputStream(jpeg));

        double similarity = extractor.similarity(
                extractor.extract(photo),
                extractor.extract(decodedJpeg));
        double resizedSimilarity = extractor.similarity(
                extractor.extract(photo),
                extractor.extract(resized));

        assertTrue(similarity >= 0.90, "JPEG compression should not hide the same photo: " + similarity);
        assertTrue(resizedSimilarity >= 0.80, "A smaller copy should still look similar: " + resizedSimilarity);
    }

    @Test
    void rotatedDimmerPhotoWithDifferentBackgroundStillLooksRelated() {
        BufferedImage original = watchPhoto(320, 240, 0.0, 1.0, new Color(236, 231, 222));
        BufferedImage anotherPhoto = watchPhoto(320, 240, 14.0, 0.72, new Color(104, 78, 58));
        BufferedImage unrelated = waterBottlePhoto(320, 240);

        ImageFeatureExtractor.VisualFeature originalFeature = extractor.extract(original);
        double sameWatch = extractor.similarity(
                originalFeature,
                extractor.extract(anotherPhoto));
        double differentObject = extractor.similarity(
                originalFeature,
                extractor.extract(unrelated));

        assertTrue(sameWatch >= 0.65, "A rotated, dimmer photo of the same watch should still be related: " + sameWatch);
        assertTrue(differentObject < 0.50, "A water bottle should not look like a watch: " + differentObject);
        assertTrue(
                sameWatch > differentObject + 0.20,
                "The same watch should be clearly more similar than an unrelated object: "
                        + sameWatch + " vs " + differentObject);
    }

    @Test
    void brightnessChangesAndAReplacedBackgroundKeepUsefulStructure() {
        BufferedImage original = watchPhoto(320, 240, 0.0, 1.0, new Color(236, 231, 222));
        BufferedImage bright = watchPhoto(320, 240, 0.0, 1.35, new Color(255, 255, 255));
        BufferedImage dark = watchPhoto(320, 240, 0.0, 0.55, new Color(38, 38, 44));

        double brightSimilarity = extractor.similarity(
                extractor.extract(original),
                extractor.extract(bright));
        double darkSimilarity = extractor.similarity(
                extractor.extract(original),
                extractor.extract(dark));

        assertTrue(brightSimilarity >= 0.80, "Bright lighting should still keep the watch structure: " + brightSimilarity);
        assertTrue(darkSimilarity >= 0.50, "Low lighting should still keep useful watch structure: " + darkSimilarity);
    }

    @Test
    void aSimilarWatchWithDifferentColoursStaysCloserThanAnUnrelatedObject() {
        BufferedImage original = watchPhoto(320, 240, 0.0, 1.0, new Color(236, 231, 222));
        BufferedImage colouredWatch = watchPhoto(
                320, 240, -8.0, 0.9, new Color(214, 205, 190),
                new Color(150, 92, 48), new Color(66, 44, 32));
        BufferedImage unrelated = waterBottlePhoto(320, 240);

        ImageFeatureExtractor.VisualFeature originalFeature = extractor.extract(original);
        double sameStyle = extractor.similarity(originalFeature, extractor.extract(colouredWatch));
        double differentObject = extractor.similarity(originalFeature, extractor.extract(unrelated));

        assertTrue(sameStyle >= 0.60, "Another watch of the same style should still look plausible: " + sameStyle);
        assertTrue(
                sameStyle > differentObject + 0.15,
                "A brown-strap watch should be closer than a water bottle: " + sameStyle + " vs " + differentObject);
    }

    @Test
    void webpPhotosCanBeDecodedFromDiskAndCompared(@TempDir Path directory) throws IOException {
        byte[] webp = Base64.getDecoder().decode(WATCH_WEBP_BASE64);
        Path webpFile = directory.resolve("watch.webp");
        Files.write(webpFile, webp);

        BufferedImage decoded = ImageIO.read(new ByteArrayInputStream(webp));
        assertNotNull(decoded, "The WebP ImageIO plugin should decode the sample photo.");
        assertTrue(ImageIO.getImageReadersByFormatName("webp").hasNext());

        Optional<ImageFeatureExtractor.VisualFeature> fromDisk = extractor.extract(webpFile);
        assertTrue(fromDisk.isPresent(), "The extractor should read a WebP photo from disk.");
        ImageFeatureExtractor.VisualFeature feature = fromDisk.get();
        assertTrue(extractor.similarity(feature, feature) >= 0.99);
    }

    @Test
    void pngFileOnDiskMatchesInMemoryExtraction(@TempDir Path directory) throws IOException {
        BufferedImage photo = watchPhoto(320, 240, 0.0, 1.0, new Color(236, 231, 222));
        Path png = directory.resolve("watch.png");
        assertTrue(ImageIO.write(photo, "png", png.toFile()));

        Optional<ImageFeatureExtractor.VisualFeature> fromDisk = extractor.extract(png);
        assertTrue(fromDisk.isPresent());
        double similarity = extractor.similarity(extractor.extract(photo), fromDisk.get());
        assertTrue(similarity >= 0.99, "Decoding from disk should keep the same features: " + similarity);
    }

    @Test
    void unreadableAndCorruptFilesAreSkippedWithoutFailingTheMatch(@TempDir Path directory) throws IOException {
        Path notAnImage = directory.resolve("notes.txt");
        Files.writeString(notAnImage, "This is not a photo.", StandardCharsets.UTF_8);
        Path corruptPhoto = directory.resolve("broken.jpg");
        Files.write(corruptPhoto, new byte[] {(byte) 0xff, (byte) 0xd8, 0x00, 0x01, 0x02, 0x03});

        assertTrue(extractor.extract(notAnImage).isEmpty());
        assertTrue(extractor.extract(corruptPhoto).isEmpty());
        assertTrue(extractor.extract(directory.resolve("missing.jpg")).isEmpty());
    }

    @Test
    void imagesAboveThePixelLimitAreRejectedBeforeDecoding(@TempDir Path directory) throws IOException {
        BufferedImage photo = watchPhoto(300, 200, 0.0, 1.0, new Color(236, 231, 222));
        Path png = directory.resolve("large-dimensions.png");
        assertTrue(ImageIO.write(photo, "png", png.toFile()));

        ImageFeatureExtractor limited = new ImageFeatureExtractor(50_000L, 12_000);
        assertTrue(
                limited.extract(png).isEmpty(),
                "60,000 pixels must be rejected when the pixel limit is 50,000.");

        ImageFeatureExtractor allowed = new ImageFeatureExtractor(60_000L, 12_000);
        assertTrue(
                allowed.extract(png).isPresent(),
                "An image at the pixel limit should still be processed.");
    }

    @Test
    void imagesWithAnExtremeSideLengthAreRejected(@TempDir Path directory) throws IOException {
        BufferedImage photo = watchPhoto(320, 120, 0.0, 1.0, new Color(236, 231, 222));
        Path png = directory.resolve("wide.png");
        assertTrue(ImageIO.write(photo, "png", png.toFile()));

        assertTrue(new ImageFeatureExtractor(Long.MAX_VALUE, 300).extract(png).isEmpty());
        assertTrue(new ImageFeatureExtractor(Long.MAX_VALUE, 320).extract(png).isPresent());
    }

    @Test
    void decodeLimitsRejectInvalidDimensionsAndAllowLargePhonePhotos() {
        ImageFeatureExtractor defaults = new ImageFeatureExtractor();
        assertTrue(defaults.withinDecodeLimits(4000, 3000));
        assertTrue(defaults.withinDecodeLimits(6000, 6000));
        assertFalse(defaults.withinDecodeLimits(6001, 6000));
        assertFalse(defaults.withinDecodeLimits(12001, 1));
        assertFalse(defaults.withinDecodeLimits(0, 100));
        assertFalse(defaults.withinDecodeLimits(100, -1));
    }

    private BufferedImage copy(BufferedImage source) {
        BufferedImage copy = new BufferedImage(source.getWidth(), source.getHeight(), BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = copy.createGraphics();
        try {
            graphics.drawImage(source, 0, 0, null);
        } finally {
            graphics.dispose();
        }
        return copy;
    }

    private byte[] jpegBytes(BufferedImage image) throws IOException {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        assertTrue(ImageIO.write(image, "jpg", output));
        return output.toByteArray();
    }

    private BufferedImage watchPhoto(int width, int height, double rotationDegrees, double brightness, Color background) {
        return watchPhoto(
                width, height, rotationDegrees, brightness, background,
                new Color(188, 190, 198), new Color(32, 31, 38));
    }

    private BufferedImage watchPhoto(
            int width,
            int height,
            double rotationDegrees,
            double brightness,
            Color background,
            Color caseColor,
            Color strapColor) {
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = image.createGraphics();
        try {
            graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            graphics.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
            graphics.setColor(scale(background, brightness));
            graphics.fillRect(0, 0, width, height);

            AffineTransform originalTransform = graphics.getTransform();
            graphics.translate(width / 2.0, height / 2.0);
            graphics.rotate(Math.toRadians(rotationDegrees));
            double scale = rotationDegrees == 0.0 ? 1.0 : 0.88;
            graphics.scale(scale, scale);
            graphics.translate(-width / 2.0, -height / 2.0);

            int centerX = width / 2;
            int centerY = height / 2;
            int strapWidth = (int) (width * 0.13);
            int strapTop = (int) (height * 0.04);
            int strapBottom = (int) (height * 0.96);
            graphics.setColor(scale(strapColor, brightness));
            graphics.fillRoundRect(
                    centerX - strapWidth / 2,
                    strapTop,
                    strapWidth,
                    strapBottom - strapTop,
                    strapWidth / 2,
                    strapWidth / 2);
            graphics.setColor(scale(blend(strapColor, Color.WHITE, 0.25), brightness));
            for (int notch = strapTop + 14; notch < strapBottom - 14; notch += 13) {
                graphics.fillRect(centerX - strapWidth / 2 + 4, notch, strapWidth - 8, 2);
            }

            int caseSize = (int) (Math.min(width, height) * 0.52);
            int caseX = centerX - caseSize / 2;
            int caseY = centerY - caseSize / 2;
            graphics.setColor(scale(caseColor, brightness));
            graphics.fillOval(caseX, caseY, caseSize, caseSize);
            graphics.setColor(scale(blend(caseColor, Color.BLACK, 0.30), brightness));
            graphics.setStroke(new BasicStroke(Math.max(2f, caseSize * 0.045f)));
            graphics.drawOval(caseX + 3, caseY + 3, caseSize - 6, caseSize - 6);

            int dialInset = (int) (caseSize * 0.12);
            int dialSize = caseSize - dialInset * 2;
            graphics.setColor(scale(new Color(16, 24, 38), brightness));
            graphics.fillOval(caseX + dialInset, caseY + dialInset, dialSize, dialSize);

            graphics.setColor(scale(new Color(236, 236, 240), brightness));
            graphics.setStroke(new BasicStroke(Math.max(1.5f, caseSize * 0.025f)));
            for (int tick = 0; tick < 12; tick++) {
                double angle = Math.toRadians(tick * 30.0);
                int outer = (int) (dialSize * 0.42);
                int inner = (int) (dialSize * 0.34);
                int tickX1 = centerX + (int) (Math.sin(angle) * inner);
                int tickY1 = centerY - (int) (Math.cos(angle) * inner);
                int tickX2 = centerX + (int) (Math.sin(angle) * outer);
                int tickY2 = centerY - (int) (Math.cos(angle) * outer);
                graphics.drawLine(tickX1, tickY1, tickX2, tickY2);
            }
            graphics.setStroke(new BasicStroke(Math.max(2f, caseSize * 0.035f), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            graphics.drawLine(centerX, centerY, centerX - (int) (dialSize * 0.04), centerY - (int) (dialSize * 0.26));
            graphics.drawLine(centerX, centerY, centerX + (int) (dialSize * 0.20), centerY + (int) (dialSize * 0.10));
            graphics.setColor(scale(new Color(196, 62, 58), brightness));
            graphics.setStroke(new BasicStroke(Math.max(1.5f, caseSize * 0.018f)));
            graphics.drawLine(centerX, centerY, centerX + (int) (dialSize * 0.12), centerY - (int) (dialSize * 0.30));
            graphics.setColor(scale(new Color(210, 212, 220), brightness));
            graphics.fillOval(centerX - 3, centerY - 3, 6, 6);
            graphics.setTransform(originalTransform);
        } finally {
            graphics.dispose();
        }
        return image;
    }

    private BufferedImage waterBottlePhoto(int width, int height) {
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = image.createGraphics();
        try {
            graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            graphics.setColor(new Color(242, 239, 232));
            graphics.fillRect(0, 0, width, height);
            int bottleWidth = (int) (width * 0.30);
            int bottleHeight = (int) (height * 0.68);
            int bottleX = width / 2 - bottleWidth / 2;
            int bottleY = height / 2 - bottleHeight / 2 + 12;
            graphics.setColor(new Color(46, 108, 186));
            graphics.fillRoundRect(bottleX, bottleY, bottleWidth, bottleHeight, bottleWidth / 3, bottleWidth / 3);
            graphics.setColor(new Color(188, 196, 204));
            graphics.fillRoundRect(
                    bottleX + bottleWidth / 4,
                    bottleY - (int) (height * 0.12),
                    bottleWidth / 2,
                    (int) (height * 0.14),
                    10,
                    10);
            graphics.setColor(new Color(238, 238, 232));
            graphics.fillRect(bottleX + 6, bottleY + (int) (bottleHeight * 0.35), bottleWidth - 12, (int) (bottleHeight * 0.22));
            graphics.setColor(new Color(60, 92, 130));
            graphics.setStroke(new BasicStroke(2f));
            for (int line = 0; line < 3; line++) {
                graphics.drawLine(
                        bottleX + 12,
                        bottleY + (int) (bottleHeight * 0.40) + line * 8,
                        bottleX + bottleWidth - 12,
                        bottleY + (int) (bottleHeight * 0.40) + line * 8);
            }
        } finally {
            graphics.dispose();
        }
        return image;
    }

    private Color blend(Color first, Color second, double secondShare) {
        double firstShare = 1.0 - secondShare;
        return new Color(
                clamp((int) Math.round(first.getRed() * firstShare + second.getRed() * secondShare)),
                clamp((int) Math.round(first.getGreen() * firstShare + second.getGreen() * secondShare)),
                clamp((int) Math.round(first.getBlue() * firstShare + second.getBlue() * secondShare)));
    }

    private Color scale(Color color, double brightness) {
        return new Color(
                clamp((int) Math.round(color.getRed() * brightness)),
                clamp((int) Math.round(color.getGreen() * brightness)),
                clamp((int) Math.round(color.getBlue() * brightness)));
    }

    private int clamp(int value) {
        return Math.max(0, Math.min(255, value));
    }
}
