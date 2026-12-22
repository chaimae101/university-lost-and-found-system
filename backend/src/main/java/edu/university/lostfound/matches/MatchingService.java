package edu.university.lostfound.matches;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import edu.university.lostfound.auth.AuthApiException;
import edu.university.lostfound.notifications.NotificationService;
import edu.university.lostfound.reports.ReportPage;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class MatchingService {

    private static final Set<String> REVIEW_STATUSES = Set.of("PENDING", "CONFIRMED", "DISMISSED");
    private static final String APPLIED_CONFIGURATION_KEY = "matching.applied_configuration";
    private final MatchingRepository matches;
    private final RuleBasedMatchScorer scorer;
    private final ImageFeatureService imageFeatures;
    private final NotificationService notifications;

    public MatchingService(
            MatchingRepository matches,
            RuleBasedMatchScorer scorer,
            ImageFeatureService imageFeatures,
            NotificationService notifications) {
        this.matches = matches;
        this.scorer = scorer;
        this.imageFeatures = imageFeatures;
        this.notifications = notifications;
    }

    @Transactional
    public void recomputeForReport(long reportId) {
        matches.deactivateCurrentSnapshots(reportId);
        MatchingReport source = matches.findReport(reportId).orElse(null);
        if (!eligible(source)) {
            return;
        }

        MatchingRepository.MatchingSettingsRow settings = matches.matchingSettings();
        for (MatchingReport candidate : matches.findEligibleOpponents(source)) {
            if (!eligible(candidate) || source.reporterId() == candidate.reporterId()) {
                continue;
            }
            MatchingReport lost = "LOST".equals(source.reportKind()) ? source : candidate;
            MatchingReport found = "FOUND".equals(source.reportKind()) ? source : candidate;
            VisualComparison visual = imageFeatures.compare(lost, found);
            RuleBasedMatchScorer.ScoreResult score = scorer.score(lost, found, settings.weights(), visual);
            if (score.score().compareTo(settings.minimumScore()) < 0) {
                continue;
            }
            MatchingRepository.Activation activation = matches.activateOrCreate(
                    lost,
                    found,
                    settings.algorithmVersion(),
                    sourceFingerprint(lost, found, settings),
                    score);
            if (activation.created()) {
                notifications.matchSuggested(lost.reporterId(), activation.suggestionId(), lost.title());
                notifications.matchSuggested(found.reporterId(), activation.suggestionId(), found.title());
            }
        }
    }

    @Transactional
    public int reconcileAll() {
        MatchingRepository.MatchingSettingsRow settings = matches.matchingSettings();
        return reconcile(settings);
    }

    @Transactional
    public boolean reconcileIfNeeded() {
        MatchingRepository.MatchingSettingsRow settings = matches.matchingSettings();
        String reconciledVersion = matches.findSetting("matching.reconciled_version").orElse("");
        String appliedConfiguration = matches.findSetting(APPLIED_CONFIGURATION_KEY).orElse("");
        if (settings.algorithmVersion().equals(reconciledVersion)
                && configurationSignature(settings).equals(appliedConfiguration)) {
            return false;
        }
        reconcile(settings);
        return true;
    }

    /**
     * Reconciles all eligible reports when the stored algorithm version,
     * thresholds, or factor weights differ from what current snapshots were
     * computed with. This keeps scores and visibility in step with settings.
     */
    private void ensureConfigurationApplied(MatchingRepository.MatchingSettingsRow settings) {
        String appliedConfiguration = matches.findSetting(APPLIED_CONFIGURATION_KEY).orElse("");
        if (!configurationSignature(settings).equals(appliedConfiguration)) {
            reconcile(settings);
        }
    }

    private MatchingRepository.MatchingSettingsRow currentSettings() {
        MatchingRepository.MatchingSettingsRow settings = matches.matchingSettings();
        ensureConfigurationApplied(settings);
        return settings;
    }

    private int reconcile(MatchingRepository.MatchingSettingsRow settings) {
        List<Long> reportIds = matches.findRecomputableReportIds();
        for (Long reportId : reportIds) {
            recomputeForReport(reportId);
        }
        matches.updateSetting("matching.reconciled_version", settings.algorithmVersion());
        matches.updateSetting(APPLIED_CONFIGURATION_KEY, configurationSignature(settings));
        return reportIds.size();
    }

    /**
     * Signature of everything that changes match visibility or scores:
     * algorithm version, thresholds, and factor weights.
     */
    private String configurationSignature(MatchingRepository.MatchingSettingsRow settings) {
        return sha256(String.join(
                "|",
                scoringSignature(settings),
                plain(settings.minimumScore()),
                plain(settings.strongScore())));
    }

    /**
     * Signature of what changes computed scores and explanations. It is part
     * of the source fingerprint, so a weight change produces a fresh snapshot
     * instead of reusing an old score; threshold-only changes keep the same
     * snapshot because the score itself did not change.
     */
    private String scoringSignature(MatchingRepository.MatchingSettingsRow settings) {
        return sha256(String.join(
                "|",
                settings.algorithmVersion(),
                plain(settings.imageWeight()),
                plain(settings.categoryWeight()),
                plain(settings.nameWeight()),
                plain(settings.descriptionWeight()),
                plain(settings.characteristicsWeight()),
                plain(settings.dateWeight()),
                plain(settings.locationWeight())));
    }

    private String sha256(String value) {
        try {
            return HexFormat.of().formatHex(
                    MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is required by the Java runtime.", exception);
        }
    }

    private String plain(java.math.BigDecimal value) {
        return value.stripTrailingZeros().toPlainString();
    }

    @Transactional
    public ReportPage<UserMatchResponse> listForUser(long userId, String strength, int page, int size) {
        validatePage(page, size);
        String normalizedStrength = normalizeStrength(strength);
        MatchingRepository.MatchingSettingsRow settings = currentSettings();
        long total = matches.countForUser(
                userId,
                settings.algorithmVersion(),
                settings.minimumScore(),
                settings.strongScore(),
                normalizedStrength);
        List<MatchingRepository.UserMatchCandidate> candidates = matches.listForUser(
                userId,
                settings.algorithmVersion(),
                settings.minimumScore(),
                settings.strongScore(),
                normalizedStrength,
                size,
                (long) page * size);
        return page(userMatches(candidates, userId, settings), page, size, total);
    }

    @Transactional
    public UserMatchResponse getForUser(long suggestionId, long userId) {
        MatchingRepository.MatchingSettingsRow settings = currentSettings();
        MatchingRepository.MatchSuggestionRow suggestion =
                matches.findSuggestion(suggestionId, false).orElseThrow(this::notFound);
        return userMatch(
                new MatchingRepository.UserMatchCandidate(
                        suggestionId,
                        0,
                        0),
                userId,
                settings,
                suggestion);
    }

    @Transactional
    public MatchDismissResponse dismissForUser(long suggestionId, long userId) {
        MatchingRepository.MatchingSettingsRow settings = currentSettings();
        MatchingRepository.MatchSuggestionRow suggestion =
                matches.findSuggestion(suggestionId, true).orElseThrow(this::notFound);
        MatchingReport lost = matches.findReport(suggestion.lostReportId()).orElseThrow(this::notFound);
        MatchingReport found = matches.findReport(suggestion.foundReportId()).orElseThrow(this::notFound);
        ensureCurrentEligible(suggestion, lost, found, settings.minimumScore());
        if (lost.reporterId() != userId && found.reporterId() != userId) {
            throw notFound();
        }
        if ("DISMISSED".equals(suggestion.reviewStatus())) {
            throw notFound();
        }
        matches.dismissForUser(suggestionId, userId);
        return new MatchDismissResponse(suggestionId, true);
    }

    @Transactional
    public ReportPage<AdminMatchSummaryResponse> listForAdmin(
            String reviewStatus,
            String strength,
            int page,
            int size) {
        validatePage(page, size);
        String status = normalizeReviewStatus(reviewStatus);
        String normalizedStrength = normalizeStrength(strength);
        MatchingRepository.MatchingSettingsRow settings = currentSettings();
        long total = matches.countForAdmin(
                status,
                settings.algorithmVersion(),
                settings.minimumScore(),
                settings.strongScore(),
                normalizedStrength);
        List<AdminMatchSummaryResponse> content = matches.listForAdmin(
                        status,
                        settings.algorithmVersion(),
                        settings.minimumScore(),
                        settings.strongScore(),
                        normalizedStrength,
                        size,
                        (long) page * size)
                .stream()
                .map(candidate -> adminSummary(candidate, settings))
                .toList();
        return page(content, page, size, total);
    }

    @Transactional
    public AdminMatchDetailsResponse getForAdmin(long suggestionId) {
        currentSettings();
        MatchingRepository.MatchSuggestionRow suggestion =
                matches.findSuggestion(suggestionId, false).orElseThrow(this::notFound);
        return adminDetails(suggestion);
    }

    @Transactional
    public AdminMatchDetailsResponse review(
            long suggestionId,
            long reviewerId,
            MatchReviewRequest request) {
        MatchingRepository.MatchingSettingsRow settings = currentSettings();
        MatchingRepository.MatchSuggestionRow suggestion =
                matches.findSuggestion(suggestionId, true).orElseThrow(this::notFound);
        MatchingReport lost = matches.findReport(suggestion.lostReportId()).orElseThrow(this::notFound);
        MatchingReport found = matches.findReport(suggestion.foundReportId()).orElseThrow(this::notFound);
        ensureCurrentEligible(suggestion, lost, found, settings.minimumScore());
        if (!"PENDING".equals(suggestion.reviewStatus())) {
            throw conflict("MATCH_ALREADY_REVIEWED", "This possible match has already been reviewed.");
        }

        String target = request.status().name();
        String reason = request.reason().trim();
        if (!matches.confirmOrDismiss(suggestionId, target, reviewerId)) {
            throw conflict("MATCH_REVIEW_CHANGED", "This possible match changed while it was being reviewed.");
        }
        matches.addReviewHistory(suggestionId, target, reviewerId, reason);
        matches.auditReview(reviewerId, suggestionId, target);
        if ("CONFIRMED".equals(target)) {
            if (lost.reporterId() != reviewerId) {
                notifications.matchConfirmed(lost.reporterId(), suggestionId, lost.title());
            }
            if (found.reporterId() != reviewerId && found.reporterId() != lost.reporterId()) {
                notifications.matchConfirmed(found.reporterId(), suggestionId, found.title());
            }
        }
        return adminDetails(matches.findSuggestion(suggestionId, false).orElseThrow(this::notFound));
    }

    @Transactional(readOnly = true)
    public MatchingSettingsResponse getSettings() {
        return settingsResponse(matches.matchingSettings());
    }

    @Transactional
    public MatchingSettingsResponse updateSettings(long actorId, MatchingSettingsRequest request) {
        if (request.minimumScore().compareTo(request.strongScore()) >= 0) {
            throw new AuthApiException(
                    HttpStatus.BAD_REQUEST,
                    "INVALID_MATCH_THRESHOLDS",
                    "The strong match threshold must be higher than the possible match threshold.");
        }
        matches.updateThresholds(
                actorId,
                request.minimumScore().stripTrailingZeros().toPlainString(),
                request.strongScore().stripTrailingZeros().toPlainString());
        matches.auditSettings(
                actorId,
                "Matching thresholds updated: potential " + request.minimumScore()
                        + ", strong " + request.strongScore());
        // Apply the new thresholds right away so newly eligible pairs appear
        // and pairs below the new minimum stop being presented as current.
        MatchingRepository.MatchingSettingsRow updated = matches.matchingSettings();
        reconcile(updated);
        return settingsResponse(updated);
    }

    /**
     * Builds a page of user matches with four batch queries instead of several
     * per row (suggestions, reports, factors, and user dismissals).
     */
    private List<UserMatchResponse> userMatches(
            List<MatchingRepository.UserMatchCandidate> candidates,
            long userId,
            MatchingRepository.MatchingSettingsRow settings) {
        if (candidates.isEmpty()) {
            return List.of();
        }
        List<Long> suggestionIds = candidates.stream()
                .map(MatchingRepository.UserMatchCandidate::suggestionId)
                .toList();
        Map<Long, MatchingRepository.MatchSuggestionRow> suggestions = matches.findSuggestions(suggestionIds);
        Set<Long> reportIds = new HashSet<>();
        for (MatchingRepository.MatchSuggestionRow suggestion : suggestions.values()) {
            reportIds.add(suggestion.lostReportId());
            reportIds.add(suggestion.foundReportId());
        }
        Map<Long, MatchingReport> reports = matches.findReports(reportIds);
        Map<Long, List<MatchFactorResponse>> factors = matches.factorsBySuggestion(suggestionIds);
        Set<Long> dismissed = matches.dismissedSuggestionIds(userId, suggestionIds);
        List<UserMatchResponse> content = new ArrayList<>();
        for (MatchingRepository.UserMatchCandidate candidate : candidates) {
            MatchingRepository.MatchSuggestionRow suggestion = suggestions.get(candidate.suggestionId());
            if (suggestion == null
                    || dismissed.contains(suggestion.suggestionId())
                    || "DISMISSED".equals(suggestion.reviewStatus())) {
                continue;
            }
            MatchingReport lost = reports.get(suggestion.lostReportId());
            MatchingReport found = reports.get(suggestion.foundReportId());
            if (lost == null
                    || found == null
                    || !eligible(lost)
                    || !eligible(found)
                    || !suggestion.currentSnapshot()
                    || suggestion.score().compareTo(settings.minimumScore()) < 0
                    || (lost.reporterId() != userId && found.reporterId() != userId)) {
                continue;
            }
            MatchingReport own = lost.reporterId() == userId ? lost : found;
            MatchingReport other = lost.reporterId() == userId ? found : lost;
            List<MatchFactorResponse> matchFactors = factors
                    .getOrDefault(suggestion.suggestionId(), List.of())
                    .stream()
                    .map(factor -> new MatchFactorResponse(
                            factor.factorCode(),
                            factor.displayName(),
                            factor.contributionPoints(),
                            factor.explanationCode(),
                            explanation(factor.explanationCode())))
                    .toList();
            content.add(new UserMatchResponse(
                    suggestion.suggestionId(),
                    own.reportId(),
                    preview(other),
                    suggestion.score(),
                    strength(suggestion.score(), settings.strongScore()),
                    suggestion.reviewStatus(),
                    suggestion.createdAt(),
                    matchFactors));
        }
        return content;
    }

    private UserMatchResponse userMatch(
            MatchingRepository.UserMatchCandidate candidate,
            long userId,
            MatchingRepository.MatchingSettingsRow settings) {
        MatchingRepository.MatchSuggestionRow suggestion =
                matches.findSuggestion(candidate.suggestionId(), false).orElse(null);
        return suggestion == null ? null : userMatch(candidate, userId, settings, suggestion);
    }

    private UserMatchResponse userMatch(
            MatchingRepository.UserMatchCandidate candidate,
            long userId,
            MatchingRepository.MatchingSettingsRow settings,
            MatchingRepository.MatchSuggestionRow suggestion) {
        MatchingReport lost = matches.findReport(suggestion.lostReportId()).orElse(null);
        MatchingReport found = matches.findReport(suggestion.foundReportId()).orElse(null);
        if (lost == null || found == null || !eligible(lost) || !eligible(found)) {
            throw notFound();
        }
        ensureCurrentEligible(suggestion, lost, found, settings.minimumScore());
        if (lost.reporterId() != userId && found.reporterId() != userId) {
            throw notFound();
        }
        if (matches.isDismissedForUser(suggestion.suggestionId(), userId)) {
            throw notFound();
        }
        if ("DISMISSED".equals(suggestion.reviewStatus())) {
            throw notFound();
        }
        MatchingReport own = lost.reporterId() == userId ? lost : found;
        MatchingReport other = lost.reporterId() == userId ? found : lost;
        return new UserMatchResponse(
                suggestion.suggestionId(),
                own.reportId(),
                preview(other),
                suggestion.score(),
                strength(suggestion.score(), settings.strongScore()),
                suggestion.reviewStatus(),
                suggestion.createdAt(),
                factorResponses(suggestion.suggestionId()));
    }

    private AdminMatchSummaryResponse adminSummary(
            MatchingRepository.AdminMatchCandidate candidate,
            MatchingRepository.MatchingSettingsRow settings) {
        return new AdminMatchSummaryResponse(
                candidate.suggestionId(),
                candidate.lostReportId(),
                candidate.lostTitle(),
                candidate.foundReportId(),
                candidate.foundTitle(),
                candidate.score(),
                strength(candidate.score(), settings.strongScore()),
                candidate.reviewStatus(),
                candidate.createdAt());
    }

    private AdminMatchDetailsResponse adminDetails(MatchingRepository.MatchSuggestionRow suggestion) {
        MatchingReport lost = matches.findReport(suggestion.lostReportId()).orElseThrow(this::notFound);
        MatchingReport found = matches.findReport(suggestion.foundReportId()).orElseThrow(this::notFound);
        MatchingRepository.MatchingSettingsRow settings = matches.matchingSettings();
        return new AdminMatchDetailsResponse(
                suggestion.suggestionId(),
                preview(lost),
                preview(found),
                suggestion.algorithmVersion(),
                suggestion.score(),
                strength(suggestion.score(), settings.strongScore()),
                suggestion.reviewStatus(),
                suggestion.createdAt(),
                factorResponses(suggestion.suggestionId()),
                matches.reviewHistory(suggestion.suggestionId()));
    }

    private List<MatchFactorResponse> factorResponses(long suggestionId) {
        return matches.factors(suggestionId).stream()
                .map(factor -> new MatchFactorResponse(
                        factor.factorCode(),
                        factor.displayName(),
                        factor.contributionPoints(),
                        factor.explanationCode(),
                        explanation(factor.explanationCode())))
                .toList();
    }

    private MatchReportPreview preview(MatchingReport report) {
        return new MatchReportPreview(
                report.reportId(),
                report.reportKind(),
                report.categoryCode(),
                report.categoryName(),
                report.title(),
                report.publicDescription(),
                report.occurredAt(),
                report.eventLocationDescription(),
                report.foundItemStatus(),
                report.eventLocationUnknown());
    }

    private MatchingSettingsResponse settingsResponse(MatchingRepository.MatchingSettingsRow settings) {
        Map<String, java.math.BigDecimal> weights = new LinkedHashMap<>();
        weights.put("IMAGE", settings.imageWeight());
        weights.put("CATEGORY", settings.categoryWeight());
        weights.put("NAME", settings.nameWeight());
        weights.put("DESCRIPTION", settings.descriptionWeight());
        weights.put("CHARACTERISTICS", settings.characteristicsWeight());
        weights.put("DATE", settings.dateWeight());
        weights.put("LOCATION", settings.locationWeight());
        return new MatchingSettingsResponse(
                settings.minimumScore(),
                settings.strongScore(),
                Map.copyOf(weights),
                settings.algorithmVersion());
    }

    private String explanation(String code) {
        return switch (code) {
            case "IMAGE_VERY_SIMILAR" ->
                    "The public photos look very similar in layout, shape, and color.";
            case "IMAGE_SIMILAR" ->
                    "The public photos look similar in layout, shape, and color.";
            case "IMAGE_SOME_SIMILARITY" ->
                    "The public photos share some visual features, such as colors or general shape.";
            case "IMAGE_LOW_SIMILARITY" ->
                    "The public photos look quite different, but the other details may still match.";
            case "IMAGE_DUPLICATE_UPLOAD" ->
                    "The same image file was uploaded to both reports, so visual similarity was given limited weight. The other details still count.";
            case "IMAGE_NOT_PROVIDED" ->
                    "One or both reports have no uploaded photo to compare, so the other details were weighted more.";
            case "CATEGORY_SAME" -> "The reports use the same item category.";
            case "CATEGORY_BROAD_MATCH" -> "The reports use a broad or related item category.";
            case "CATEGORY_DIFFERENT" -> "The reports use different item categories.";
            case "NAME_CLOSE" -> "The item names have strong keyword overlap.";
            case "NAME_SHARED_WORDS" -> "The item names share some keywords.";
            case "NAME_DIFFERENT_DETAILS" ->
                    "Both names include different extra details, such as a brand, color, or model.";
            case "NAME_NO_OVERLAP" -> "The item names do not share keywords.";
            case "DESCRIPTION_SHARED_TERMS" -> "The public descriptions share several terms.";
            case "DESCRIPTION_SOME_OVERLAP" -> "The public descriptions share some terms.";
            case "DESCRIPTION_NO_OVERLAP" -> "The public descriptions do not share terms.";
            case "DESCRIPTION_NOT_PROVIDED" ->
                    "One or both reports do not include a public description.";
            case "CHARACTERISTICS_MATCH" ->
                    "The reports share distinguishing details such as color, material, or condition.";
            case "CHARACTERISTICS_SOME_OVERLAP" ->
                    "The reports share some distinguishing details.";
            case "CHARACTERISTICS_NO_OVERLAP" ->
                    "The reports list different distinguishing details.";
            case "CHARACTERISTICS_CONFLICT" ->
                    "The reports list different colors, so they may describe different items.";
            case "CHARACTERISTICS_NOT_PROVIDED" ->
                    "One or both reports do not list distinguishing details.";
            case "DATE_WITHIN_24_HOURS" -> "The reported dates are within 24 hours.";
            case "DATE_WITHIN_3_DAYS" -> "The reported dates are within three days.";
            case "DATE_WITHIN_7_DAYS" -> "The reported dates are within seven days.";
            case "DATE_WITHIN_14_DAYS" -> "The reported dates are within fourteen days.";
            case "DATE_WITHIN_30_DAYS" -> "The reported dates are within thirty days.";
            case "DATE_OLDER" -> "The reported dates are more than thirty days apart.";
            case "DATE_UNKNOWN" -> "A report date is unavailable.";
            case "LOCATION_SAME" -> "The reports use the same campus location.";
            case "LOCATION_SHARED_TERMS" -> "The reported location descriptions share terms.";
            case "LOCATION_NO_OVERLAP" -> "The reported locations do not share terms.";
            case "LOCATION_NOT_PROVIDED" -> "A report location is unavailable.";
            case "LOCATION_UNKNOWN" ->
                    "The location was recorded as unknown for one or both reports, so location did not add to the score.";
            default -> "This factor contributed to the match score.";
        };
    }

    private String strength(java.math.BigDecimal score, java.math.BigDecimal strongThreshold) {
        return score.compareTo(strongThreshold) >= 0 ? "STRONG" : "POTENTIAL";
    }

    private String normalizeStrength(String strength) {
        if (strength == null || strength.isBlank()) {
            return null;
        }
        String normalized = strength.trim().toUpperCase(Locale.ROOT);
        if (!Set.of("POTENTIAL", "STRONG").contains(normalized)) {
            throw new AuthApiException(HttpStatus.BAD_REQUEST, "INVALID_MATCH_STRENGTH", "Match strength is invalid.");
        }
        return normalized;
    }

    private String normalizeReviewStatus(String status) {
        if (status == null || status.isBlank()) {
            return null;
        }
        String normalized = status.trim().toUpperCase(Locale.ROOT);
        if (!REVIEW_STATUSES.contains(normalized)) {
            throw new AuthApiException(HttpStatus.BAD_REQUEST, "INVALID_MATCH_REVIEW_STATUS", "Review status is invalid.");
        }
        return normalized;
    }

    private void ensureCurrentEligible(
            MatchingRepository.MatchSuggestionRow suggestion,
            MatchingReport lost,
            MatchingReport found,
            java.math.BigDecimal minimumScore) {
        if (!suggestion.currentSnapshot()
                || suggestion.score().compareTo(minimumScore) < 0
                || !eligible(lost)
                || !eligible(found)) {
            throw conflict("MATCH_SUGGESTION_STALE", "This match is no longer current or eligible.");
        }
    }

    private boolean eligible(MatchingReport report) {
        if (report == null || !"PUBLISHED".equals(report.publicationStatus())) {
            return false;
        }
        if (report.expiresAt() != null && !report.expiresAt().isAfter(LocalDateTime.now(ZoneOffset.UTC))) {
            return false;
        }
        return "LOST".equals(report.reportKind())
                ? "OPEN".equals(report.recoveryStatus())
                : "FOUND".equals(report.reportKind()) && "AVAILABLE".equals(report.foundItemStatus());
    }

    private String sourceFingerprint(
            MatchingReport lost,
            MatchingReport found,
            MatchingRepository.MatchingSettingsRow settings) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            addFingerprintField(digest, scoringSignature(settings));
            addFingerprintField(digest, lost.reportId());
            addFingerprintField(digest, lost.reporterId());
            addFingerprintField(digest, lost.categoryCode());
            addFingerprintField(digest, lost.title());
            addFingerprintField(digest, lost.publicDescription());
            addFingerprintField(digest, lost.eventLocationId());
            addFingerprintField(digest, lost.eventLocationUnknown());
            addFingerprintField(digest, lost.eventLocationDescription());
            addFingerprintField(digest, lost.occurredAt());
            addFingerprintField(digest, lost.publicationStatus());
            addFingerprintField(digest, lost.expiresAt());
            addFingerprintField(digest, lost.recoveryStatus());
            addFingerprintField(digest, imageFingerprint(lost.images()));
            addFingerprintField(digest, found.reportId());
            addFingerprintField(digest, found.reporterId());
            addFingerprintField(digest, found.categoryCode());
            addFingerprintField(digest, found.title());
            addFingerprintField(digest, found.publicDescription());
            addFingerprintField(digest, found.eventLocationId());
            addFingerprintField(digest, found.eventLocationUnknown());
            addFingerprintField(digest, found.eventLocationDescription());
            addFingerprintField(digest, found.occurredAt());
            addFingerprintField(digest, found.publicationStatus());
            addFingerprintField(digest, found.expiresAt());
            addFingerprintField(digest, found.foundItemStatus());
            addFingerprintField(digest, imageFingerprint(found.images()));
            return HexFormat.of().formatHex(digest.digest());
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is required by the Java runtime.", exception);
        }
    }

    private String imageFingerprint(List<MatchingImage> images) {
        return images.stream()
                .filter(MatchingImage::isUserUpload)
                .map(image -> image.origin() + ":" + image.objectKey() + ":" + image.sha256Hex())
                .reduce((left, right) -> left + "," + right)
                .orElse("");
    }

    private void addFingerprintField(MessageDigest digest, Object value) {
        if (value == null) {
            digest.update(ByteBuffer.allocate(Integer.BYTES).putInt(-1).array());
            return;
        }
        byte[] bytes = value.toString().getBytes(StandardCharsets.UTF_8);
        digest.update(ByteBuffer.allocate(Integer.BYTES).putInt(bytes.length).array());
        digest.update(bytes);
    }

    private boolean eligible(MatchingReport report, String kind) {
        return report != null && kind.equals(report.reportKind()) && eligible(report);
    }

    private void validatePage(int page, int size) {
        if (page < 0 || size < 1 || size > 50) {
            throw new AuthApiException(
                    HttpStatus.BAD_REQUEST,
                    "INVALID_PAGE",
                    "Page must be zero or greater and page size must be between 1 and 50.");
        }
    }

    private <T> ReportPage<T> page(List<T> content, int page, int size, long total) {
        return new ReportPage<>(
                content,
                page,
                size,
                total,
                total == 0 ? 0 : (int) ((total + size - 1) / size));
    }

    private AuthApiException notFound() {
        return new AuthApiException(HttpStatus.NOT_FOUND, "MATCH_NOT_FOUND", "Possible match was not found.");
    }

    private AuthApiException conflict(String code, String message) {
        return new AuthApiException(HttpStatus.CONFLICT, code, message);
    }
}
