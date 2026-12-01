package ua.kpi.comsys.vthreads;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.time.Duration;
import java.util.List;
import java.util.Queue;
import java.util.concurrent.BrokenBarrierException;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Function;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@Timeout(5)
class FinancialScoringEngineTest {

    private static final CreditRequest REQUEST = new CreditRequest("1234567890", new BigDecimal("50000"), 24);
    private static final int POOL_SIZE = 3;

    enum EngineType {
        THREAD_POOL(agencies -> new ThreadPoolScoringEngine(agencies, POOL_SIZE)),
        COMPLETABLE_FUTURE(agencies -> new CompletableFutureScoringEngine(agencies, POOL_SIZE)),
        VIRTUAL_THREADS(VirtualThreadScoringEngine::new);

        private final Function<List<RiskAgency>, FinancialScoringEngine> factory;

        EngineType(Function<List<RiskAgency>, FinancialScoringEngine> factory) {
            this.factory = factory;
        }
    }

    private final CountDownLatch release = new CountDownLatch(1);
    private FinancialScoringEngine engine;

    @AfterEach
    void tearDown() throws Exception {
        release.countDown();
        if (engine instanceof AutoCloseable closeable) {
            closeable.close();
        }
    }

    private FinancialScoringEngine createEngine(EngineType type, RiskAgency... agencies) {
        engine = type.factory.apply(List.of(agencies));
        return engine;
    }

    private static RiskAgency fixed(int score, boolean blacklisted) {
        return request -> new RiskScore("agency", score, blacklisted);
    }

    private RiskAgency blocking(CountDownLatch started, CountDownLatch interrupted) {
        return request -> {
            started.countDown();
            try {
                release.await();
            } catch (InterruptedException e) {
                interrupted.countDown();
                Thread.currentThread().interrupt();
            }
            return new RiskScore("blocking", 700, false);
        };
    }

    private static RiskAgency failingAfter(CountDownLatch started, RuntimeException failure) {
        return request -> {
            try {
                started.await();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            throw failure;
        };
    }

    @ParameterizedTest
    @EnumSource(EngineType.class)
    void combinesScoresFromAllAgencies(EngineType type) {
        ScoringVerdict verdict = createEngine(type, fixed(600, false), fixed(700, false), fixed(800, false))
                .evaluateRequest(REQUEST);

        assertEquals(700, verdict.finalScore());
        assertTrue(verdict.approved());
        assertSame(REQUEST, verdict.request());
        assertTrue(verdict.traceId().startsWith("TRACE-FIN-"));
    }

    @ParameterizedTest
    @EnumSource(EngineType.class)
    void rejectsBlacklistedBorrower(EngineType type) {
        ScoringVerdict verdict = createEngine(type, fixed(850, false), fixed(850, false), fixed(850, true))
                .evaluateRequest(REQUEST);

        assertEquals(0, verdict.finalScore());
        assertFalse(verdict.approved());
    }

    @ParameterizedTest
    @EnumSource(EngineType.class)
    void callsAgenciesInParallel(EngineType type) {
        // The barrier opens only if all three calls are running at the same time.
        CyclicBarrier barrier = new CyclicBarrier(3);
        RiskAgency agency = request -> {
            try {
                barrier.await(2, TimeUnit.SECONDS);
            } catch (InterruptedException | BrokenBarrierException | TimeoutException e) {
                throw new IllegalStateException("Calls are not parallel", e);
            }
            return new RiskScore("agency", 650, false);
        };

        assertEquals(650, createEngine(type, agency, agency, agency).evaluateRequest(REQUEST).finalScore());
    }

    @ParameterizedTest
    @EnumSource(EngineType.class)
    void doesNotCallAgenciesForInvalidRequest(EngineType type) {
        AtomicInteger calls = new AtomicInteger();
        RiskAgency agency = request -> {
            calls.incrementAndGet();
            return new RiskScore("agency", 700, false);
        };
        FinancialScoringEngine scoringEngine = createEngine(type, agency, agency, agency);

        assertThrows(IllegalArgumentException.class, () -> scoringEngine.evaluateRequest(null));
        assertThrows(IllegalArgumentException.class,
                () -> scoringEngine.evaluateRequest(new CreditRequest("123", new BigDecimal("50000"), 24)));
        assertEquals(0, calls.get());
    }

    @ParameterizedTest
    @EnumSource(EngineType.class)
    void failsFastWhenAgencyFails(EngineType type) {
        CountDownLatch started = new CountDownLatch(2);
        UncheckedIOException failure = new UncheckedIOException(new IOException("Connection reset"));
        RiskAgency blocking = blocking(started, new CountDownLatch(2));
        FinancialScoringEngine scoringEngine =
                createEngine(type, blocking, blocking, failingAfter(started, failure));

        ScoringException e = assertThrows(ScoringException.class, () -> scoringEngine.evaluateRequest(REQUEST));

        assertSame(failure, e.getCause());
    }

    // CompletableFuture.cancel() does not interrupt a running task, so it is not covered here.
    @ParameterizedTest
    @EnumSource(value = EngineType.class, names = {"THREAD_POOL", "VIRTUAL_THREADS"})
    void interruptsRunningCallsWhenAgencyFails(EngineType type) throws InterruptedException {
        CountDownLatch started = new CountDownLatch(2);
        CountDownLatch interrupted = new CountDownLatch(2);
        RiskAgency blocking = blocking(started, interrupted);
        FinancialScoringEngine scoringEngine = createEngine(
                type, blocking, blocking, failingAfter(started, new IllegalStateException("Agency is down")));

        assertThrows(ScoringException.class, () -> scoringEngine.evaluateRequest(REQUEST));

        assertTrue(interrupted.await(2, TimeUnit.SECONDS));
    }

    @ParameterizedTest
    @EnumSource(EngineType.class)
    void remainsUsableAfterFailure(EngineType type) {
        AtomicInteger calls = new AtomicInteger();
        RiskAgency failsOnce = request -> {
            if (calls.getAndIncrement() == 0) {
                throw new IllegalStateException("Agency is down");
            }
            return new RiskScore("agency", 700, false);
        };
        FinancialScoringEngine scoringEngine = createEngine(type, failsOnce, fixed(700, false), fixed(700, false));

        assertThrows(ScoringException.class, () -> scoringEngine.evaluateRequest(REQUEST));
        assertEquals(700, scoringEngine.evaluateRequest(REQUEST).finalScore());
    }

    @ParameterizedTest
    @EnumSource(EngineType.class)
    void restoresInterruptFlagWhenCallerIsInterrupted(EngineType type) {
        RiskAgency blocking = blocking(new CountDownLatch(3), new CountDownLatch(3));
        FinancialScoringEngine scoringEngine = createEngine(type, blocking, blocking, blocking);

        Thread.currentThread().interrupt();

        assertThrows(ScoringException.class, () -> scoringEngine.evaluateRequest(REQUEST));
        assertTrue(Thread.interrupted());
    }

    @Test
    void virtualThreadEngineLeavesNoRunningThreads() throws InterruptedException {
        Queue<Thread> threads = new ConcurrentLinkedQueue<>();
        RiskAgency agency = request -> {
            threads.add(Thread.currentThread());
            return new RiskScore("agency", 700, false);
        };

        createEngine(EngineType.VIRTUAL_THREADS, agency, agency, agency).evaluateRequest(REQUEST);

        assertEquals(3, threads.size());
        for (Thread thread : threads) {
            assertTrue(thread.isVirtual());
            assertTrue(thread.join(Duration.ofSeconds(1)));
        }
    }
}
