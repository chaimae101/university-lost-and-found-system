package edu.university.lostfound.matches;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Runs matching recomputation after the report/claim/handover transaction commits,
 * in a fresh READ_COMMITTED transaction. This guarantees that concurrent report
 * publications cannot permanently miss a pair just because one transaction could
 * not see the other's uncommitted row.
 */
@Component
public class MatchingRecomputeScheduler {

    private static final Logger LOGGER = LoggerFactory.getLogger(MatchingRecomputeScheduler.class);

    private final MatchingService matchingService;
    private final TransactionTemplate transactionTemplate;

    public MatchingRecomputeScheduler(
            MatchingService matchingService,
            PlatformTransactionManager transactionManager) {
        this.matchingService = matchingService;
        this.transactionTemplate = new TransactionTemplate(transactionManager);
        this.transactionTemplate.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        this.transactionTemplate.setIsolationLevel(TransactionDefinition.ISOLATION_READ_COMMITTED);
    }

    public void recomputeAfterCommit(long reportId) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            recompute(reportId);
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                recompute(reportId);
            }
        });
    }

    private void recompute(long reportId) {
        try {
            transactionTemplate.executeWithoutResult(status -> matchingService.recomputeForReport(reportId));
        } catch (RuntimeException exception) {
            LOGGER.error("Matching recomputation after commit failed for report {}", reportId, exception);
        }
    }
}
