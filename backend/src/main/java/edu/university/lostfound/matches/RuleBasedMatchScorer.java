package edu.university.lostfound.matches;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.Normalizer;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

import org.springframework.stereotype.Component;

@Component
public class RuleBasedMatchScorer {

    private static final Pattern WORDS = Pattern.compile("[^\\p{L}\\p{N}]+");
    private static final Pattern COLORED_SUFFIX = Pattern.compile("(?<=[a-z])[- ]colou?red\\b");
    private static final List<String> FACTORS = List.of(
            "IMAGE",
            "CATEGORY",
            "NAME",
            "DESCRIPTION",
            "CHARACTERISTICS",
            "DATE",
            "LOCATION");
    private static final String GENERIC_CATEGORY = "OTHER";

    private static final Map<String, String> PHRASES = new LinkedHashMap<>();

    static {
        PHRASES.put("school bag", "backpack");
        PHRASES.put("schoolbag", "backpack");
        PHRASES.put("book bag", "backpack");
        PHRASES.put("bookbag", "backpack");
        PHRASES.put("wrist watch", "watch");
        PHRASES.put("smart watch", "smartwatch");
        PHRASES.put("cell phone", "phone");
        PHRASES.put("mobile phone", "phone");
        PHRASES.put("smart phone", "smartphone");
        PHRASES.put("hand bag", "bag");
        PHRASES.put("shoulder bag", "bag");
        PHRASES.put("messenger bag", "bag");
        PHRASES.put("key ring", "keyring");
        PHRASES.put("key chain", "keyring");
        PHRASES.put("thumb drive", "usb");
        PHRASES.put("flash drive", "usb");
        PHRASES.put("memory stick", "usb");
        PHRASES.put("card holder", "cardholder");
    }

    private static final Set<String> STOP_WORDS = Set.of(
            "a", "about", "after", "also", "an", "and", "are", "around", "as", "at", "be", "been",
            "before", "being", "by", "colored", "coloured", "containing", "contains", "could",
            "demonstration", "deposited", "description", "desk", "did", "does", "during", "each",
            "etc", "flagged", "for", "found", "from", "has", "have", "having", "held", "in",
            "inside", "into", "is", "item", "items", "it", "its", "just", "kept", "left", "like",
            "lost", "made", "make", "many", "moderation", "more", "most", "much", "near", "need",
            "of", "on", "only", "or", "other", "over", "owner", "potentially", "property", "public",
            "queue", "report", "reports", "same", "some", "storage", "submitted", "such",
            "temporarily", "than", "that", "the", "their", "then", "there", "these", "they",
            "this", "those", "through", "to", "under", "very", "was", "were", "where", "which",
            "will", "with", "without", "would");

    private static final Map<String, String> SYNONYMS = Map.ofEntries(
            // Bags and school bags
            Map.entry("backpack", "bag"),
            Map.entry("backpacks", "bag"),
            Map.entry("rucksack", "bag"),
            Map.entry("knapsack", "bag"),
            Map.entry("satchel", "bag"),
            Map.entry("schoolbag", "bag"),
            Map.entry("bookbag", "bag"),
            Map.entry("handbag", "bag"),
            // Watches and jewellery
            Map.entry("wristwatch", "watch"),
            Map.entry("wristwatches", "watch"),
            Map.entry("watches", "watch"),
            Map.entry("smartwatches", "smartwatch"),
            Map.entry("timepiece", "watch"),
            // Phones and electronics
            Map.entry("smartphone", "phone"),
            Map.entry("smartphones", "phone"),
            Map.entry("cellphone", "phone"),
            Map.entry("cellphones", "phone"),
            Map.entry("mobile", "phone"),
            Map.entry("mobiles", "phone"),
            Map.entry("telephone", "phone"),
            Map.entry("cell", "phone"),
            Map.entry("headset", "headphone"),
            Map.entry("headsets", "headphone"),
            Map.entry("headphones", "headphone"),
            Map.entry("headphone", "headphone"),
            Map.entry("earphones", "earbud"),
            Map.entry("earphone", "earbud"),
            Map.entry("earbuds", "earbud"),
            Map.entry("airpods", "earbud"),
            Map.entry("airpod", "earbud"),
            // Books and stationery
            Map.entry("textbook", "book"),
            Map.entry("textbooks", "book"),
            Map.entry("notebooks", "notebook"),
            // Glasses
            Map.entry("eyeglasses", "glasses"),
            Map.entry("spectacles", "glasses"),
            Map.entry("eyewear", "glasses"),
            Map.entry("sunglass", "sunglasses"),
            // Colours and finishes
            Map.entry("gray", "grey"),
            Map.entry("dark", "black"),
            Map.entry("navy", "blue"),
            Map.entry("colour", "color"),
            Map.entry("transparent", "clear"),
            // Materials and watch parts
            Map.entry("metallic", "metal"),
            Map.entry("wooden", "wood"),
            Map.entry("aluminium", "aluminum"),
            Map.entry("frame", "case"),
            Map.entry("band", "strap"),
            Map.entry("analogue", "analog"),
            // Conditions and features
            Map.entry("cracked", "crack"),
            Map.entry("torn", "tear"),
            Map.entry("scratched", "scratch"),
            Map.entry("scratches", "scratch"),
            Map.entry("covered", "cover"),
            Map.entry("covering", "cover"),
            Map.entry("foldable", "fold"),
            Map.entry("folding", "fold"),
            Map.entry("folded", "fold"),
            Map.entry("padded", "pad"),
            Map.entry("printed", "print"),
            Map.entry("rechargeable", "recharge"),
            Map.entry("waterproof", "waterproof"),
            Map.entry("sticker", "sticker"),
            Map.entry("stickers", "sticker"),
            Map.entry("stickered", "sticker"),
            Map.entry("handwriting", "handwrit"),
            Map.entry("handwritten", "handwrit"),
            Map.entry("handwrite", "handwrit"),
            Map.entry("handwriten", "handwrit"),
            Map.entry("calculator", "calculator"));

