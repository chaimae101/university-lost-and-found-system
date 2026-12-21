package edu.university.lostfound.matches;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ScheduledThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.locks.LockSupport;

import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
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
 *
 * <p>Work runs on a small bounded pool with one connection per worker instead of
 * opening a second connection on every finishing HTTP request, so a burst of
 * requests cannot starve the Hikari pool. Failed recomputations are retried a
 * few times and then kept in a repair set that a periodic task retries.
 */
@Component
public class MatchingRecomputeScheduler {

    private static final Logger LOGGER = LoggerFactory.getLogger(MatchingRecomputeScheduler.class);

    private final MatchingService matchingService;
    private final TransactionTemplate transactionTemplate;
    private final ScheduledThreadPoolExecutor executor;
    private final int maxAttempts;
    private final int maxQueueSize;
    private final long retryDelayMillis;
    private final Set<Long> queued = ConcurrentHashMap.newKeySet();
    private final Set<Long> needsRepair = ConcurrentHashMap.newKeySet();
    private final AtomicInteger inFlight = new AtomicInteger();

    public MatchingRecomputeScheduler(
            MatchingService matchingService,
            PlatformTransactionManager transactionManager,
            @Value("${app.matching.recompute-threads:1}") int recomputeThreads,
            @Value("${app.matching.recompute-attempts:3}") int maxAttempts,
            @Value("${app.matching.recompute-retry-delay-ms:1500}") long retryDelayMillis,
            @Value("${app.matching.recompute-queue-capacity:1000}") int queueCapacity) {
        this.matchingService = matchingService;
        this.transactionTemplate = new TransactionTemplate(transactionManager);
        this.transactionTemplate.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        this.transactionTemplate.setIsolationLevel(TransactionDefinition.ISOLATION_READ_COMMITTED);
        this.maxAttempts = Math.max(1, maxAttempts);
        this.retryDelayMillis = Math.max(10L, retryDelayMillis);
        this.maxQueueSize = Math.max(1, queueCapacity);
        this.executor = new ScheduledThreadPoolExecutor(Math.max(1, recomputeThreads), runnable -> {
            Thread thread = new Thread(runnable, "matching-recompute");
            thread.setDaemon(true);
            return thread;
        });
        this.executor.setRemoveOnCancelPolicy(true);
    }

    /**
     * Enqueue recomputation for a report once the surrounding transaction has
     * committed. Calls outside a transaction are enqueued immediately.
     */
    public void recomputeAfterCommit(long reportId) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            enqueue(reportId);
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                enqueue(reportId);
            }
        });
    }

    void enqueue(long reportId) {
        if (!queued.add(reportId)) {
            return;
        }
        if (queued.size() > maxQueueSize) {
            queued.remove(reportId);
            needsRepair.add(reportId);
            LOGGER.warn("Matching recomputation backlog is full; report {} was kept for periodic repair.", reportId);
            return;
        }
        try {
            executor.execute(() -> process(reportId, 1));
        } catch (RejectedExecutionException exception) {
            queued.remove(reportId);
            needsRepair.add(reportId);
            LOGGER.warn("Matching recomputation is unavailable; report {} was kept for periodic repair.", reportId);
        }
    }

    private void process(long reportId, int attempt) {
        inFlight.incrementAndGet();
        boolean retryScheduled = false;
        try {
            transactionTemplate.executeWithoutResult(status -> matchingService.recomputeForReport(reportId));
            needsRepair.remove(reportId);
        } catch (RuntimeException exception) {
            needsRepair.add(reportId);
            if (attempt < maxAttempts && scheduleRetry(reportId, attempt + 1)) {
                retryScheduled = true;
                LOGGER.warn(
                        "Matching recomputation failed for report {} (attempt {}/{}); retrying in {} ms: {}",
                        reportId,
                        attempt,
                        maxAttempts,
                        retryDelayMillis,
                        exception.getMessage());
            } else {
                LOGGER.error(
                        "Matching recomputation failed for report {} after {} attempt(s); kept for periodic repair.",
                        reportId,
                        attempt,
                        exception);
            }
        } finally {
            inFlight.decrementAndGet();
            if (!retryScheduled) {
                queued.remove(reportId);
            }
        }
    }

    private boolean scheduleRetry(long reportId, int nextAttempt) {
        if (executor.isShutdown()) {
            return false;
        }
        try {
            executor.schedule(
                    () -> process(reportId, nextAttempt),
                    retryDelayMillis,
                    TimeUnit.MILLISECONDS);
            return true;
        } catch (RejectedExecutionException exception) {
            return false;
        }
    }

    /**
     * Retries reports whose recomputation failed after all immediate attempts.
     * Work that is already queued or running is not duplicated.
     */
    @Scheduled(
            fixedDelayString = "${app.matching.repair-interval-ms:300000}",
            initialDelayString = "${app.matching.repair-interval-ms:300000}")
    public void repairPending() {
        if (executor.isShutdown() || needsRepair.isEmpty()) {
            return;
        }
        for (Long reportId : Set.copyOf(needsRepair)) {
            LOGGER.info("Retrying matching recomputation for report {} after an earlier failure.", reportId);
            enqueue(reportId);
        }
    }

    /** Wait until all queued work (including scheduled retries) has finished. */
    public boolean awaitIdle(long timeoutMillis) {
        long deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(Math.max(0L, timeoutMillis));
        while (System.nanoTime() < deadline) {
            if (inFlight.get() == 0 && queued.isEmpty()) {
                return true;
            }
            LockSupport.parkNanos(TimeUnit.MILLISECONDS.toNanos(5));
            if (Thread.interrupted()) {
                Thread.currentThread().interrupt();
                return false;
            }
        }
        return inFlight.get() == 0 && queued.isEmpty();
    }

    boolean hasPendingRepair(long reportId) {
        return needsRepair.contains(reportId);
    }

    int pendingRepairCount() {
        return needsRepair.size();
    }

    @PreDestroy
    public void shutdown() {
        executor.shutdownNow();
    }
}
