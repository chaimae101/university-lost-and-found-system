package edu.university.lostfound.matches;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import javax.imageio.ImageIO;

import edu.university.lostfound.reports.ReportImageOrigin;
import edu.university.lostfound.reports.ReportImageStorage;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.mock.web.MockMultipartFile;

class ImageFeatureServiceTest {

    @TempDir
    Path directory;

    private ReportImageStorage storage;
    private ImageFeatureExtractor extractor;

    @BeforeEach
    void setUp() {
        storage = new ReportImageStorage(directory.toString());
        extractor = spy(new ImageFeatureExtractor());
    }

    @Test
    void cachesSuccessfullyExtractedFeaturesAndReusesThem() {
        ImageFeatureService service = new ImageFeatureService(storage, extractor, 8);
        MatchingImage image = store(png(64, 64, Color.BLUE));

        assertTrue(service.compare(List.of(image), List.of(image)).compared());
        assertTrue(service.compare(List.of(image), List.of(image)).compared());

        assertEquals(1, service.cachedFeatureCount());
        verify(extractor, times(1)).extract(any(Path.class));
    }

    @Test
    void doesNotCacheUnreadableFilesSoTheyAreRetriedOnceAvailable() throws IOException {
        ImageFeatureService service = new ImageFeatureService(storage, extractor, 8);
        String objectKey = "0123456789abcdef0123456789abcdef";
        MatchingImage pending = new MatchingImage(objectKey, "pending-sha", ReportImageOrigin.USER_UPLOAD);

        assertFalse(service.compare(List.of(pending), List.of(pending)).compared());
        assertEquals(0, service.cachedFeatureCount());

        Files.write(directory.resolve(objectKey), png(64, 64, Color.RED));

        assertTrue(service.compare(List.of(pending), List.of(pending)).compared());
        assertEquals(1, service.cachedFeatureCount());
    }

    @Test
    void doesNotCacheImagesThatFailToDecode() {
        ImageFeatureService service = new ImageFeatureService(storage, extractor, 8);
        byte[] corruptPng = new byte[] {
                (byte) 0x89, 'P', 'N', 'G', 0x0d, 0x0a, 0x1a, 0x0a, 0x00, 0x00, 0x00, 0x00
        };
        MatchingImage broken = store(corruptPng);

        assertFalse(service.compare(List.of(broken), List.of(broken)).compared());
        assertFalse(service.compare(List.of(broken), List.of(broken)).compared());

        assertEquals(0, service.cachedFeatureCount());
        // Every comparison retries both sides because failures are not cached.
        verify(extractor, times(4)).extract(any(Path.class));
    }

    @Test
    void boundsTheFeatureCacheAndEvictsTheLeastRecentlyUsedPhoto() {
        ImageFeatureService service = new ImageFeatureService(storage, extractor, 2);
        MatchingImage red = store(png(48, 48, Color.RED));
        MatchingImage green = store(png(48, 48, Color.GREEN));
        MatchingImage blue = store(png(48, 48, Color.BLUE));

        service.compare(List.of(red), List.of(red));
        service.compare(List.of(green), List.of(green));
        service.compare(List.of(blue), List.of(blue));
        assertEquals(2, service.cachedFeatureCount());

        // Red was the least recently used entry and must be extracted again.
        service.compare(List.of(red), List.of(red));
        verify(extractor, times(4)).extract(any(Path.class));
        assertEquals(2, service.cachedFeatureCount());
    }

    @Test
    void ignoresDefaultPlaceholdersAndCapsDuplicateUploads() {
        ImageFeatureService service = new ImageFeatureService(storage, extractor, 8);
        MatchingImage placeholder = new MatchingImage(
                "ffffffffffffffffffffffffffffffff", "placeholder-sha", ReportImageOrigin.DEFAULT);

        VisualComparison placeholders = service.compare(List.of(placeholder), List.of(placeholder));
        assertFalse(placeholders.compared());
        assertEquals(0, service.cachedFeatureCount());

        byte[] photo = png(64, 64, Color.ORANGE);
        MatchingImage left = store(photo);
        MatchingImage right = store(photo);
        VisualComparison duplicate = service.compare(List.of(left), List.of(right));
        assertTrue(duplicate.compared());
        assertTrue(duplicate.duplicateUpload());
        assertTrue(
                duplicate.similarity() <= ImageFeatureService.DUPLICATE_UPLOAD_SIMILARITY_CAP + 1e-9,
                "Duplicate uploads must be capped: " + duplicate.similarity());
    }

    private MatchingImage store(byte[] bytes) {
        ReportImageStorage.StoredFile file = storage.store(
                new MockMultipartFile("file", "photo.png", "image/png", bytes));
        return new MatchingImage(file.objectKey(), file.sha256Hex(), ReportImageOrigin.USER_UPLOAD);
    }

    private byte[] png(int width, int height, Color color) {
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = image.createGraphics();
        try {
            graphics.setColor(color);
            graphics.fillRect(0, 0, width, height);
            graphics.setColor(Color.WHITE);
            graphics.fillOval(width / 4, height / 4, width / 2, height / 2);
        } finally {
            graphics.dispose();
        }
        try {
            ByteArrayOutputStream output = new ByteArrayOutputStream();
            assertTrue(ImageIO.write(image, "png", output));
            return output.toByteArray();
        } catch (IOException exception) {
            throw new IllegalStateException("Could not encode test PNG.", exception);
        }
    }
}
