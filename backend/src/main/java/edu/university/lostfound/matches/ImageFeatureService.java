package edu.university.lostfound.matches;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import edu.university.lostfound.reports.ReportImageStorage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/**
 * Loads genuinely uploaded report photos, caches their extracted visual
 * features and compares the best-matching photo pair between two reports.
 *
 * <p>System default placeholders are never loaded. If the exact same uploaded
 * file appears on both reports, its visual similarity is capped and flagged as
 * a duplicate upload instead of being treated as independent photo evidence.
 *
 * <p>The feature cache is a small access-ordered LRU map. Files that cannot be
 * read or decoded are not cached, so a transient disk or decoder failure is
 * retried on the next comparison instead of disabling that photo forever.
 */
@Service
public class ImageFeatureService {

    public static final double DUPLICATE_UPLOAD_SIMILARITY_CAP = 0.50;
    static final int DEFAULT_MAX_CACHE_ENTRIES = 512;
    private static final Logger LOGGER = LoggerFactory.getLogger(ImageFeatureService.class);

    private final ReportImageStorage storage;
    private final ImageFeatureExtractor extractor;
    private final Map<String, ImageFeatureExtractor.VisualFeature> cache;

    public ImageFeatureService(
            ReportImageStorage storage,
            ImageFeatureExtractor extractor,
            @Value("${app.matching.image-cache-size:512}") int maxCacheEntries) {
        this.storage = storage;
        this.extractor = extractor;
        final int capacity = Math.max(1, maxCacheEntries);
        this.cache = Collections.synchronizedMap(new LinkedHashMap<>(16, 0.75f, true) {
            @Override
            protected boolean removeEldestEntry(Map.Entry<String, ImageFeatureExtractor.VisualFeature> eldest) {
                return size() > capacity;
            }
        });
    }

    public VisualComparison compare(MatchingReport lost, MatchingReport found) {
        return compare(lost.images(), found.images());
    }

    public VisualComparison compare(List<MatchingImage> leftImages, List<MatchingImage> rightImages) {
        List<LoadedImage> left = features(leftImages);
        List<LoadedImage> right = features(rightImages);
        if (left.isEmpty() || right.isEmpty()) {
            return VisualComparison.unavailable();
        }
        double best = -1.0;
        boolean bestDuplicate = false;
        int pairs = 0;
        for (LoadedImage leftImage : left) {
            for (LoadedImage rightImage : right) {
                double similarity = extractor.similarity(leftImage.feature(), rightImage.feature());
                boolean duplicateFile = sameUploadedFile(leftImage.sha256Hex(), rightImage.sha256Hex());
                if (duplicateFile) {
                    similarity = Math.min(similarity, DUPLICATE_UPLOAD_SIMILARITY_CAP);
                }
                pairs++;
                boolean better = similarity > best + 1e-9
                        || (Math.abs(similarity - best) <= 1e-9 && bestDuplicate && !duplicateFile);
                if (better) {
                    best = similarity;
                    bestDuplicate = duplicateFile;
                }
            }
        }
        return VisualComparison.of(best, pairs, bestDuplicate);
    }

    int cachedFeatureCount() {
        return cache.size();
    }

    private boolean sameUploadedFile(String leftSha256, String rightSha256) {
        return leftSha256 != null
                && !leftSha256.isBlank()
                && rightSha256 != null
                && !rightSha256.isBlank()
                && leftSha256.trim().equalsIgnoreCase(rightSha256.trim());
    }

    private List<LoadedImage> features(List<MatchingImage> images) {
        if (images == null || images.isEmpty()) {
            return List.of();
        }
        List<LoadedImage> result = new ArrayList<>();
        for (MatchingImage image : images) {
            if (image == null || !image.isUserUpload() || image.objectKey() == null || image.objectKey().isBlank()) {
                continue;
            }
            ImageFeatureExtractor.VisualFeature feature = cachedFeature(image.objectKey());
            if (feature != null) {
                result.add(new LoadedImage(feature, image.sha256Hex()));
            }
        }
        return result;
    }

    private ImageFeatureExtractor.VisualFeature cachedFeature(String objectKey) {
        ImageFeatureExtractor.VisualFeature feature = cache.get(objectKey);
        if (feature != null) {
            return feature;
        }
        Optional<ImageFeatureExtractor.VisualFeature> extracted = extractSafely(objectKey);
        if (extracted.isEmpty()) {
            // Do not cache failures: the file may be temporarily unavailable.
            return null;
        }
        ImageFeatureExtractor.VisualFeature value = extracted.get();
        cache.put(objectKey, value);
        return value;
    }

    private Optional<ImageFeatureExtractor.VisualFeature> extractSafely(String objectKey) {
        try {
            return extractor.extract(storage.existingFile(objectKey));
        } catch (RuntimeException exception) {
            LOGGER.warn("Stored photo {} could not be loaded for visual matching: {}", objectKey, exception.getMessage());
            return Optional.empty();
        }
    }

    private record LoadedImage(ImageFeatureExtractor.VisualFeature feature, String sha256Hex) {
    }
}
