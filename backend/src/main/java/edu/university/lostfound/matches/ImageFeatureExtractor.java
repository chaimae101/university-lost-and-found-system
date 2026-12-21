package edu.university.lostfound.matches;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Path;
import java.util.Iterator;
import java.util.Optional;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * Extracts small, content-based visual features from report photos.
 *
 * <p>The extractor decodes the actual image pixels, shrinks the photo to a
 * 64x64 working copy and builds:
 * <ul>
 *   <li>a smoothed 16x16 edge-density grid compared with rotation and shift
 *       search, so the same item can be photographed at an angle,</li>
 *   <li>a 6x6-cell local shape/direction (HOG-style) descriptor that tolerates
 *       rotation up to one direction bin and lighting changes,</li>
 *   <li>an 8x8 edge-distribution vector describing where outlines sit,</li>
 *   <li>colour and brightness histograms weighted toward the foreground
 *       object instead of the table, floor, or wall,</li>
 *   <li>a 64-bit difference hash of edge density for near-identical photos.</li>
 * </ul>
 *
 * <p>This is not object recognition. It measures how alike two photos look in
 * shape, outline direction, colour, and lighting so that visual evidence can
 * support the text and context signals. Images that cannot be decoded are
 * skipped cleanly.
 */
@Component
public class ImageFeatureExtractor {

    private static final Logger LOGGER = LoggerFactory.getLogger(ImageFeatureExtractor.class);

    static final int SAMPLE_SIZE = 64;
    static final int GRID_SIZE = 16;
    static final int GRID_BLOCK = SAMPLE_SIZE / GRID_SIZE;
    private static final int HASH_WIDTH = 9;
    private static final int HASH_HEIGHT = 8;
    private static final int COLOR_BINS = 6;
    private static final int BRIGHTNESS_BINS = 8;
    private static final int EDGE_GRID_SIZE = 8;
    private static final int EDGE_BLOCK = SAMPLE_SIZE / EDGE_GRID_SIZE;
    private static final int HOG_CELLS = 8;
    private static final int HOG_BINS = 6;
    private static final int HOG_SHIFT = 1;
    private static final double[] ROTATIONS_DEGREES = {-30.0, -20.0, -10.0, 0.0, 10.0, 20.0, 30.0};
    private static final int MAX_GRID_SHIFT = 2;

    private static final double STRUCTURE_WEIGHT = 0.15;
    private static final double HOG_WEIGHT = 0.35;
    private static final double COLOR_WEIGHT = 0.25;
    private static final double EDGE_WEIGHT = 0.20;
    private static final double HASH_WEIGHT = 0.05;

    /** Header dimensions above these limits are skipped before decoding. */
    static final long MAX_IMAGE_PIXELS = 36_000_000L;
    static final int MAX_IMAGE_DIMENSION = 12_000;

    private final long maxPixels;
    private final int maxDimension;

    public ImageFeatureExtractor() {
        this(MAX_IMAGE_PIXELS, MAX_IMAGE_DIMENSION);
    }

    ImageFeatureExtractor(long maxPixels, int maxDimension) {
        this.maxPixels = maxPixels;
        this.maxDimension = maxDimension;
    }

    /**
     * Reads only the image header first and refuses images whose pixel count
     * or side length is too large. This prevents a small compressed upload
     * (for example a decompression bomb) from allocating a huge raster during
     * matching.
     */
    public Optional<VisualFeature> extract(Path file) {
        if (file == null) {
            return Optional.empty();
        }
        try (ImageInputStream input = ImageIO.createImageInputStream(file.toFile())) {
            if (input == null) {
                LOGGER.warn("Report image {} could not be opened for visual matching.", file.getFileName());
                return Optional.empty();
            }
            Iterator<ImageReader> readers = ImageIO.getImageReaders(input);
            if (!readers.hasNext()) {
                LOGGER.warn("Report image {} has no readable image decoder for visual matching.", file.getFileName());
                return Optional.empty();
            }
            ImageReader reader = readers.next();
            try {
                reader.setInput(input, false, true);
                int width = reader.getWidth(0);
                int height = reader.getHeight(0);
                if (!withinDecodeLimits(width, height)) {
                    LOGGER.warn(
                            "Report image {} is {}x{}, above the visual matching decode limit ({} pixels, {} px per side); skipped.",
                            file.getFileName(),
                            width,
                            height,
                            maxPixels,
                            maxDimension);
                    return Optional.empty();
                }
                BufferedImage source = reader.read(0);
                if (source == null || source.getWidth() < 1 || source.getHeight() < 1) {
                    LOGGER.warn("Report image {} could not be decoded for visual matching.", file.getFileName());
                    return Optional.empty();
                }
                return Optional.of(extract(source));
            } finally {
                reader.dispose();
            }
        } catch (IOException | RuntimeException exception) {
            LOGGER.warn(
                    "Report image {} could not be decoded for visual matching: {}",
                    file.getFileName(),
                    exception.getMessage());
            return Optional.empty();
        }
    }

