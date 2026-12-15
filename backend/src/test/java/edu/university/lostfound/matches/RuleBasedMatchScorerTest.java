package edu.university.lostfound.matches;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;

import org.junit.jupiter.api.Test;

class RuleBasedMatchScorerTest {

    private final RuleBasedMatchScorer scorer = new RuleBasedMatchScorer();

    @Test
    void identicalPublicAttributesProduceAFullTransparentScore() {
        RuleBasedMatchScorer.ScoreResult score = scorer.score(
                report(1, "LOST", "Blue leather wallet", "Blue leather wallet with silver clasp", 9L),
                report(2, "FOUND", "Blue leather wallet", "Blue leather wallet with silver clasp", 9L),
                defaultWeights());

        assertEquals(new BigDecimal("100.00"), score.score());
        assertEquals(6, score.factors().size());
        assertEquals(new BigDecimal("25.00"), factor(score, "CATEGORY").contributionPoints());
        assertEquals(new BigDecimal("25.00"), factor(score, "NAME").contributionPoints());
        assertEquals(new BigDecimal("20.00"), factor(score, "CHARACTERISTICS").contributionPoints());
        assertEquals(new BigDecimal("5.00"), factor(score, "LOCATION").contributionPoints());
    }

    @Test
    void categoryMismatchReducesScoreWithoutHidingOtherContributions() {
        MatchingReport lost = report(1, "LOST", "Blue leather wallet", "Blue leather wallet", 9L);
        MatchingReport found = new MatchingReport(
                2,
                "FOUND",
                22,
                4,
                "KEYS",
                "Keys",
                "Blue leather wallet",
                "Blue leather wallet",
                9L,
                "Main library",
                lost.occurredAt(),
                "PUBLISHED",
                null,
                null,
                "AVAILABLE");

        RuleBasedMatchScorer.ScoreResult score = scorer.score(lost, found, defaultWeights());

        assertEquals(new BigDecimal("75.00"), score.score());
        assertEquals("CATEGORY_DIFFERENT", factor(score, "CATEGORY").explanationCode());
    }

    @Test
    void nameSimilarityRewardsContainmentRatherThanExactTitleEquality() {
        RuleBasedMatchScorer.ScoreResult contained = scorer.score(
                report(1, "LOST", "Black leather wallet", "", null),
                report(2, "FOUND", "Leather wallet", "", null),
                nameOnlyWeights());
        assertEquals(new BigDecimal("91.67"), contained.score());
        assertEquals("NAME_CLOSE", factor(contained, "NAME").explanationCode());

        RuleBasedMatchScorer.ScoreResult partial = scorer.score(
                report(1, "LOST", "Black leather wallet", "", null),
                report(2, "FOUND", "Red canvas wallet", "", null),
                nameOnlyWeights());
        assertEquals(new BigDecimal("30.00"), partial.score());
        assertEquals("NAME_SHARED_WORDS", factor(partial, "NAME").explanationCode());
    }

    @Test
    void dateProximityUsesTheDocumentedFourteenDayWindow() {
        MatchingReport lost = report(1, "LOST", "Wallet", "", null);
        MatchingReport withinOneDay = withOccurredAt(report(2, "FOUND", "Other object", "", null),
                lost.occurredAt().plusHours(24));
        MatchingReport withinThreeDays = withOccurredAt(report(3, "FOUND", "Other object", "", null),
                lost.occurredAt().plusHours(72));
        MatchingReport outsideWindow = withOccurredAt(report(4, "FOUND", "Other object", "", null),
                lost.occurredAt().plusDays(15));
        MatchWeights dateOnly = new MatchWeights(
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                new BigDecimal("100"),
                BigDecimal.ZERO);

        assertEquals(new BigDecimal("100.00"), scorer.score(lost, withinOneDay, dateOnly).score());
        assertEquals(new BigDecimal("75.00"), scorer.score(lost, withinThreeDays, dateOnly).score());
        assertEquals(new BigDecimal("0.00"), scorer.score(lost, outsideWindow, dateOnly).score());
    }

