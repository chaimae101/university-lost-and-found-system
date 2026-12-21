package edu.university.lostfound.matches;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.SimpleTransactionStatus;

class MatchingRecomputeSchedulerTest {

    private MatchingService matchingService;
    private PlatformTransactionManager transactionManager;

    @BeforeEach
    void setUp() {
        matchingService = mock(MatchingService.class);
        transactionManager = mock(PlatformTransactionManager.class);
        when(transactionManager.getTransaction(any(TransactionDefinition.class)))
                .thenAnswer(invocation -> new SimpleTransactionStatus());
    }

    private MatchingRecomputeScheduler scheduler(int maxAttempts) {
        return new MatchingRecomputeScheduler(matchingService, transactionManager, 1, maxAttempts, 20L, 100);
    }

    @Test
    void retriesAFailedRecomputationAndClearsTheRepairQueueOnSuccess() {
        AtomicInteger calls = new AtomicInteger();
        doAnswer(invocation -> {
            if (calls.incrementAndGet() < 3) {
                throw new IllegalStateException("temporary database failure");
            }
            return null;
        }).when(matchingService).recomputeForReport(42L);
        MatchingRecomputeScheduler scheduler = scheduler(3);
        try {
            scheduler.recomputeAfterCommit(42L);

            assertTrue(scheduler.awaitIdle(5_000), "Retries should finish quickly in the test.");
            assertEquals(3, calls.get());
            assertFalse(scheduler.hasPendingRepair(42L));
            assertEquals(0, scheduler.pendingRepairCount());
            verify(transactionManager, times(2)).rollback(any());
            verify(transactionManager, times(1)).commit(any());
        } finally {
            scheduler.shutdown();
        }
    }

    @Test
    void keepsExhaustedFailuresForPeriodicRepairAndRecoversLater() {
        AtomicInteger calls = new AtomicInteger();
        doAnswer(invocation -> {
            if (calls.incrementAndGet() <= 2) {
                throw new IllegalStateException("still failing");
            }
            return null;
        }).when(matchingService).recomputeForReport(7L);
        MatchingRecomputeScheduler scheduler = scheduler(2);
        try {
            scheduler.recomputeAfterCommit(7L);

            assertTrue(scheduler.awaitIdle(5_000));
            assertEquals(2, calls.get());
            assertTrue(scheduler.hasPendingRepair(7L));

            scheduler.repairPending();

            assertTrue(scheduler.awaitIdle(5_000));
            assertEquals(3, calls.get());
            assertFalse(scheduler.hasPendingRepair(7L));
        } finally {
            scheduler.shutdown();
        }
    }

    @Test
    void doesNotDuplicateWorkForAReportThatIsAlreadyQueued() throws Exception {
        CountDownLatch entered = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        AtomicInteger calls = new AtomicInteger();
        doAnswer(invocation -> {
            calls.incrementAndGet();
            entered.countDown();
            assertTrue(release.await(5, TimeUnit.SECONDS));
            return null;
        }).when(matchingService).recomputeForReport(9L);
        MatchingRecomputeScheduler scheduler = scheduler(2);
        try {
            scheduler.recomputeAfterCommit(9L);
            assertTrue(entered.await(5, TimeUnit.SECONDS));
            scheduler.recomputeAfterCommit(9L);
            scheduler.recomputeAfterCommit(9L);
            release.countDown();

            assertTrue(scheduler.awaitIdle(5_000));
            assertEquals(1, calls.get());
        } finally {
            scheduler.shutdown();
        }
    }

    @Test
    void runsOutsideATransactionImmediately() {
        MatchingRecomputeScheduler scheduler = scheduler(1);
        try {
            scheduler.recomputeAfterCommit(55L);
            assertTrue(scheduler.awaitIdle(5_000));
            verify(matchingService, times(1)).recomputeForReport(55L);
        } finally {
            scheduler.shutdown();
        }
    }
}
