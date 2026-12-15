package edu.university.lostfound.matches;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.Normalizer;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

import org.springframework.stereotype.Component;

@Component
public class RuleBasedMatchScorer {

    private static final Pattern WORDS = Pattern.compile("[^\\p{L}\\p{N}]+");
    private static final List<String> FACTORS = List.of(
            "CATEGORY",
            "NAME",
            "DESCRIPTION",
            "CHARACTERISTICS",
            "DATE",
            "LOCATION");
    private static final String GENERIC_CATEGORY = "OTHER";

    private static final Set<String> STOP_WORDS = Set.of(
            "a", "an", "and", "are", "as", "at", "be", "been", "before", "by", "containing",
            "contains", "demonstration", "deposited", "description", "desk", "during", "flagged",
            "for", "found", "from", "has", "have", "held", "in", "inside", "is", "item", "items",
            "it", "its", "kept", "left", "lost", "moderation", "near", "need", "of", "on", "or",
            "owner", "potentially", "property", "public", "queue", "report", "reports", "storage",
            "submitted", "temporarily", "that", "the", "their", "this", "to", "was", "were",
            "where", "which", "will", "with", "without");

    private static final Map<String, String> SYNONYMS = Map.ofEntries(
            Map.entry("backpack", "bag"),
            Map.entry("backpacks", "bag"),
            Map.entry("rucksack", "bag"),
            Map.entry("knapsack", "bag"),
            Map.entry("handbag", "bag"),
            Map.entry("cellphone", "phone"),
            Map.entry("smartphone", "phone"),
            Map.entry("mobile", "phone"),
            Map.entry("telephone", "phone"),
            Map.entry("textbook", "book"),
            Map.entry("textbooks", "book"),
            Map.entry("notebooks", "notebook"),
            Map.entry("handwriting", "handwrit"),
            Map.entry("handwritten", "handwrit"),
            Map.entry("handwrite", "handwrit"),
            Map.entry("handwriten", "handwrit"),
            Map.entry("glasses", "glasses"),
            Map.entry("eyeglasses", "glasses"),
            Map.entry("spectacles", "glasses"),
            Map.entry("sunglasses", "sunglasses"),
            Map.entry("sunglass", "sunglasses"),
            Map.entry("gray", "grey"),
            Map.entry("transparent", "clear"),
            Map.entry("colour", "color"),
            Map.entry("wooden", "wood"),
            Map.entry("metallic", "metal"),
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
            Map.entry("earbuds", "earbud"),
            Map.entry("earphone", "earbud"),
            Map.entry("earphones", "earbud"),
            Map.entry("headphones", "headphone"),
            Map.entry("headphone", "headphone"),
            Map.entry("calculator", "calculator"));

    private static final Set<String> CHARACTERISTIC_WORDS = Set.of(
            // Colours and finishes
            "black", "blue", "brown", "silver", "green", "red", "grey", "white", "gold",
            "yellow", "orange", "purple", "pink", "navy", "beige", "clear", "cream",
            "maroon", "turquoise", "violet", "multicolor", "colorful", "bright", "dark", "pale",
            // Materials
            "leather", "metal", "steel", "aluminium", "aluminum", "canvas", "fabric", "denim",
            "plastic", "wood", "glass", "paper", "cardboard", "rubber", "nylon", "polyester",
            "wool", "cotton", "ceramic",
            // Distinguishing conditions, features, and sizes
            "handwrit", "crack", "tear", "scratch", "fold", "scientific", "wireless",
            "prescription", "reuse", "insulated", "pad", "print", "sticker", "zipper",
            "strap", "handle", "cover", "sleeve", "pocket", "label", "engraving", "engraved",
            "stain", "faded", "broken", "missing", "sliding", "hard", "soft", "thin",
            "thick", "medium", "small", "large", "mini", "portable", "travel", "waterproof",
            "recharge", "branded", "logo", "round", "square", "striped", "plain");

