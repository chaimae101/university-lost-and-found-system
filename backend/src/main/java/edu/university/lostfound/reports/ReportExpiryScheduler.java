package edu.university.lostfound.reports;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Runs the report expiry sweep periodically. The interval and initial delay are
 * configurable through Spring properties, so no extra infrastructure is needed.
 */
@Component
public class ReportExpiryScheduler {

    private static final Logger LOGGER = LoggerFactory.getLogger(ReportExpiryScheduler.class);

    private final ReportExpiryService expiryService;

    public ReportExpiryScheduler(ReportExpiryService expiryService) {
        this.expiryService = expiryService;
    }

    @Scheduled(
            fixedDelayString = "${app.reports.expiry-check-interval-ms:3600000}",
            initialDelayString = "${app.reports.expiry-check-initial-delay-ms:60000}")
    public void scheduledSweep() {
        try {
            expiryService.runSweep();
        } catch (RuntimeException exception) {
            LOGGER.error("Scheduled report expiry sweep failed; it will retry at the next interval.", exception);
        }
    }
}
