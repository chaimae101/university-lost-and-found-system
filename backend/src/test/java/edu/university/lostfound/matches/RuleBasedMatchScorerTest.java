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

    private static final BigDecimal MINIMUM = new BigDecimal("45.00");
    private static final BigDecimal STRONG = new BigDecimal("75.00");
    private static final LocalDateTime BASE_TIME = LocalDateTime.of(2026, 12, 1, 10, 0);

    private final RuleBasedMatchScorer scorer = new RuleBasedMatchScorer();

    @Test
    void identicalWatchPhotoAndDetailsProduceAFullTransparentScore() {
        MatchingReport lost = report(
                1, "LOST", "ELECTRONICS", "Electronics",
                "Black Casio wristwatch",
                "Black Casio wristwatch with a silver case and metal strap.",
                9L, "Main Library", BASE_TIME);
        MatchingReport found = report(
                2, "FOUND", "ELECTRONICS", "Electronics",
                "Black Casio wristwatch",
                "Black Casio wristwatch with a silver case and metal strap.",
                9L, "Main Library", BASE_TIME.plusHours(1));

        RuleBasedMatchScorer.ScoreResult score = scorer.score(
                lost, found, defaultWeights(), VisualComparison.of(1.0, 1));

        assertEquals(new BigDecimal("100.00"), score.score());
        assertEquals(7, score.factors().size());
        assertEquals(new BigDecimal("30.00"), factor(score, "IMAGE").contributionPoints());
        assertEquals(new BigDecimal("15.00"), factor(score, "CATEGORY").contributionPoints());
        assertEquals(new BigDecimal("15.00"), factor(score, "NAME").contributionPoints());
        assertEquals(new BigDecimal("15.00"), factor(score, "DESCRIPTION").contributionPoints());
        assertEquals(new BigDecimal("15.00"), factor(score, "CHARACTERISTICS").contributionPoints());
        assertEquals(new BigDecimal("5.00"), factor(score, "DATE").contributionPoints());
        assertEquals(new BigDecimal("5.00"), factor(score, "LOCATION").contributionPoints());
        assertEquals("IMAGE_VERY_SIMILAR", factor(score, "IMAGE").explanationCode());
        assertTrue(isStrong(score));
    }

    @Test
    void sameWatchWithADifferentPhotoStillMatchesFromOtherSignals() {
        MatchingReport lost = report(
                1, "LOST", "CLOTHING", "Clothing and accessories",
                "Black wristwatch",
                "Black wristwatch with a silver frame and metal strap.",
                9L, "Main Library", BASE_TIME);
        MatchingReport found = report(
                2, "FOUND", "CLOTHING", "Clothing and accessories",
                "Black watch",
                "Black watch with a silver case and metal strap.",
                9L, "Main Library", BASE_TIME.plusHours(2));

        RuleBasedMatchScorer.ScoreResult score = scorer.score(
                lost, found, defaultWeights(), VisualComparison.of(0.60, 1));

        assertEquals("IMAGE_SIMILAR", factor(score, "IMAGE").explanationCode());
        assertEquals("CHARACTERISTICS_MATCH", factor(score, "CHARACTERISTICS").explanationCode());
        assertTrue(score.score().compareTo(STRONG) >= 0, score.score().toPlainString());
    }

    @Test
    void differentAngleAndLightingStillKeepTheCandidateAboveTheMinimum() {
        MatchingReport lost = report(
                1, "LOST", "ELECTRONICS", "Electronics",
                "Black Casio wristwatch",
                "Black Casio wristwatch with a silver case and metal strap.",
                9L, "Main Library", BASE_TIME);
        MatchingReport found = report(
                2, "FOUND", "ELECTRONICS", "Electronics",
                "Black Casio wristwatch",
                "Black Casio wristwatch with a silver case and metal strap.",
                9L, "Main Library", BASE_TIME.plusHours(4));

        RuleBasedMatchScorer.ScoreResult identical = scorer.score(
                lost, found, defaultWeights(), VisualComparison.of(0.98, 1));
        RuleBasedMatchScorer.ScoreResult angled = scorer.score(
                lost, found, defaultWeights(), VisualComparison.of(0.52, 1));

        assertEquals("IMAGE_SOME_SIMILARITY", factor(angled, "IMAGE").explanationCode());
        assertTrue(angled.score().compareTo(MINIMUM) >= 0, angled.score().toPlainString());
        assertTrue(angled.score().compareTo(identical.score()) < 0);
    }

    @Test
    void sameItemNameInADifferentCategoryStillMatches() {
        MatchingReport lost = report(
                1, "LOST", "BAGS", "Bags",
                "Blue backpack",
                "Navy-blue canvas backpack with a padded laptop sleeve and a torn side pocket.",
                9L, "Main Library", BASE_TIME);
        MatchingReport found = report(
                2, "FOUND", "ELECTRONICS", "Electronics",
                "Blue backpack",
                "Blue canvas backpack with a padded laptop sleeve and a torn side pocket.",
                9L, "Main Library", BASE_TIME.plusHours(1));

        RuleBasedMatchScorer.ScoreResult score = scorer.score(
                lost, found, defaultWeights(), VisualComparison.of(0.85, 1));

        assertEquals("CATEGORY_DIFFERENT", factor(score, "CATEGORY").explanationCode());
        assertEquals(new BigDecimal("0.00"), factor(score, "CATEGORY").contributionPoints());
        assertTrue(score.score().compareTo(STRONG) >= 0, score.score().toPlainString());
    }

    @Test
    void synonymsCoverWatchesBackpacksAndPhones() {
        MatchingReport lostWatch = report(
                1, "LOST", "CLOTHING", "Clothing and accessories",
                "Black wristwatch",
                "Dark wristwatch with a silver-colored frame and metal band.",
                9L, "Main Library", BASE_TIME);
        MatchingReport foundWatch = report(
                2, "FOUND", "CLOTHING", "Clothing and accessories",
                "Watch",
                "Black watch with a silver-colored case and metallic strap.",
                9L, "Main Library", BASE_TIME.plusHours(1));
        RuleBasedMatchScorer.ScoreResult watch = scorer.score(
                lostWatch, foundWatch, defaultWeights(), VisualComparison.of(0.55, 1));
        assertEquals("DESCRIPTION_SHARED_TERMS", factor(watch, "DESCRIPTION").explanationCode());
        assertEquals("CHARACTERISTICS_MATCH", factor(watch, "CHARACTERISTICS").explanationCode());
        assertTrue(watch.score().compareTo(STRONG) >= 0, watch.score().toPlainString());

        MatchingReport lostBag = report(
                3, "LOST", "BAGS", "Bags",
                "Black backpack",
                "Black school bag with padded straps and a laptop sleeve.",
                9L, "Main Library", BASE_TIME);
        MatchingReport foundBag = report(
                4, "FOUND", "BAGS", "Bags",
                "School bag",
                "Dark backpack with a padded strap and laptop sleeve.",
                9L, "Main Library", BASE_TIME.plusHours(1));
        RuleBasedMatchScorer.ScoreResult bag = scorer.score(
                lostBag, foundBag, defaultWeights(), VisualComparison.of(0.62, 1));
        assertTrue(bag.score().compareTo(STRONG) >= 0, bag.score().toPlainString());
        assertEquals("DESCRIPTION_SHARED_TERMS", factor(bag, "DESCRIPTION").explanationCode());

        MatchingReport lostPhone = report(
                5, "LOST", "ELECTRONICS", "Electronics",
                "Smartphone",
                "Black smartphone with a cracked screen and blue case.",
                9L, "Main Library", BASE_TIME);
        MatchingReport foundPhone = report(
                6, "FOUND", "ELECTRONICS", "Electronics",
                "Mobile phone",
                "Dark cell phone with a cracked screen and blue cover.",
                9L, "Main Library", BASE_TIME.plusHours(1));
        RuleBasedMatchScorer.ScoreResult phone = scorer.score(
                lostPhone, foundPhone, defaultWeights(), VisualComparison.of(0.70, 1));
        assertTrue(phone.score().compareTo(STRONG) >= 0, phone.score().toPlainString());
        assertEquals("NAME_CLOSE", factor(phone, "NAME").explanationCode());
    }

    @Test
    void sameCategoryButUnrelatedObjectsStayBelowTheMinimum() {
        MatchingReport lost = report(
                1, "LOST", "ELECTRONICS", "Electronics",
                "Black laptop with charger",
                "Black laptop with a charger in a padded sleeve.",
                9L, "Main Library", BASE_TIME);
        MatchingReport found = report(
                2, "FOUND", "ELECTRONICS", "Electronics",
                "White headphones",
                "White wireless headphones in a padded case.",
                9L, "Main Library", BASE_TIME.plusHours(2));

        RuleBasedMatchScorer.ScoreResult score = scorer.score(
                lost, found, defaultWeights(), VisualComparison.of(0.08, 1));

        assertTrue(score.score().compareTo(MINIMUM) < 0, score.score().toPlainString());
    }

    @Test
    void differentLocationsDoNotBlockAnOtherwiseStrongMatch() {
        MatchingReport lost = report(
                1, "LOST", "CLOTHING", "Clothing and accessories",
                "Black Casio wristwatch",
                "Black Casio wristwatch with a silver case and metal strap.",
                9L, "Main Library, second floor", BASE_TIME);
        MatchingReport found = report(
                2, "FOUND", "CLOTHING", "Clothing and accessories",
                "Black Casio wristwatch",
                "Black Casio wristwatch with a silver case and metal strap.",
                11L, "Sports Field entrance", BASE_TIME.plusHours(1));

        RuleBasedMatchScorer.ScoreResult score = scorer.score(
                lost, found, defaultWeights(), VisualComparison.of(0.90, 1));

        assertEquals("LOCATION_NO_OVERLAP", factor(score, "LOCATION").explanationCode());
        assertTrue(score.score().compareTo(STRONG) >= 0, score.score().toPlainString());
    }

    @Test
    void differentDatesDoNotBlockAnOtherwiseStrongMatch() {
        MatchingReport lost = report(
                1, "LOST", "CLOTHING", "Clothing and accessories",
                "Black Casio wristwatch",
                "Black Casio wristwatch with a silver case and metal strap.",
                9L, "Main Library", BASE_TIME);
        MatchingReport found = report(
                2, "FOUND", "CLOTHING", "Clothing and accessories",
                "Black Casio wristwatch",
                "Black Casio wristwatch with a silver case and metal strap.",
                9L, "Main Library", BASE_TIME.plusDays(45));

        RuleBasedMatchScorer.ScoreResult score = scorer.score(
                lost, found, defaultWeights(), VisualComparison.of(0.90, 1));

        assertEquals("DATE_OLDER", factor(score, "DATE").explanationCode());
        assertTrue(score.score().compareTo(STRONG) >= 0, score.score().toPlainString());
    }

    @Test
    void matchingWithoutPhotosStillWorksAndSpreadsTheImageWeight() {
        MatchingReport lost = report(
                1, "LOST", "CLOTHING", "Clothing and accessories",
                "Black Casio wristwatch",
                "Black Casio wristwatch with a silver case and metal strap.",
                9L, "Main Library", BASE_TIME);
        MatchingReport found = report(
                2, "FOUND", "CLOTHING", "Clothing and accessories",
                "Black Casio wristwatch",
                "Black Casio wristwatch with a silver case and metal strap.",
                9L, "Main Library", BASE_TIME.plusHours(1));

        RuleBasedMatchScorer.ScoreResult score = scorer.score(
                lost, found, defaultWeights(), VisualComparison.unavailable());

        assertEquals(new BigDecimal("100.00"), score.score());
        assertEquals("IMAGE_NOT_PROVIDED", factor(score, "IMAGE").explanationCode());
        assertEquals(new BigDecimal("0.00"), factor(score, "IMAGE").contributionPoints());
        assertTrue(isStrong(score));

        // With only category and name agreeing, a photo-less pair stays unlikely.
        MatchingReport weakLost = report(
                3, "LOST", "CLOTHING", "Clothing and accessories",
                "Black Casio wristwatch", "Black Casio wristwatch",
                9L, "Main Library", BASE_TIME);
        MatchingReport weakFound = report(
                4, "FOUND", "CLOTHING", "Clothing and accessories",
                "White Fossil watch", "White Fossil watch",
                11L, "Sports Field", BASE_TIME.plusDays(40));
        RuleBasedMatchScorer.ScoreResult weak = scorer.score(
                weakLost, weakFound, defaultWeights(), VisualComparison.unavailable());
        assertTrue(weak.score().compareTo(MINIMUM) < 0, weak.score().toPlainString());
    }

    @Test
    void matchingWithoutDescriptionsStillWorks() {
        MatchingReport lost = report(
                1, "LOST", "ELECTRONICS", "Electronics",
                "Black Casio watch", "",
                9L, "Main Library", BASE_TIME);
        MatchingReport found = report(
                2, "FOUND", "ELECTRONICS", "Electronics",
                "Black Casio watch", "   ",
                9L, "Main Library", BASE_TIME.plusHours(1));

        RuleBasedMatchScorer.ScoreResult withPhoto = scorer.score(
                lost, found, defaultWeights(), VisualComparison.of(0.85, 1));
        assertEquals("DESCRIPTION_NOT_PROVIDED", factor(withPhoto, "DESCRIPTION").explanationCode());
        assertEquals(new BigDecimal("0.00"), factor(withPhoto, "DESCRIPTION").contributionPoints());
        assertTrue(withPhoto.score().compareTo(STRONG) >= 0, withPhoto.score().toPlainString());

        RuleBasedMatchScorer.ScoreResult withoutPhoto = scorer.score(
                lost, found, defaultWeights(), VisualComparison.unavailable());
        assertTrue(withoutPhoto.score().compareTo(STRONG) >= 0, withoutPhoto.score().toPlainString());
    }

    @Test
    void differentBrandsAndColoursStayUnlikely() {
        MatchingReport lost = report(
                1, "LOST", "CLOTHING", "Clothing and accessories",
                "Black Casio watch",
                "Black Casio watch with a metal strap.",
                9L, "Main Library", BASE_TIME);
        MatchingReport found = report(
                2, "FOUND", "CLOTHING", "Clothing and accessories",
                "Silver Fossil watch",
                "Silver Fossil watch with a leather strap.",
                9L, "Main Library", BASE_TIME.plusHours(1));

        RuleBasedMatchScorer.ScoreResult score = scorer.score(
                lost, found, defaultWeights(), VisualComparison.of(0.10, 1));

        assertEquals("NAME_DIFFERENT_DETAILS", factor(score, "NAME").explanationCode());
        assertEquals("CHARACTERISTICS_CONFLICT", factor(score, "CHARACTERISTICS").explanationCode());
        assertTrue(score.score().compareTo(MINIMUM) < 0, score.score().toPlainString());
    }

    @Test
    void dateProximityUsesGradualSupportingBands() {
        MatchingReport lost = report(
                1, "LOST", "CLOTHING", "Clothing and accessories",
                "Wallet", "Leather wallet", 9L, "Main Library", BASE_TIME);
        MatchWeights dateOnly = new MatchWeights(
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                new BigDecimal("100"),
                BigDecimal.ZERO);

        assertEquals(new BigDecimal("100.00"), scorer.score(
                lost, withOccurredAt(report(2, "FOUND", "CLOTHING", "Clothing and accessories",
                        "Other", "Other", 9L, "Main Library", BASE_TIME), BASE_TIME.plusHours(24)),
                dateOnly).score());
        assertEquals(new BigDecimal("80.00"), scorer.score(
                lost, withOccurredAt(report(3, "FOUND", "CLOTHING", "Clothing and accessories",
                        "Other", "Other", 9L, "Main Library", BASE_TIME), BASE_TIME.plusHours(72)),
                dateOnly).score());
        assertEquals(new BigDecimal("60.00"), scorer.score(
                lost, withOccurredAt(report(4, "FOUND", "CLOTHING", "Clothing and accessories",
                        "Other", "Other", 9L, "Main Library", BASE_TIME), BASE_TIME.plusDays(7)),
                dateOnly).score());
        assertEquals(new BigDecimal("40.00"), scorer.score(
                lost, withOccurredAt(report(5, "FOUND", "CLOTHING", "Clothing and accessories",
                        "Other", "Other", 9L, "Main Library", BASE_TIME), BASE_TIME.plusDays(14)),
                dateOnly).score());
        assertEquals(new BigDecimal("20.00"), scorer.score(
                lost, withOccurredAt(report(6, "FOUND", "CLOTHING", "Clothing and accessories",
                        "Other", "Other", 9L, "Main Library", BASE_TIME), BASE_TIME.plusDays(30)),
                dateOnly).score());
        assertEquals(new BigDecimal("0.00"), scorer.score(
                lost, withOccurredAt(report(7, "FOUND", "CLOTHING", "Clothing and accessories",
                        "Other", "Other", 9L, "Main Library", BASE_TIME), BASE_TIME.plusDays(31)),
                dateOnly).score());
    }

    @Test
    void characteristicsAndWordFormsRecognizeATextbookDespiteABroadCategory() {
        MatchingReport lost = report(
                1, "LOST", "OTHER", "Other",
                "Calculus textbook with handwritten notes",
                "Calculus textbook with a blue cover and handwritten notes in the margins. "
                        + "Submitted for moderation as a demonstration queue item.",
                9L, "Teaching Building A, room 101", BASE_TIME);
        MatchingReport found = report(
                2, "FOUND", "DOCUMENTS", "Documents and cards",
                "Calculus textbook",
                "Calculus textbook with a blue cover and handwritten notes in the margins.",
                9L, "Teaching Building A, room 101", BASE_TIME.plusHours(8));

        RuleBasedMatchScorer.ScoreResult score = scorer.score(
                lost, found, defaultWeights(), VisualComparison.unavailable());

        assertEquals("CATEGORY_BROAD_MATCH", factor(score, "CATEGORY").explanationCode());
        assertEquals("NAME_CLOSE", factor(score, "NAME").explanationCode());
        assertEquals("CHARACTERISTICS_MATCH", factor(score, "CHARACTERISTICS").explanationCode());
        assertTrue(score.score().compareTo(STRONG) >= 0, score.score().toPlainString());
    }

    @Test
    void nameSimilarityRewardsContainmentRatherThanExactTitleEquality() {
        MatchingReport lost = report(
                1, "LOST", "BAGS", "Bags", "Black leather wallet", "", 9L, "Main Library", BASE_TIME);
        MatchingReport contained = report(
                2, "FOUND", "BAGS", "Bags", "Leather wallet", "", 9L, "Main Library", BASE_TIME);
        MatchingReport conflicting = report(
                3, "FOUND", "BAGS", "Bags", "Red canvas wallet", "", 9L, "Main Library", BASE_TIME);

        RuleBasedMatchScorer.ScoreResult containedScore = scorer.score(
                lost, contained, nameOnlyWeights(), VisualComparison.unavailable());
        assertEquals(new BigDecimal("91.67"), containedScore.score());
        assertEquals("NAME_CLOSE", factor(containedScore, "NAME").explanationCode());

        RuleBasedMatchScorer.ScoreResult conflictingScore = scorer.score(
                lost, conflicting, nameOnlyWeights(), VisualComparison.unavailable());
        assertEquals(new BigDecimal("5.00"), conflictingScore.score());
        assertEquals("NAME_DIFFERENT_DETAILS", factor(conflictingScore, "NAME").explanationCode());
    }

    @Test
    void scoringIsDeterministicAndSymmetricAcrossReportOrder() {
        MatchingReport lost = report(
                1, "LOST", "BAGS", "Bags",
                "Blue leather wallet", "Blue leather wallet with silver clasp",
                9L, "Main Library", BASE_TIME);
        MatchingReport found = report(
                2, "FOUND", "DOCUMENTS", "Documents and cards",
                "Blue leather wallet with a silver clasp",
                "Blue leather wallet with silver clasp and a small tear",
                11L, "North Library", BASE_TIME.plusDays(2));
        // Swapped report order and kinds: the second report of the first call
        // becomes the lost side and the first becomes the found side.
        MatchingReport swappedLost = report(
                2, "LOST", "DOCUMENTS", "Documents and cards",
                "Blue leather wallet with a silver clasp",
                "Blue leather wallet with silver clasp and a small tear",
                11L, "North Library", BASE_TIME.plusDays(2));
        MatchingReport swappedFound = report(
                1, "FOUND", "BAGS", "Bags",
                "Blue leather wallet", "Blue leather wallet with silver clasp",
                9L, "Main Library", BASE_TIME);

        VisualComparison visual = VisualComparison.of(0.64, 2);
        RuleBasedMatchScorer.ScoreResult forward = scorer.score(lost, found, defaultWeights(), visual);
        RuleBasedMatchScorer.ScoreResult backward = scorer.score(swappedLost, swappedFound, defaultWeights(), visual);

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
    void matchingRejectsInvalidReportKindsAndInvalidWeights() {
        MatchingReport lost = report(
                1, "LOST", "BAGS", "Bags", "Wallet", "leather", 9L, "Main Library", BASE_TIME);
        MatchingReport invalidFound = report(
                2, "LOST", "BAGS", "Bags", "Wallet", "leather", 9L, "Main Library", BASE_TIME);

        assertThrows(
                IllegalArgumentException.class,
                () -> scorer.score(lost, invalidFound, defaultWeights(), VisualComparison.unavailable()));
        assertThrows(
                IllegalArgumentException.class,
                () -> scorer.score(
                        lost,
                        report(3, "FOUND", "BAGS", "Bags", "Wallet", "leather", 9L, "Main Library", BASE_TIME),
                        new MatchWeights(
                                BigDecimal.ZERO,
                                BigDecimal.ZERO,
                                BigDecimal.ZERO,
                                BigDecimal.ZERO,
                                BigDecimal.ZERO,
                                BigDecimal.ZERO,
                                BigDecimal.ZERO),
                        VisualComparison.unavailable()));
        assertThrows(
                IllegalArgumentException.class,
                () -> scorer.score(
                        lost,
                        report(4, "FOUND", "BAGS", "Bags", "Wallet", "leather", 9L, "Main Library", BASE_TIME),
                        new MatchWeights(
                                new BigDecimal("-1"),
                                BigDecimal.ZERO,
                                BigDecimal.ZERO,
                                BigDecimal.ZERO,
                                BigDecimal.ZERO,
                                BigDecimal.ZERO,
                                new BigDecimal("10")),
                        VisualComparison.unavailable()));
    }

    @Test
    void unknownLocationNeverEarnsLocationPointsAndIsExplainedSeparately() {
        MatchingReport lost = report(
                1, "LOST", "ELECTRONICS", "Electronics",
                "Black Casio wristwatch",
                "Black Casio wristwatch with a silver case and metal strap.",
                9L, "Main Library", BASE_TIME);
        MatchingReport knownFound = report(
                2, "FOUND", "ELECTRONICS", "Electronics",
                "Black Casio wristwatch",
                "Black Casio wristwatch with a silver case and metal strap.",
                9L, "Main Library", BASE_TIME.plusHours(1));
        MatchingReport unknownFound = withUnknownLocation(knownFound);

        VisualComparison photo = VisualComparison.of(1.0, 1);
        RuleBasedMatchScorer.ScoreResult known = scorer.score(lost, knownFound, defaultWeights(), photo);
        RuleBasedMatchScorer.ScoreResult unknown = scorer.score(lost, unknownFound, defaultWeights(), photo);

        assertEquals(new BigDecimal("5.00"), factor(known, "LOCATION").contributionPoints());
        assertEquals("LOCATION_SAME", factor(known, "LOCATION").explanationCode());
        assertEquals(new BigDecimal("0.00"), factor(unknown, "LOCATION").contributionPoints());
        assertEquals("LOCATION_UNKNOWN", factor(unknown, "LOCATION").explanationCode());
        assertEquals(known.score().subtract(new BigDecimal("5.00")), unknown.score());
        for (String code : List.of("IMAGE", "CATEGORY", "NAME", "DESCRIPTION", "CHARACTERISTICS", "DATE")) {
            assertEquals(
                    factor(known, code).contributionPoints(),
                    factor(unknown, code).contributionPoints(),
                    "Factor " + code + " should not change when a location is unknown");
            assertEquals(
                    factor(known, code).explanationCode(),
                    factor(unknown, code).explanationCode(),
                    "Explanation for " + code + " should not change when a location is unknown");
        }

        // Two unknown locations also score zero and are not treated as matching places.
        RuleBasedMatchScorer.ScoreResult bothUnknown = scorer.score(
                withUnknownLocation(lost), unknownFound, defaultWeights(), photo);
        assertEquals(new BigDecimal("0.00"), factor(bothUnknown, "LOCATION").contributionPoints());
        assertEquals("LOCATION_UNKNOWN", factor(bothUnknown, "LOCATION").explanationCode());
    }

    private MatchingReport withUnknownLocation(MatchingReport report) {
        return new MatchingReport(
                report.reportId(),
                report.reportKind(),
                report.reporterId(),
                report.categoryId(),
                report.categoryCode(),
                report.categoryName(),
                report.title(),
                report.publicDescription(),
                null,
                null,
                report.occurredAt(),
                report.publicationStatus(),
                report.expiresAt(),
                report.recoveryStatus(),
                report.foundItemStatus(),
                report.images(),
                true);
    }

    private boolean isStrong(RuleBasedMatchScorer.ScoreResult score) {
        return score.score().compareTo(STRONG) >= 0;
    }

    private MatchingReport report(
            long id,
            String kind,
            String categoryCode,
            String categoryName,
            String title,
            String description,
            Long locationId,
            String locationDescription,
            LocalDateTime occurredAt) {
        return new MatchingReport(
                id,
                kind,
                id + 20,
                3,
                categoryCode,
                categoryName,
                title,
                description,
                locationId,
                locationDescription,
                occurredAt,
                "PUBLISHED",
                null,
                "LOST".equals(kind) ? "OPEN" : null,
                "FOUND".equals(kind) ? "AVAILABLE" : null,
                List.of());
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
                report.foundItemStatus(),
                report.images());
    }

    private MatchWeights defaultWeights() {
        return new MatchWeights(
                new BigDecimal("30"),
                new BigDecimal("15"),
                new BigDecimal("15"),
                new BigDecimal("15"),
                new BigDecimal("15"),
                new BigDecimal("5"),
                new BigDecimal("5"));
    }

    private MatchWeights nameOnlyWeights() {
        return new MatchWeights(
                BigDecimal.ZERO,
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
}
