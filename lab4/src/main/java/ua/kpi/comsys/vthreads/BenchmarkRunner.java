package ua.kpi.comsys.vthreads;

import java.lang.management.ManagementFactory;
import java.lang.management.ThreadMXBean;
import java.math.BigDecimal;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.LongAccumulator;
import java.util.concurrent.locks.LockSupport;

class BenchmarkRunner {

    private static final CreditRequest REQUEST = new CreditRequest("1234567890", new BigDecimal("50000.00"), 24);
    private static final long HEAP_SAMPLING_INTERVAL_NANOS = TimeUnit.MILLISECONDS.toNanos(20);
    private static final long BYTES_PER_MB = 1024 * 1024;

    private final ThreadMXBean threadBean = ManagementFactory.getThreadMXBean();
    private final int warmUpRequests;
    private final int benchmarkRequests;

    BenchmarkRunner(int warmUpRequests, int benchmarkRequests) {
        this.warmUpRequests = warmUpRequests;
        this.benchmarkRequests = benchmarkRequests;
    }

    BenchmarkResult run(String approach, FinancialScoringEngine engine) throws InterruptedException {
        System.out.printf("%s: warm-up, %d requests%n", approach, warmUpRequests);
        sendRequests(engine, warmUpRequests);

        // Reset the JVM-wide state so that approaches do not affect each other.
        System.gc();
        threadBean.resetPeakThreadCount();

        System.out.printf("%s: benchmark, %d requests%n", approach, benchmarkRequests);
        LongAccumulator peakHeapMb = new LongAccumulator(Math::max, usedHeapMb());
        Thread heapSampler = startHeapSampler(peakHeapMb);
        try {
            long start = System.nanoTime();
            long[] latencies = sendRequests(engine, benchmarkRequests);
            long elapsed = System.nanoTime() - start;

            return BenchmarkResult.of(
                    approach, latencies, elapsed, threadBean.getPeakThreadCount(), peakHeapMb.get());
        } finally {
            heapSampler.interrupt();
            heapSampler.join();
        }
    }

    // Clients run on virtual threads, so they do not add a platform thread per request.
    private static long[] sendRequests(FinancialScoringEngine engine, int requests) throws InterruptedException {
        Callable<Long> client = () -> {
            long start = System.nanoTime();
            engine.evaluateRequest(REQUEST);
            return System.nanoTime() - start;
        };

        try (ExecutorService clients = Executors.newVirtualThreadPerTaskExecutor()) {
            List<Future<Long>> responses = clients.invokeAll(Collections.nCopies(requests, client));
            long[] latencies = new long[requests];
            for (int i = 0; i < requests; i++) {
                latencies[i] = responses.get(i).get();
            }
            return latencies;
        } catch (ExecutionException e) {
            throw new IllegalStateException("Benchmark request failed", e.getCause());
        }
    }

    private static Thread startHeapSampler(LongAccumulator peakHeapMb) {
        return Thread.startVirtualThread(() -> {
            while (!Thread.currentThread().isInterrupted()) {
                peakHeapMb.accumulate(usedHeapMb());
                LockSupport.parkNanos(HEAP_SAMPLING_INTERVAL_NANOS);
            }
        });
    }

    private static long usedHeapMb() {
        Runtime runtime = Runtime.getRuntime();
        return (runtime.totalMemory() - runtime.freeMemory()) / BYTES_PER_MB;
    }
}