    public ScoreResult score(MatchingReport lost, MatchingReport found, MatchWeights weights) {
        if (!"LOST".equals(lost.reportKind()) || !"FOUND".equals(found.reportKind())) {
            throw new IllegalArgumentException("Matching requires one lost and one found report.");
        }
        if (weights.total().signum() <= 0
                || weights.category().signum() < 0
                || weights.name().signum() < 0
                || weights.description().signum() < 0
                || weights.characteristics().signum() < 0
                || weights.date().signum() < 0
                || weights.location().signum() < 0) {
            throw new IllegalArgumentException("Matching weights must be non-negative with a positive total.");
        }

        Set<String> lostTitle = tokens(lost.title());
        Set<String> foundTitle = tokens(found.title());
        Set<String> lostDescription = tokens(lost.publicDescription());
        Set<String> foundDescription = tokens(found.publicDescription());
        Set<String> lostCharacteristics = characteristics(lostTitle, lostDescription);
        Set<String> foundCharacteristics = characteristics(foundTitle, foundDescription);

        double nameAgreement = weightedOverlap(lostTitle, foundTitle, 0.75);
        double descriptionAgreement = weightedOverlap(lostDescription, foundDescription, 0.65);
        double characteristicAgreement = jaccard(lostCharacteristics, foundCharacteristics);

        List<FactorContribution> contributions = new ArrayList<>();
        for (String code : FACTORS) {
            double agreement = switch (code) {
                case "CATEGORY" -> categoryAgreement(lost.categoryCode(), found.categoryCode());
                case "NAME" -> nameAgreement;
                case "DESCRIPTION" -> descriptionAgreement;
                case "CHARACTERISTICS" -> characteristicAgreement;
                case "DATE" -> dateProximity(lost.occurredAt(), found.occurredAt());
                case "LOCATION" -> locationSimilarity(lost, found);
                default -> throw new IllegalStateException("Unknown matching factor.");
            };
            BigDecimal points = weights.forFactor(code)
                    .multiply(BigDecimal.valueOf(agreement))
                    .multiply(BigDecimal.valueOf(100))
                    .divide(weights.total(), 2, RoundingMode.HALF_UP);
            contributions.add(new FactorContribution(
                    code,
                    points,
                    explanationCode(code, agreement, lost, found)));
        }

        BigDecimal score = contributions.stream()
                .map(FactorContribution::contributionPoints)
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .setScale(2, RoundingMode.HALF_UP);
        return new ScoreResult(score, List.copyOf(contributions));
    }

    private double categoryAgreement(String lostCategory, String foundCategory) {
        if (lostCategory == null || foundCategory == null) {
            return 0.0;
        }
        if (lostCategory.equals(foundCategory)) {
            return GENERIC_CATEGORY.equals(lostCategory) ? 0.5 : 1.0;
        }
        if (GENERIC_CATEGORY.equals(lostCategory) || GENERIC_CATEGORY.equals(foundCategory)) {
            return 0.5;
        }
        return 0.0;
    }

    private double locationSimilarity(MatchingReport lost, MatchingReport found) {
        if (lost.eventLocationId() != null
                && found.eventLocationId() != null
                && lost.eventLocationId().equals(found.eventLocationId())) {
            return 1.0;
        }
        return jaccard(
                tokens(lost.eventLocationDescription()),
                tokens(found.eventLocationDescription()));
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
            return 0.75;
        }
        if (difference.compareTo(Duration.ofDays(7)) <= 0) {
            return 0.50;
        }
        if (difference.compareTo(Duration.ofDays(14)) <= 0) {
            return 0.25;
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
            MatchingReport lost,
            MatchingReport found) {
        return switch (factorCode) {
            case "CATEGORY" -> agreement >= 1.0
                    ? "CATEGORY_SAME"
                    : agreement > 0.0 ? "CATEGORY_BROAD_MATCH" : "CATEGORY_DIFFERENT";
            case "NAME" -> agreement >= 0.75 ? "NAME_CLOSE" : agreement > 0 ? "NAME_SHARED_WORDS" : "NAME_NO_OVERLAP";
            case "DESCRIPTION" -> agreement >= 0.5
                    ? "DESCRIPTION_SHARED_TERMS"
                    : agreement > 0 ? "DESCRIPTION_SOME_OVERLAP" : "DESCRIPTION_NO_OVERLAP";
            case "CHARACTERISTICS" -> {
                if (agreement >= 0.5) {
                    yield "CHARACTERISTICS_MATCH";
                }
                yield agreement > 0 ? "CHARACTERISTICS_SOME_OVERLAP" : "CHARACTERISTICS_NO_OVERLAP";
            }
            case "DATE" -> dateExplanation(lost.occurredAt(), found.occurredAt());
            case "LOCATION" -> lost.eventLocationId() != null
                    && lost.eventLocationId().equals(found.eventLocationId())
                    ? "LOCATION_SAME"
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
        return "DATE_OUTSIDE_WINDOW";
    }

    public record FactorContribution(
            String factorCode,
            BigDecimal contributionPoints,
            String explanationCode) {
    }

    public record ScoreResult(BigDecimal score, List<FactorContribution> factors) {
    }
}