    private static final Set<String> CHARACTERISTIC_WORDS = Set.of(
            // Colours and finishes
            "black", "blue", "brown", "silver", "green", "red", "grey", "white", "gold",
            "yellow", "orange", "purple", "pink", "beige", "clear", "cream", "maroon",
            "turquoise", "violet", "multicolor", "colorful", "bright", "pale", "matte", "glossy",
            // Materials
            "leather", "metal", "steel", "aluminum", "canvas", "fabric", "denim", "plastic",
            "wood", "glass", "paper", "cardboard", "rubber", "nylon", "polyester", "wool",
            "cotton", "ceramic",
            // Distinguishing conditions, parts, features, and sizes
            "handwrit", "crack", "tear", "scratch", "fold", "scientific", "wireless",
            "prescription", "recharge", "insulated", "pad", "print", "sticker", "zipper",
            "strap", "handle", "cover", "sleeve", "pocket", "label", "engraving", "engraved",
            "stain", "faded", "broken", "missing", "sliding", "hard", "soft", "thin",
            "thick", "medium", "small", "large", "mini", "portable", "travel", "waterproof",
            "branded", "logo", "round", "square", "striped", "plain", "case", "clasp", "buckle",
            "dial", "bezel", "analog", "digital", "screen", "lens", "chronograph", "reusable",
            "slim", "wide", "narrow");

    private static final Set<String> COLOR_WORDS = Set.of(
            "black", "blue", "brown", "silver", "green", "red", "grey", "white", "gold",
            "yellow", "orange", "purple", "pink", "beige", "clear", "cream", "maroon",
            "turquoise", "violet", "multicolor", "colorful");

    public ScoreResult score(MatchingReport lost, MatchingReport found, MatchWeights weights) {
        return score(lost, found, weights, VisualComparison.unavailable());
    }

