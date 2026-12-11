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
import java.util.Set;
import java.util.regex.Pattern;

import org.springframework.stereotype.Component;

@Component
public class RuleBasedMatchScorer {

    private static final Pattern WORDS = Pattern.compile("[^\\p{L}\\p{N}]+");
    private static final Set<String> STOP_WORDS = Set.of(
            "a", "an", "and", "at", "for", "from", "in", "item", "it", "lost",
            "near", "of", "on", "or", "the", "this", "to", "was", "with", "found");
    private static final List<String> FACTORS =
            List.of("CATEGORY", "NAME", "DESCRIPTION", "DATE", "LOCATION");

    public ScoreResult score(MatchingReport lost, MatchingReport found, MatchWeights weights) {
        if (!"LOST".equals(lost.reportKind()) || !"FOUND".equals(found.reportKind())) {
            throw new IllegalArgumentException("Matching requires one lost and one found report.");
        }
        if (weights.total().signum() <= 0
                || weights.category().signum() < 0
                || weights.name().signum() < 0
                || weights.description().signum() < 0
                || weights.date().signum() < 0
                || weights.location().signum() < 0) {
            throw new IllegalArgumentException("Matching weights must be non-negative with a positive total.");
        }

        List<FactorContribution> contributions = new ArrayList<>();
        for (String code : FACTORS) {
            double agreement = switch (code) {
                case "CATEGORY" -> lost.categoryCode().equals(found.categoryCode()) ? 1.0 : 0.0;
                case "NAME" -> jaccard(tokens(lost.title()), tokens(found.title()));
                case "DESCRIPTION" -> jaccard(
                        tokens(lost.publicDescription()),
                        tokens(found.publicDescription()));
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
        for (String token : WORDS.split(normalized)) {
            if (token.length() > 1 && !STOP_WORDS.contains(token)) {
                result.add(token);
            }
        }
        return result;
    }

    private double jaccard(Set<String> left, Set<String> right) {
        if (left.isEmpty() || right.isEmpty()) {
            return 0.0;
        }
        Set<String> intersection = new HashSet<>(left);
        intersection.retainAll(right);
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
            case "CATEGORY" -> agreement > 0 ? "CATEGORY_SAME" : "CATEGORY_DIFFERENT";
            case "NAME" -> agreement >= 0.75 ? "NAME_CLOSE" : agreement > 0 ? "NAME_SHARED_WORDS" : "NAME_NO_OVERLAP";
            case "DESCRIPTION" -> agreement >= 0.5
                    ? "DESCRIPTION_SHARED_TERMS"
                    : agreement > 0 ? "DESCRIPTION_SOME_OVERLAP" : "DESCRIPTION_NO_OVERLAP";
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
