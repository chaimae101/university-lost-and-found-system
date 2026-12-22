package edu.university.lostfound.reports;

import java.time.LocalDateTime;
import java.time.ZoneOffset;

import edu.university.lostfound.matches.MatchingRecomputeScheduler;
import edu.university.lostfound.notifications.NotificationService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Safe, idempotent report-expiry sweep driven by the existing system_settings keys
 * reports.default_expiry_days / reports.expiry_warning_days.
 */
@Service
public class ReportExpiryService {

    private static final Logger LOGGER = LoggerFactory.getLogger(ReportExpiryService.class);

    private final ReportRepository reports;
    private final NotificationService notifications;
    private final MatchingRecomputeScheduler matchingRecompute;

    public ReportExpiryService(
            ReportRepository reports,
            NotificationService notifications,
            MatchingRecomputeScheduler matchingRecompute) {
        this.reports = reports;
        this.notifications = notifications;
        this.matchingRecompute = matchingRecompute;
    }

    @Transactional
    public SweepResult runSweep() {
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        int warningDays = settingInt("reports.expiry_warning_days", 7);
        LocalDateTime warningCutoff = now.plusDays(Math.max(1, warningDays));
        int warningsSent = 0;
        for (ReportRepository.ExpiringReport report
                : reports.findReportsNeedingExpiryWarning(now, warningCutoff)) {
            if (reports.markExpiryWarningSent(report.reportId(), now)) {
                notifications.reportExpiring(
                        report.reporterId(),
                        report.reportId(),
                        report.title(),
                        report.expiresAt());
                warningsSent++;
            }
        }
        int archived = 0;
        for (ReportRepository.ExpiredReport report : reports.findArchivableExpiredReports(now)) {
            if (reports.archiveExpiredReport(report.reportId(), now)) {
                notifications.reportArchivedAfterExpiry(
                        report.reporterId(),
                        report.reportId(),
                        report.title());
                matchingRecompute.recomputeAfterCommit(report.reportId());
                archived++;
            }
        }
        if (warningsSent > 0 || archived > 0) {
            LOGGER.info("Report expiry sweep completed: {} warning(s), {} archived report(s).",
                    warningsSent, archived);
        }
        return new SweepResult(warningsSent, archived);
    }

    private int settingInt(String key, int fallback) {
        return reports.findSetting(key)
                .map(String::trim)
                .map(value -> {
                    try {
                        int parsed = Integer.parseInt(value);
                        return parsed > 0 ? parsed : fallback;
                    } catch (NumberFormatException exception) {
                        return fallback;
                    }
                })
                .orElse(fallback);
    }

    public record SweepResult(int warningsSent, int archived) {
    }
}