    public ScoreResult score(
            MatchingReport lost,
            MatchingReport found,
            MatchWeights weights,
            VisualComparison visualComparison) {
        if (!"LOST".equals(lost.reportKind()) || !"FOUND".equals(found.reportKind())) {
            throw new IllegalArgumentException("Matching requires one lost and one found report.");
        }
        if (weights.total().signum() <= 0
                || weights.image().signum() < 0
                || weights.category().signum() < 0
                || weights.name().signum() < 0
                || weights.description().signum() < 0
                || weights.characteristics().signum() < 0
                || weights.date().signum() < 0
                || weights.location().signum() < 0) {
            throw new IllegalArgumentException("Matching weights must be non-negative with a positive total.");
        }
        VisualComparison visual = visualComparison == null ? VisualComparison.unavailable() : visualComparison;

        Set<String> lostTitle = tokens(lost.title());
        Set<String> foundTitle = tokens(found.title());
        Set<String> lostDescription = tokens(lost.publicDescription());
        Set<String> foundDescription = tokens(found.publicDescription());
        Set<String> lostCharacteristics = characteristics(lostTitle, lostDescription);
        Set<String> foundCharacteristics = characteristics(foundTitle, foundDescription);
        Set<String> lostLocation = tokens(lost.eventLocationDescription());
        Set<String> foundLocation = tokens(found.eventLocationDescription());

        double imageAgreement = visual.compared() ? clamp01(visual.similarity()) : 0.0;
        boolean descriptionAvailable = !lostDescription.isEmpty() && !foundDescription.isEmpty();
        boolean titleConflict = hasConflictingTitleDetails(lostTitle, foundTitle);
        double nameAgreement = weightedOverlap(lostTitle, foundTitle, 0.75);
        if (titleConflict) {
            nameAgreement = Math.min(nameAgreement, 0.05);
        }
        double descriptionAgreement = descriptionAvailable
                ? weightedOverlap(lostDescription, foundDescription, 0.65)
                : 0.0;
        boolean characteristicsAvailable =
                !lostCharacteristics.isEmpty() && !foundCharacteristics.isEmpty();
        boolean characteristicConflict = hasColourConflict(lostCharacteristics, foundCharacteristics);
        double characteristicAgreement = characteristicsAvailable
                ? (characteristicConflict ? 0.0 : jaccard(lostCharacteristics, foundCharacteristics))
                : 0.0;
        double dateAgreement = dateProximity(lost.occurredAt(), found.occurredAt());
        boolean locationUnknown = lost.eventLocationUnknown() || found.eventLocationUnknown();
        boolean sameLocation = !locationUnknown
                && lost.eventLocationId() != null
                && lost.eventLocationId().equals(found.eventLocationId());
        boolean locationAvailable = !locationUnknown
                && (sameLocation || (!lostLocation.isEmpty() && !foundLocation.isEmpty()));
        // An unknown location is deliberately not a place: it never earns location
        // points and is reported separately from a known location with no overlap.
        double locationAgreement = locationUnknown
                ? 0.0
                : (sameLocation ? 1.0 : jaccard(lostLocation, foundLocation));

        // When photos are missing on either side we do not punish the pair for
        // missing evidence. The image weight is spread over the other factors so
        // a text-only match can still earn a full score. If photos are present,
        // they always count with their configured weight.
        BigDecimal nonImageTotal = weights.total().subtract(weights.image());
        boolean redistributeImageWeight = weights.image().signum() > 0
                && !visual.compared()
                && nonImageTotal.signum() > 0;
        BigDecimal denominator = redistributeImageWeight ? nonImageTotal : weights.total();

        List<FactorContribution> contributions = new ArrayList<>();
        for (String code : FACTORS) {
            double agreement = switch (code) {
                case "IMAGE" -> imageAgreement;
                case "CATEGORY" -> categoryAgreement(lost.categoryCode(), found.categoryCode());
                case "NAME" -> nameAgreement;
                case "DESCRIPTION" -> descriptionAgreement;
                case "CHARACTERISTICS" -> characteristicAgreement;
                case "DATE" -> dateAgreement;
                case "LOCATION" -> locationAgreement;
                default -> throw new IllegalStateException("Unknown matching factor.");
            };
            BigDecimal points;
            if ("IMAGE".equals(code) && redistributeImageWeight) {
                points = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
            } else {
                points = weights.forFactor(code)
                        .multiply(BigDecimal.valueOf(agreement))
                        .multiply(BigDecimal.valueOf(100))
                        .divide(denominator, 2, RoundingMode.HALF_UP);
            }
            contributions.add(new FactorContribution(
                    code,
                    points,
                    explanationCode(
                            code,
                            agreement,
                            visual.compared(),
                            visual.duplicateUpload(),
                            descriptionAvailable,
                            characteristicsAvailable,
                            characteristicConflict,
                            titleConflict,
                            locationAvailable,
                            sameLocation,
                            locationUnknown,
                            lost,
                            found)));
        }

        BigDecimal score = contributions.stream()
                .map(FactorContribution::contributionPoints)
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .setScale(2, RoundingMode.HALF_UP);
        return new ScoreResult(score, List.copyOf(contributions));
    }

    private boolean hasConflictingTitleDetails(Set<String> left, Set<String> right) {
        if (left.isEmpty() || right.isEmpty()) {
            return false;
        }
        Set<String> leftOnly = new HashSet<>(left);
        leftOnly.removeAll(right);
        Set<String> rightOnly = new HashSet<>(right);
        rightOnly.removeAll(left);
        return !leftOnly.isEmpty() && !rightOnly.isEmpty();
    }