    @Test
    void characteristicsAndWordFormsRecognizeATextbookDespiteABroadCategory() {
        MatchingReport lost = new MatchingReport(
                1, "LOST", 21, 6, "OTHER", "Other",
                "Calculus textbook with handwritten notes",
                "Calculus textbook with a blue cover and handwritten notes in the margins. "
                        + "Submitted for moderation as a demonstration queue item.",
                9L, "Teaching Building A, room 101",
                LocalDateTime.of(2026, 12, 12, 1, 5),
                "PUBLISHED", null, "OPEN", null);
        MatchingReport found = new MatchingReport(
                2, "FOUND", 22, 4, "DOCUMENTS", "Documents and cards",
                "Calculus textbook",
                "Calculus textbook with a blue cover and handwritten notes in the margins.",
                9L, "Teaching Building A, room 101",
                LocalDateTime.of(2026, 12, 12, 9, 5),
                "PUBLISHED", null, null, "AVAILABLE");

        RuleBasedMatchScorer.ScoreResult score = scorer.score(lost, found, defaultWeights());

        assertEquals(new BigDecimal("84.38"), score.score());
        assertEquals("CATEGORY_BROAD_MATCH", factor(score, "CATEGORY").explanationCode());
        assertEquals("NAME_CLOSE", factor(score, "NAME").explanationCode());
        assertEquals("CHARACTERISTICS_MATCH", factor(score, "CHARACTERISTICS").explanationCode());
    }

    @Test
    void unrelatedGenericCategoryItemsStayBelowThePotentialThreshold() {
        MatchingReport lost = new MatchingReport(
                1, "LOST", 21, 6, "OTHER", "Other",
                "Calculus textbook with handwritten notes",
                "Calculus textbook with a blue cover and handwritten notes in the margins.",
                9L, "Main Library",
                LocalDateTime.of(2026, 12, 12, 1, 5),
                "PUBLISHED", null, "OPEN", null);
        MatchingReport found = new MatchingReport(
                2, "FOUND", 22, 6, "OTHER", "Other",
                "Metal water bottle with stickers",
                "Blue metal water bottle covered in travel stickers. Found near the water station.",
                9L, "Main Library",
                LocalDateTime.of(2026, 12, 12, 3, 5),
                "PUBLISHED", null, null, "AVAILABLE");

        RuleBasedMatchScorer.ScoreResult score = scorer.score(lost, found, defaultWeights());

        assertTrue(score.score().compareTo(new BigDecimal("45.00")) < 0, score.score().toPlainString());
        assertEquals("CHARACTERISTICS_SOME_OVERLAP", factor(score, "CHARACTERISTICS").explanationCode());
    }

    @Test
    void datesAndLocationsAreSupportingSignalsNotHardRequirements() {
        MatchingReport lost = new MatchingReport(
                1, "LOST", 21, 3, "BAGS", "Bags",
                "Blue leather wallet", "Blue leather wallet with silver clasp",
                9L, "Main Library",
                LocalDateTime.of(2026, 10, 1, 10, 0),
                "PUBLISHED", null, "OPEN", null);
        MatchingReport found = new MatchingReport(
                2, "FOUND", 22, 3, "BAGS", "Bags",
                "Blue leather wallet", "Blue leather wallet with silver clasp",
                11L, "Sports Field",
                LocalDateTime.of(2026, 12, 1, 10, 0),
                "PUBLISHED", null, null, "AVAILABLE");

        RuleBasedMatchScorer.ScoreResult score = scorer.score(lost, found, defaultWeights());

        assertEquals(new BigDecimal("90.00"), score.score());
        assertEquals("DATE_OUTSIDE_WINDOW", factor(score, "DATE").explanationCode());
        assertEquals("LOCATION_NO_OVERLAP", factor(score, "LOCATION").explanationCode());
    }

