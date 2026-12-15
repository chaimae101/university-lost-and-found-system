package edu.university.lostfound.matches;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * Recomputes current snapshots once after a scorer/algorithm upgrade so existing
 * eligible reports do not stay invisible until they are edited.
 */
@Component
public class MatchingReconciliationRunner {

    private static final Logger LOGGER = LoggerFactory.getLogger(MatchingReconciliationRunner.class);

    private final MatchingService matchingService;

    public MatchingReconciliationRunner(MatchingService matchingService) {
        this.matchingService = matchingService;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void reconcileAfterAlgorithmUpgrade() {
        if (matchingService.reconcileIfNeeded()) {
            LOGGER.info("Matching snapshots reconciled for the current algorithm version.");
        }
    }
}