    private boolean hasColourConflict(Set<String> left, Set<String> right) {
        Set<String> leftColours = new HashSet<>(left);
        leftColours.retainAll(COLOR_WORDS);
        Set<String> rightColours = new HashSet<>(right);
        rightColours.retainAll(COLOR_WORDS);
        if (leftColours.isEmpty() || rightColours.isEmpty()) {
            return false;
        }
        leftColours.retainAll(rightColours);
        return leftColours.isEmpty();
    }

    private double categoryAgreement(String lostCategory, String foundCategory) {
        if (lostCategory == null || foundCategory == null) {
            return 0.0;
        }
        if (lostCategory.equals(foundCategory)) {
            return GENERIC_CATEGORY.equals(lostCategory) ? 0.6 : 1.0;
        }
        if (GENERIC_CATEGORY.equals(lostCategory) || GENERIC_CATEGORY.equals(foundCategory)) {
            return 0.5;
        }
        return 0.0;
    }

    private double dateProximity(LocalDateTime left, LocalDateTime right) {
        if (left == null || right == null) {
            return 0.0;
        }
        Duration difference = Duration.between(left, right).abs();
        if (difference.compareTo(Duration.ofHours(24)) <= 0) {
            return 1.0;
        }
        if (difference.compareTo(Duration.ofHours(72)) <= 0) {
            return 0.80;
        }
        if (difference.compareTo(Duration.ofDays(7)) <= 0) {
            return 0.60;
        }
        if (difference.compareTo(Duration.ofDays(14)) <= 0) {
            return 0.40;
        }
        if (difference.compareTo(Duration.ofDays(30)) <= 0) {
            return 0.20;
        }
        return 0.0;
    }

    private Set<String> tokens(String value) {
        if (value == null || value.isBlank()) {
            return Set.of();
        }
        String normalized = Normalizer.normalize(value, Normalizer.Form.NFD)
                .replaceAll("\\p{M}+", "")
                .toLowerCase(Locale.ROOT);
        normalized = COLORED_SUFFIX.matcher(normalized).replaceAll("");
        for (Map.Entry<String, String> phrase : PHRASES.entrySet()) {
            normalized = normalized.replaceAll(
                    "\\b" + Pattern.quote(phrase.getKey()) + "\\b",
                    phrase.getValue());
        }
        Set<String> result = new HashSet<>();
        for (String rawToken : WORDS.split(normalized)) {
            if (rawToken.length() <= 1) {
                continue;
            }
            String token = canonicalToken(rawToken);
            if (token.length() > 1 && !STOP_WORDS.contains(token)) {
                result.add(token);
            }
        }
        return result;
    }

    private Set<String> characteristics(Set<String> titleTokens, Set<String> descriptionTokens) {
        Set<String> result = new HashSet<>();
        for (String token : titleTokens) {
            if (CHARACTERISTIC_WORDS.contains(token)) {
                result.add(token);
            }
        }
        for (String token : descriptionTokens) {
            if (CHARACTERISTIC_WORDS.contains(token)) {
                result.add(token);
            }
        }
        return result;
    }

    private String canonicalToken(String token) {
        String direct = SYNONYMS.get(token);
        if (direct != null) {
            return direct;
        }
        String singular = singularize(token);
        String mapped = SYNONYMS.get(singular);
        return mapped != null ? mapped : singular;
    }

    private String singularize(String token) {
        if (token.length() > 4 && token.endsWith("ies")) {
            return token.substring(0, token.length() - 3) + "y";
        }
        if (token.length() > 4
                && (token.endsWith("ses")
                        || token.endsWith("xes")
                        || token.endsWith("zes")
                        || token.endsWith("ches")
                        || token.endsWith("shes"))) {
            return token.substring(0, token.length() - 2);
        }
        if (token.length() > 3 && token.endsWith("s") && !token.endsWith("ss")) {
            return token.substring(0, token.length() - 1);
        }
        return token;
    }

    private double weightedOverlap(Set<String> left, Set<String> right, double containmentWeight) {
        if (left.isEmpty() || right.isEmpty()) {
            return 0.0;
        }
        Set<String> intersection = new HashSet<>(left);
        intersection.retainAll(right);
        if (intersection.isEmpty()) {
            return 0.0;
        }
        Set<String> union = new HashSet<>(left);
        union.addAll(right);
        double jaccard = (double) intersection.size() / union.size();
        double containment = (double) intersection.size() / Math.min(left.size(), right.size());
        return (1.0 - containmentWeight) * jaccard + containmentWeight * containment;
    }

