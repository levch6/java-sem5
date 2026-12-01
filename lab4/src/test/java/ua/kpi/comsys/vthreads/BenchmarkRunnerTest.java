package ua.kpi.comsys.vthreads;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.LongStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@Timeout(10)
class BenchmarkRunnerTest {

    @Test
    void calculatesThroughputAndPercentiles() {
        long[] latencies = LongStream.rangeClosed(1, 200)
                .map(i -> TimeUnit.MILLISECONDS.toNanos(201 - i))
                .toArray();

        BenchmarkResult result =
                BenchmarkResult.of("test", latencies, TimeUnit.SECONDS.toNanos(4), 15, 32);

        assertEquals(new BenchmarkResult("test", 4.0, 50.0, 100.0, 190.0, 198.0, 15, 32), result);
    }

    @Test
    void sendsWarmUpAndBenchmarkRequests() throws InterruptedException {
        AtomicInteger calls = new AtomicInteger();
        FinancialScoringEngine engine = request -> {
            calls.incrementAndGet();
            return new ScoringVerdict("TRACE-FIN-test", request, 700, true, 0);
        };

        BenchmarkResult result = new BenchmarkRunner(10, 50).run("stub", engine);

        assertEquals(60, calls.get());
        assertEquals("stub", result.approach());
        assertTrue(result.throughput() > 0);
        assertTrue(result.p50Ms() <= result.p95Ms() && result.p95Ms() <= result.p99Ms());
        assertTrue(result.peakThreads() > 0);
        assertTrue(result.peakHeapMb() > 0);
    }

    @Test
    void reportsFailedRequest() {
        ScoringException failure = new ScoringException("Agency is down", null);
        FinancialScoringEngine engine = request -> {
            throw failure;
        };

        IllegalStateException e = assertThrows(IllegalStateException.class,
                () -> new BenchmarkRunner(1, 1).run("stub", engine));

        assertSame(failure, e.getCause());
    }
}