    boolean withinDecodeLimits(int width, int height) {
        return width > 0
                && height > 0
                && width <= maxDimension
                && height <= maxDimension
                && (long) width * (long) height <= maxPixels;
    }

    VisualFeature extract(BufferedImage source) {
        BufferedImage sample = toSample(source);
        float[] luma = luminance(sample);
        float[] edges = edgeMagnitude(luma);
        float[] importance = importance(sample, edges);
        return new VisualFeature(
                differenceHash(edges),
                chromaHistogram(sample, importance),
                coloredPixelFraction(sample, importance),
                brightnessHistogram(luma, importance),
                smoothedGrid(edges, GRID_SIZE, GRID_BLOCK),
                edgeGrid(edges),
                hogDescriptor(luma, importance));
    }

    public double similarity(VisualFeature left, VisualFeature right) {
        if (left == null || right == null) {
            return 0.0;
        }
        double[] components = similarityComponents(left, right);
        double similarity = STRUCTURE_WEIGHT * components[0]
                + COLOR_WEIGHT * components[1]
                + EDGE_WEIGHT * components[2]
                + HASH_WEIGHT * components[3]
                + HOG_WEIGHT * components[4];
        return clamp01(similarity);
    }

    /**
     * Component order: shape-grid correlation, colour similarity,
     * edge-distribution similarity, hash similarity, and local
     * shape/direction (HOG) similarity.
     */
    double[] similarityComponents(VisualFeature left, VisualFeature right) {
        if (left == null || right == null) {
            return new double[] {0.0, 0.0, 0.0, 0.0, 0.0};
        }
        double structure = clamp01(maxShiftedCorrelation(left.shapeGrid(), right.shapeGrid()));
        double color = colorSimilarity(left, right);
        double edge = clamp01(pearson(left.edgeGrid(), right.edgeGrid()));
        double hash = clamp01((hashAgreement(left.differenceHash(), right.differenceHash()) - 0.5) / 0.5);
        double hog = hogSimilarity(left.hogDescriptor(), right.hogDescriptor());
        return new double[] {structure, color, edge, hash, hog};
    }

