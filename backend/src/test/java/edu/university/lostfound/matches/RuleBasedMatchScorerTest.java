package edu.university.lostfound.matches;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;
import java.time.LocalDateTime;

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
        assertEquals(5, score.factors().size());
        assertEquals(new BigDecimal("30.00"), factor(score, "CATEGORY").contributionPoints());
        assertEquals(new BigDecimal("25.00"), factor(score, "NAME").contributionPoints());
        assertEquals(new BigDecimal("10.00"), factor(score, "LOCATION").contributionPoints());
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

        assertEquals(new BigDecimal("70.00"), score.score());
        assertEquals("CATEGORY_DIFFERENT", factor(score, "CATEGORY").explanationCode());
    }

    @Test
    void nameSimilarityUsesJaccardRatherThanExactTitleEquality() {
        RuleBasedMatchScorer.ScoreResult score = scorer.score(
                report(1, "LOST", "Black leather wallet", "", null),
                report(2, "FOUND", "Leather wallet", "", null),
                new MatchWeights(
                        BigDecimal.ZERO,
                        new BigDecimal("100"),
                        BigDecimal.ZERO,
                        BigDecimal.ZERO,
                        BigDecimal.ZERO));

        assertEquals(new BigDecimal("66.67"), score.score());
        assertEquals("NAME_SHARED_WORDS", factor(score, "NAME").explanationCode());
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
                new BigDecimal("100"),
                BigDecimal.ZERO);

        assertEquals(new BigDecimal("100.00"), scorer.score(lost, withinOneDay, dateOnly).score());
        assertEquals(new BigDecimal("75.00"), scorer.score(lost, withinThreeDays, dateOnly).score());
        assertEquals(new BigDecimal("0.00"), scorer.score(lost, outsideWindow, dateOnly).score());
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
                new BigDecimal("30"),
                new BigDecimal("25"),
                new BigDecimal("20"),
                new BigDecimal("15"),
                new BigDecimal("10"));
    }

    private RuleBasedMatchScorer.FactorContribution factor(
            RuleBasedMatchScorer.ScoreResult score,
            String factorCode) {
        return score.factors().stream()
                .filter(factor -> factor.factorCode().equals(factorCode))
                .findFirst()
                .orElseThrow();
    }
}