    private double jaccard(Set<String> left, Set<String> right) {
        if (left.isEmpty() || right.isEmpty()) {
            return 0.0;
        }
        Set<String> intersection = new HashSet<>(left);
        intersection.retainAll(right);
        if (intersection.isEmpty()) {
            return 0.0;
        }
        Set<String> union = new HashSet<>(left);
        union.addAll(right);
        return (double) intersection.size() / union.size();
    }

    private String explanationCode(
            String factorCode,
            double agreement,
            boolean imageCompared,
            boolean duplicateImageUpload,
            boolean descriptionAvailable,
            boolean characteristicsAvailable,
            boolean characteristicConflict,
            boolean titleConflict,
            boolean locationAvailable,
            boolean sameLocation,
            boolean locationUnknown,
            MatchingReport lost,
            MatchingReport found) {
        return switch (factorCode) {
            case "IMAGE" -> {
                if (!imageCompared) {
                    yield "IMAGE_NOT_PROVIDED";
                }
                if (duplicateImageUpload) {
                    yield "IMAGE_DUPLICATE_UPLOAD";
                }
                if (agreement >= 0.80) {
                    yield "IMAGE_VERY_SIMILAR";
                }
                if (agreement >= 0.55) {
                    yield "IMAGE_SIMILAR";
                }
                if (agreement >= 0.35) {
                    yield "IMAGE_SOME_SIMILARITY";
                }
                yield "IMAGE_LOW_SIMILARITY";
            }
            case "CATEGORY" -> agreement >= 1.0
                    ? "CATEGORY_SAME"
                    : agreement > 0.0 ? "CATEGORY_BROAD_MATCH" : "CATEGORY_DIFFERENT";
            case "NAME" -> titleConflict && agreement > 0
                    ? "NAME_DIFFERENT_DETAILS"
                    : agreement >= 0.75 ? "NAME_CLOSE" : agreement > 0 ? "NAME_SHARED_WORDS" : "NAME_NO_OVERLAP";
            case "DESCRIPTION" -> !descriptionAvailable
                    ? "DESCRIPTION_NOT_PROVIDED"
                    : agreement >= 0.5
                            ? "DESCRIPTION_SHARED_TERMS"
                            : agreement > 0 ? "DESCRIPTION_SOME_OVERLAP" : "DESCRIPTION_NO_OVERLAP";
            case "CHARACTERISTICS" -> {
                if (!characteristicsAvailable) {
                    yield "CHARACTERISTICS_NOT_PROVIDED";
                }
                if (characteristicConflict) {
                    yield "CHARACTERISTICS_CONFLICT";
                }
                if (agreement >= 0.5) {
                    yield "CHARACTERISTICS_MATCH";
                }
                yield agreement > 0 ? "CHARACTERISTICS_SOME_OVERLAP" : "CHARACTERISTICS_NO_OVERLAP";
            }
            case "DATE" -> dateExplanation(lost.occurredAt(), found.occurredAt());
            case "LOCATION" -> locationUnknown
                    ? "LOCATION_UNKNOWN"
                    : sameLocation
                            ? "LOCATION_SAME"
                            : !locationAvailable
                                    ? "LOCATION_NOT_PROVIDED"
                                    : agreement > 0 ? "LOCATION_SHARED_TERMS" : "LOCATION_NO_OVERLAP";
            default -> throw new IllegalStateException("Unknown matching factor.");
        };
    }

    private String dateExplanation(LocalDateTime left, LocalDateTime right) {
        if (left == null || right == null) {
            return "DATE_UNKNOWN";
        }
        Duration difference = Duration.between(left, right).abs();
        if (difference.compareTo(Duration.ofHours(24)) <= 0) {
            return "DATE_WITHIN_24_HOURS";
        }
        if (difference.compareTo(Duration.ofHours(72)) <= 0) {
            return "DATE_WITHIN_3_DAYS";
        }
        if (difference.compareTo(Duration.ofDays(7)) <= 0) {
            return "DATE_WITHIN_7_DAYS";
        }
        if (difference.compareTo(Duration.ofDays(14)) <= 0) {
            return "DATE_WITHIN_14_DAYS";
        }
        if (difference.compareTo(Duration.ofDays(30)) <= 0) {
            return "DATE_WITHIN_30_DAYS";
        }
        return "DATE_OLDER";
    }

    private double clamp01(double value) {
        return Math.max(0.0, Math.min(1.0, value));
    }

    public record FactorContribution(
            String factorCode,
            BigDecimal contributionPoints,
            String explanationCode) {
    }

    public record ScoreResult(BigDecimal score, List<FactorContribution> factors) {
    }
}
