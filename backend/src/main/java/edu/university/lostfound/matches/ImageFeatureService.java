package edu.university.lostfound.matches;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

import edu.university.lostfound.reports.ReportImageStorage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * Loads genuinely uploaded report photos, caches their extracted visual
 * features and compares the best-matching photo pair between two reports.
 *
 * <p>System default placeholders are never loaded. If the exact same uploaded
 * file appears on both reports, its visual similarity is capped and flagged as
 * a duplicate upload instead of being treated as independent photo evidence.
 */
@Service
public class ImageFeatureService {

    public static final double DUPLICATE_UPLOAD_SIMILARITY_CAP = 0.50;
    private static final Logger LOGGER = LoggerFactory.getLogger(ImageFeatureService.class);

    private final ReportImageStorage storage;
    private final ImageFeatureExtractor extractor;
    private final Map<String, Optional<ImageFeatureExtractor.VisualFeature>> cache = new ConcurrentHashMap<>();

    public ImageFeatureService(ReportImageStorage storage, ImageFeatureExtractor extractor) {
        this.storage = storage;
        this.extractor = extractor;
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
            String objectKey = image.objectKey();
            Optional<ImageFeatureExtractor.VisualFeature> feature = cache.computeIfAbsent(objectKey, key -> {
                try {
                    return extractor.extract(storage.existingFile(key));
                } catch (RuntimeException exception) {
                    LOGGER.warn("Stored photo {} could not be loaded for visual matching: {}", key, exception.getMessage());
                    return Optional.empty();
                }
            });
            feature.ifPresent(value -> result.add(new LoadedImage(value, image.sha256Hex())));
        }
        return result;
    }

    private record LoadedImage(ImageFeatureExtractor.VisualFeature feature, String sha256Hex) {
    }
}