    @Test
    void scoringIsDeterministicAndSymmetricAcrossReportOrder() {
        AttributeSet first = new AttributeSet(
                "BAGS", "Bags", "Blue leather wallet", "Blue leather wallet with silver clasp",
                9L, "Main Library", LocalDateTime.of(2026, 12, 1, 10, 0));
        AttributeSet second = new AttributeSet(
                "DOCUMENTS", "Documents and cards", "Blue leather wallet with a silver clasp",
                "Blue leather wallet with silver clasp and a small tear", 11L, "North Library",
                LocalDateTime.of(2026, 12, 3, 11, 0));

        RuleBasedMatchScorer.ScoreResult forward =
                scorer.score(attributeReport(1, "LOST", first), attributeReport(2, "FOUND", second), defaultWeights());
        RuleBasedMatchScorer.ScoreResult backward =
                scorer.score(attributeReport(1, "LOST", second), attributeReport(2, "FOUND", first), defaultWeights());

        assertEquals(forward.score(), backward.score());
        assertEquals(
                forward.factors().stream()
                        .sorted(Comparator.comparing(RuleBasedMatchScorer.FactorContribution::factorCode))
                        .toList(),
                backward.factors().stream()
                        .sorted(Comparator.comparing(RuleBasedMatchScorer.FactorContribution::factorCode))
                        .toList());
    }

    @Test
    void matchingRejectsInvalidReportKindsAndZeroTotalWeights() {
        MatchingReport lost = report(1, "LOST", "Wallet", "leather", null);
        MatchingReport invalidFound = report(2, "LOST", "Wallet", "leather", null);

        assertThrows(IllegalArgumentException.class, () -> scorer.score(lost, invalidFound, defaultWeights()));
        assertThrows(
                IllegalArgumentException.class,
                () -> scorer.score(
                        lost,
                        report(3, "FOUND", "Wallet", "leather", null),
                        new MatchWeights(
                                BigDecimal.ZERO,
                                BigDecimal.ZERO,
                                BigDecimal.ZERO,
                                BigDecimal.ZERO,
                                BigDecimal.ZERO,
                                BigDecimal.ZERO)));
    }

    private MatchingReport report(
            long id,
            String kind,
            String title,
            String description,
            Long locationId) {
        return new MatchingReport(
                id,
                kind,
                id + 20,
                3,
                "BAGS",
                "Bags",
                title,
                description,
                locationId,
                locationId == null ? "North library entrance" : "Main library",
                LocalDateTime.of(2026, 12, 1, 10, 0),
                "PUBLISHED",
                null,
                "LOST".equals(kind) ? "OPEN" : null,
                "FOUND".equals(kind) ? "AVAILABLE" : null);
    }

    private MatchingReport attributeReport(long id, String kind, AttributeSet attributes) {
        return new MatchingReport(
                id,
                kind,
                id + 20,
                3,
                attributes.categoryCode(),
                attributes.categoryName(),
                attributes.title(),
                attributes.description(),
                attributes.locationId(),
                attributes.locationDescription(),
                attributes.occurredAt(),
                "PUBLISHED",
                null,
                "LOST".equals(kind) ? "OPEN" : null,
                "FOUND".equals(kind) ? "AVAILABLE" : null);
    }

    private MatchingReport withOccurredAt(MatchingReport report, LocalDateTime occurredAt) {
        return new MatchingReport(
                report.reportId(),
                report.reportKind(),
                report.reporterId(),
                report.categoryId(),
                report.categoryCode(),
                report.categoryName(),
                report.title(),
                report.publicDescription(),
                report.eventLocationId(),
                report.eventLocationDescription(),
                occurredAt,
                report.publicationStatus(),
                report.expiresAt(),
                report.recoveryStatus(),
                report.foundItemStatus());
    }

    private MatchWeights defaultWeights() {
        return new MatchWeights(
                new BigDecimal("25"),
                new BigDecimal("25"),
                new BigDecimal("20"),
                new BigDecimal("20"),
                new BigDecimal("5"),
                new BigDecimal("5"));
    }

    private MatchWeights nameOnlyWeights() {
        return new MatchWeights(
                BigDecimal.ZERO,
                new BigDecimal("100"),
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                BigDecimal.ZERO);
    }

    private RuleBasedMatchScorer.FactorContribution factor(
            RuleBasedMatchScorer.ScoreResult score,
            String factorCode) {
        return score.factors().stream()
                .filter(factor -> factor.factorCode().equals(factorCode))
                .findFirst()
                .orElseThrow();
    }

    private record AttributeSet(
            String categoryCode,
            String categoryName,
            String title,
            String description,
            Long locationId,
            String locationDescription,
            LocalDateTime occurredAt) {
    }
}