    private BufferedImage toSample(BufferedImage source) {
        BufferedImage sample = new BufferedImage(SAMPLE_SIZE, SAMPLE_SIZE, BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = sample.createGraphics();
        try {
            graphics.setColor(Color.WHITE);
            graphics.fillRect(0, 0, SAMPLE_SIZE, SAMPLE_SIZE);
            graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            graphics.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
            graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            graphics.drawImage(source, 0, 0, SAMPLE_SIZE, SAMPLE_SIZE, null);
        } finally {
            graphics.dispose();
        }
        return sample;
    }

    private float[] luminance(BufferedImage sample) {
        float[] luma = new float[SAMPLE_SIZE * SAMPLE_SIZE];
        for (int y = 0; y < SAMPLE_SIZE; y++) {
            for (int x = 0; x < SAMPLE_SIZE; x++) {
                int rgb = sample.getRGB(x, y);
                int red = (rgb >> 16) & 0xff;
                int green = (rgb >> 8) & 0xff;
                int blue = rgb & 0xff;
                luma[y * SAMPLE_SIZE + x] = (float) (0.299 * red + 0.587 * green + 0.114 * blue);
            }
        }
        return luma;
    }

    private float[] edgeMagnitude(float[] luma) {
        float[] magnitude = new float[SAMPLE_SIZE * SAMPLE_SIZE];
        for (int y = 1; y < SAMPLE_SIZE - 1; y++) {
            for (int x = 1; x < SAMPLE_SIZE - 1; x++) {
                float gx = -luma[(y - 1) * SAMPLE_SIZE + (x - 1)]
                        - 2.0f * luma[y * SAMPLE_SIZE + (x - 1)]
                        - luma[(y + 1) * SAMPLE_SIZE + (x - 1)]
                        + luma[(y - 1) * SAMPLE_SIZE + (x + 1)]
                        + 2.0f * luma[y * SAMPLE_SIZE + (x + 1)]
                        + luma[(y + 1) * SAMPLE_SIZE + (x + 1)];
                float gy = -luma[(y - 1) * SAMPLE_SIZE + (x - 1)]
                        - 2.0f * luma[(y - 1) * SAMPLE_SIZE + x]
                        - luma[(y - 1) * SAMPLE_SIZE + (x + 1)]
                        + luma[(y + 1) * SAMPLE_SIZE + (x - 1)]
                        + 2.0f * luma[(y + 1) * SAMPLE_SIZE + x]
                        + luma[(y + 1) * SAMPLE_SIZE + (x + 1)];
                magnitude[y * SAMPLE_SIZE + x] = (float) Math.sqrt(gx * gx + gy * gy);
            }
        }
        return magnitude;
    }

    /**
     * Weights pixels toward the central object and toward colours that differ
     * from the outer border, so a table, floor, or wall has less influence on
     * the colour and brightness histograms.
     */
    private float[] importance(BufferedImage sample, float[] edges) {
        double borderRed = 0.0;
        double borderGreen = 0.0;
        double borderBlue = 0.0;
        int borderCount = 0;
        for (int y = 0; y < SAMPLE_SIZE; y++) {
            for (int x = 0; x < SAMPLE_SIZE; x++) {
                if (x > 2 && x < SAMPLE_SIZE - 3 && y > 2 && y < SAMPLE_SIZE - 3) {
                    continue;
                }
                int rgb = sample.getRGB(x, y);
                borderRed += (rgb >> 16) & 0xff;
                borderGreen += (rgb >> 8) & 0xff;
                borderBlue += rgb & 0xff;
                borderCount++;
            }
        }
        borderRed /= Math.max(1, borderCount);
        borderGreen /= Math.max(1, borderCount);
        borderBlue /= Math.max(1, borderCount);

        float[] importance = new float[SAMPLE_SIZE * SAMPLE_SIZE];
        double center = (SAMPLE_SIZE - 1) / 2.0;
        for (int y = 0; y < SAMPLE_SIZE; y++) {
            for (int x = 0; x < SAMPLE_SIZE; x++) {
                int index = y * SAMPLE_SIZE + x;
                int rgb = sample.getRGB(x, y);
                double red = (rgb >> 16) & 0xff;
                double green = (rgb >> 8) & 0xff;
                double blue = rgb & 0xff;
                double distance = Math.sqrt(
                        (red - borderRed) * (red - borderRed)
                                + (green - borderGreen) * (green - borderGreen)
                                + (blue - borderBlue) * (blue - borderBlue));
                double foreground = Math.min(1.0, Math.max(0.0, (distance - 8.0) / 70.0));
                double edgeStrength = Math.min(1.0, edges[index] / 120.0);
                double xOffset = Math.abs(x - center) / center;
                double yOffset = Math.abs(y - center) / center;
                double centered = xOffset <= 0.80 && yOffset <= 0.80 ? 1.0 : 0.30;
                importance[index] = (float) ((0.06 + 0.94 * foreground)
                        * (0.35 + 0.65 * edgeStrength)
                        * centered);
            }
        }
        return importance;
    }

    private long differenceHash(float[] edges) {
        float[][] cells = new float[HASH_HEIGHT][HASH_WIDTH];
        for (int y = 0; y < SAMPLE_SIZE; y++) {
            int row = Math.min(HASH_HEIGHT - 1, y * HASH_HEIGHT / SAMPLE_SIZE);
            for (int x = 0; x < SAMPLE_SIZE; x++) {
                int column = Math.min(HASH_WIDTH - 1, x * HASH_WIDTH / SAMPLE_SIZE);
                cells[row][column] += edges[y * SAMPLE_SIZE + x];
            }
        }
        int[][] cellCounts = new int[HASH_HEIGHT][HASH_WIDTH];
        for (int y = 0; y < SAMPLE_SIZE; y++) {
            int row = Math.min(HASH_HEIGHT - 1, y * HASH_HEIGHT / SAMPLE_SIZE);
            for (int x = 0; x < SAMPLE_SIZE; x++) {
                int column = Math.min(HASH_WIDTH - 1, x * HASH_WIDTH / SAMPLE_SIZE);
                cellCounts[row][column]++;
            }
        }
        long hash = 0L;
        int bit = 0;
        for (int row = 0; row < HASH_HEIGHT; row++) {
            for (int column = 0; column < HASH_WIDTH - 1; column++) {
                float left = cells[row][column] / Math.max(1, cellCounts[row][column]);
                float right = cells[row][column + 1] / Math.max(1, cellCounts[row][column + 1]);
                if (left > right) {
                    hash |= (1L << bit);
                }
                bit++;
            }
        }
        return hash;
    }

    private float[] chromaHistogram(BufferedImage sample, float[] importance) {
        float[] histogram = new float[COLOR_BINS * COLOR_BINS];
        double total = 0.0;
        for (int y = 0; y < SAMPLE_SIZE; y++) {
            for (int x = 0; x < SAMPLE_SIZE; x++) {
                int rgb = sample.getRGB(x, y);
                int red = (rgb >> 16) & 0xff;
                int green = (rgb >> 8) & 0xff;
                int blue = rgb & 0xff;
                int maximum = Math.max(red, Math.max(green, blue));
                int minimum = Math.min(red, Math.min(green, blue));
                int sum = red + green + blue;
                if (sum <= 0 || maximum < 25) {
                    continue;
                }
                double chroma = (double) (maximum - minimum) / maximum;
                if (chroma < 0.12) {
                    continue;
                }
                double redShare = (double) red / sum;
                double greenShare = (double) green / sum;
                int redBin = Math.min(COLOR_BINS - 1, (int) (redShare * COLOR_BINS));
                int greenBin = Math.min(COLOR_BINS - 1, (int) (greenShare * COLOR_BINS));
                double weight = importance[y * SAMPLE_SIZE + x]
                        * chroma
                        * (0.25 + (maximum - minimum) / 255.0);
                histogram[redBin * COLOR_BINS + greenBin] += (float) weight;
                total += weight;
            }
        }
        if (total > 0.0) {
            for (int i = 0; i < histogram.length; i++) {
                histogram[i] = (float) (histogram[i] / total);
            }
        }
        return histogram;
    }

    private double coloredPixelFraction(BufferedImage sample, float[] importance) {
        double colored = 0.0;
        double total = 0.0;
        for (int y = 0; y < SAMPLE_SIZE; y++) {
            for (int x = 0; x < SAMPLE_SIZE; x++) {
                double weight = importance[y * SAMPLE_SIZE + x];
                total += weight;
                int rgb = sample.getRGB(x, y);
                int red = (rgb >> 16) & 0xff;
                int green = (rgb >> 8) & 0xff;
                int blue = rgb & 0xff;
                int maximum = Math.max(red, Math.max(green, blue));
                int minimum = Math.min(red, Math.min(green, blue));
                if (maximum >= 25 && (double) (maximum - minimum) / maximum >= 0.12) {
                    colored += weight;
                }
            }
        }
        return total > 0.0 ? colored / total : 0.0;
    }

    private float[] brightnessHistogram(float[] luma, float[] importance) {
        float[] histogram = new float[BRIGHTNESS_BINS];
        double total = 0.0;
        for (int i = 0; i < luma.length; i++) {
            int bin = Math.min(BRIGHTNESS_BINS - 1, Math.max(0, (int) (luma[i] / 256.0 * BRIGHTNESS_BINS)));
            histogram[bin] += importance[i];
            total += importance[i];
        }
        if (total <= 0.0) {
            total = Math.max(1, luma.length);
        }
        for (int i = 0; i < histogram.length; i++) {
            histogram[i] = (float) (histogram[i] / total);
        }
        return histogram;
    }

    private float[] smoothedGrid(float[] edges, int size, int block) {
        float[] raw = normalizedGrid(edges, size, block);
        float[] smoothed = new float[raw.length];
        for (int y = 0; y < size; y++) {
            for (int x = 0; x < size; x++) {
                float sum = 0.0f;
                int count = 0;
                for (int dy = -1; dy <= 1; dy++) {
                    int sy = y + dy;
                    if (sy < 0 || sy >= size) {
                        continue;
                    }
                    for (int dx = -1; dx <= 1; dx++) {
                        int sx = x + dx;
                        if (sx < 0 || sx >= size) {
                            continue;
                        }
                        sum += raw[sy * size + sx];
                        count++;
                    }
                }
                smoothed[y * size + x] = sum / Math.max(1, count);
            }
        }
        return normalizeValues(smoothed);
    }

    private float[] normalizedGrid(float[] edges, int size, int block) {
        if (size * block != SAMPLE_SIZE) {
            throw new IllegalArgumentException("Grid size must cover the sample size.");
        }
        float[] grid = new float[size * size];
        for (int gy = 0; gy < size; gy++) {
            for (int gx = 0; gx < size; gx++) {
                float sum = 0.0f;
                for (int y = gy * block; y < (gy + 1) * block; y++) {
                    for (int x = gx * block; x < (gx + 1) * block; x++) {
                        sum += edges[y * SAMPLE_SIZE + x];
                    }
                }
                grid[gy * size + gx] = sum / (block * block);
            }
        }
        return normalizeValues(grid);
    }

    private float[] normalizeValues(float[] values) {
        double mean = 0.0;
        for (float value : values) {
            mean += value;
        }
        mean /= Math.max(1, values.length);
        double variance = 0.0;
        for (float value : values) {
            double difference = value - mean;
            variance += difference * difference;
        }
        double std = Math.sqrt(variance / Math.max(1, values.length));
        float[] result = new float[values.length];
        if (std < 1.0e-4) {
            return result;
        }
        for (int i = 0; i < values.length; i++) {
            result[i] = (float) ((values[i] - mean) / std);
        }
        return result;
    }

    private float[] edgeGrid(float[] edges) {
        float[] grid = new float[EDGE_GRID_SIZE * EDGE_GRID_SIZE];
        for (int y = 0; y < SAMPLE_SIZE; y++) {
            int cellY = Math.min(EDGE_GRID_SIZE - 1, y / EDGE_BLOCK);
            for (int x = 0; x < SAMPLE_SIZE; x++) {
                int cellX = Math.min(EDGE_GRID_SIZE - 1, x / EDGE_BLOCK);
                grid[cellY * EDGE_GRID_SIZE + cellX] += edges[y * SAMPLE_SIZE + x];
            }
        }
        double norm = 0.0;
        for (float value : grid) {
            norm += value * value;
        }
        norm = Math.sqrt(norm);
        if (norm > 1.0e-6) {
            for (int i = 0; i < grid.length; i++) {
                grid[i] = (float) (grid[i] / norm);
            }
        }
        return grid;
    }

    private float[] hogDescriptor(float[] luma, float[] importance) {
        float[] descriptor = new float[HOG_CELLS * HOG_CELLS * HOG_BINS];
        int cellSize = SAMPLE_SIZE / HOG_CELLS;
        for (int y = 1; y < SAMPLE_SIZE - 1; y++) {
            for (int x = 1; x < SAMPLE_SIZE - 1; x++) {
                float gx = -luma[(y - 1) * SAMPLE_SIZE + (x - 1)]
                        - 2.0f * luma[y * SAMPLE_SIZE + (x - 1)]
                        - luma[(y + 1) * SAMPLE_SIZE + (x - 1)]
                        + luma[(y - 1) * SAMPLE_SIZE + (x + 1)]
                        + 2.0f * luma[y * SAMPLE_SIZE + (x + 1)]
                        + luma[(y + 1) * SAMPLE_SIZE + (x + 1)];
                float gy = -luma[(y - 1) * SAMPLE_SIZE + (x - 1)]
                        - 2.0f * luma[(y - 1) * SAMPLE_SIZE + x]
                        - luma[(y - 1) * SAMPLE_SIZE + (x + 1)]
                        + luma[(y + 1) * SAMPLE_SIZE + (x - 1)]
                        + 2.0f * luma[(y + 1) * SAMPLE_SIZE + x]
                        + luma[(y + 1) * SAMPLE_SIZE + (x + 1)];
                float magnitude = (float) Math.sqrt(gx * gx + gy * gy);
                if (magnitude < 4.0f) {
                    continue;
                }
                double angle = Math.toDegrees(Math.atan2(gy, gx));
                if (angle < 0.0) {
                    angle += 180.0;
                }
                int bin = Math.min(HOG_BINS - 1, (int) (angle / (180.0 / HOG_BINS)));
                int cellX = Math.min(HOG_CELLS - 1, x / cellSize);
                int cellY = Math.min(HOG_CELLS - 1, y / cellSize);
                descriptor[(cellY * HOG_CELLS + cellX) * HOG_BINS + bin] +=
                        magnitude * importance[y * SAMPLE_SIZE + x];
            }
        }
        // Normalise each spatial cell so bright and dim photos stay comparable.
        for (int cell = 0; cell < HOG_CELLS * HOG_CELLS; cell++) {
            int start = cell * HOG_BINS;
            double norm = 0.0;
            for (int bin = 0; bin < HOG_BINS; bin++) {
                norm += descriptor[start + bin] * descriptor[start + bin];
            }
            norm = Math.sqrt(norm);
            if (norm > 1.0e-6) {
                for (int bin = 0; bin < HOG_BINS; bin++) {
                    descriptor[start + bin] = (float) (descriptor[start + bin] / norm);
                }
            }
        }
        double norm = 0.0;
        for (float value : descriptor) {
            norm += value * value;
        }
        norm = Math.sqrt(norm);
        if (norm > 1.0e-6) {
            for (int i = 0; i < descriptor.length; i++) {
                descriptor[i] = (float) (descriptor[i] / norm);
            }
        }
        return descriptor;
    }

    private double hogSimilarity(float[] left, float[] right) {
        if (left.length != right.length || left.length == 0) {
            return 0.0;
        }
        double best = 0.0;
        for (int shift = -HOG_SHIFT; shift <= HOG_SHIFT; shift++) {
            double dot = 0.0;
            for (int cell = 0; cell < HOG_CELLS * HOG_CELLS; cell++) {
                int start = cell * HOG_BINS;
                for (int bin = 0; bin < HOG_BINS; bin++) {
                    int source = ((bin + shift) % HOG_BINS + HOG_BINS) % HOG_BINS;
                    dot += left[start + bin] * right[start + source];
                }
            }
            best = Math.max(best, dot);
        }
        return clamp01(best);
    }

    private double pearson(float[] left, float[] right) {
        if (left.length != right.length || left.length == 0) {
            return 0.0;
        }
        double leftMean = 0.0;
        double rightMean = 0.0;
        for (int i = 0; i < left.length; i++) {
            leftMean += left[i];
            rightMean += right[i];
        }
        leftMean /= left.length;
        rightMean /= right.length;
        double dot = 0.0;
        double leftVariance = 0.0;
        double rightVariance = 0.0;
        for (int i = 0; i < left.length; i++) {
            double leftValue = left[i] - leftMean;
            double rightValue = right[i] - rightMean;
            dot += leftValue * rightValue;
            leftVariance += leftValue * leftValue;
            rightVariance += rightValue * rightValue;
        }
        if (leftVariance < 1.0e-9 || rightVariance < 1.0e-9) {
            return 0.0;
        }
        return dot / Math.sqrt(leftVariance * rightVariance);
    }

    private double hashAgreement(long left, long right) {
        return 1.0 - Long.bitCount(left ^ right) / 64.0;
    }

    private double colorSimilarity(VisualFeature left, VisualFeature right) {
        double brightness = histogramIntersection(left.brightnessHistogram(), right.brightnessHistogram());
        boolean leftHasColor = left.coloredFraction() >= 0.03;
        boolean rightHasColor = right.coloredFraction() >= 0.03;
        if (leftHasColor && rightHasColor) {
            double chroma = histogramIntersection(left.chromaHistogram(), right.chromaHistogram());
            return clamp01(0.70 * chroma + 0.30 * brightness);
        }
        if (!leftHasColor && !rightHasColor) {
            return clamp01(brightness);
        }
        // One photo is almost entirely neutral while the other has clear colour.
        return clamp01(0.30 * brightness);
    }

    private double histogramIntersection(float[] left, float[] right) {
        if (left.length != right.length) {
            return 0.0;
        }
        double intersection = 0.0;
        for (int i = 0; i < left.length; i++) {
            intersection += Math.min(left[i], right[i]);
        }
        return clamp01(intersection);
    }

    private double maxShiftedCorrelation(float[] left, float[] right) {
        if (left.length != GRID_SIZE * GRID_SIZE || right.length != GRID_SIZE * GRID_SIZE) {
            return 0.0;
        }
        double best = 0.0;
        for (double rotation : ROTATIONS_DEGREES) {
            float[] rotated = rotation == 0.0 ? right : rotateGrid(right, rotation);
            for (int shiftY = -MAX_GRID_SHIFT; shiftY <= MAX_GRID_SHIFT; shiftY++) {
                for (int shiftX = -MAX_GRID_SHIFT; shiftX <= MAX_GRID_SHIFT; shiftX++) {
                    best = Math.max(best, correlation(left, rotated, shiftX, shiftY));
                }
            }
        }
        return best;
    }

    private float[] rotateGrid(float[] grid, double degrees) {
        double radians = Math.toRadians(degrees);
        double cosine = Math.cos(radians);
        double sine = Math.sin(radians);
        double center = (GRID_SIZE - 1) / 2.0;
        float[] rotated = new float[grid.length];
        double mean = 0.0;
        for (int y = 0; y < GRID_SIZE; y++) {
            for (int x = 0; x < GRID_SIZE; x++) {
                double dx = x - center;
                double dy = y - center;
                // Inverse map the rotated destination pixel back to the source grid.
                double sourceX = dx * cosine + dy * sine + center;
                double sourceY = -dx * sine + dy * cosine + center;
                double value = sampleBilinear(grid, sourceX, sourceY);
                rotated[y * GRID_SIZE + x] = (float) value;
                mean += value;
            }
        }
        mean /= rotated.length;
        double variance = 0.0;
        for (float value : rotated) {
            double difference = value - mean;
            variance += difference * difference;
        }
        double std = Math.sqrt(variance / rotated.length);
        if (std > 1.0e-4) {
            for (int i = 0; i < rotated.length; i++) {
                rotated[i] = (float) ((rotated[i] - mean) / std);
            }
        }
        return rotated;
    }

    private double sampleBilinear(float[] grid, double x, double y) {
        if (x < 0.0 || y < 0.0 || x > GRID_SIZE - 1 || y > GRID_SIZE - 1) {
            return 0.0;
        }
        int x0 = (int) Math.floor(x);
        int y0 = (int) Math.floor(y);
        int x1 = Math.min(GRID_SIZE - 1, x0 + 1);
        int y1 = Math.min(GRID_SIZE - 1, y0 + 1);
        double fx = x - x0;
        double fy = y - y0;
        double top = grid[y0 * GRID_SIZE + x0] * (1.0 - fx) + grid[y0 * GRID_SIZE + x1] * fx;
        double bottom = grid[y1 * GRID_SIZE + x0] * (1.0 - fx) + grid[y1 * GRID_SIZE + x1] * fx;
        return top * (1.0 - fy) + bottom * fy;
    }

    private double correlation(float[] left, float[] right, int shiftX, int shiftY) {
        double dot = 0.0;
        double leftNorm = 0.0;
        double rightNorm = 0.0;
        for (int y = 0; y < GRID_SIZE; y++) {
            int sourceY = y + shiftY;
            if (sourceY < 0 || sourceY >= GRID_SIZE) {
                continue;
            }
            for (int x = 0; x < GRID_SIZE; x++) {
                int sourceX = x + shiftX;
                if (sourceX < 0 || sourceX >= GRID_SIZE) {
                    continue;
                }
                float leftValue = left[y * GRID_SIZE + x];
                float rightValue = right[sourceY * GRID_SIZE + sourceX];
                dot += leftValue * rightValue;
                leftNorm += leftValue * leftValue;
                rightNorm += rightValue * rightValue;
            }
        }
        if (leftNorm < 1.0e-6 || rightNorm < 1.0e-6) {
            return 0.0;
        }
        return dot / Math.sqrt(leftNorm * rightNorm);
    }

    private double clamp01(double value) {
        return Math.max(0.0, Math.min(1.0, value));
    }

    public record VisualFeature(
            long differenceHash,
            float[] chromaHistogram,
            double coloredFraction,
            float[] brightnessHistogram,
            float[] shapeGrid,
            float[] edgeGrid,
            float[] hogDescriptor) {
    }
}
