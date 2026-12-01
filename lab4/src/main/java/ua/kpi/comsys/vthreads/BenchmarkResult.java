package ua.kpi.comsys.vthreads;

import java.util.Arrays;

record BenchmarkResult(
        String approach,
        double totalSeconds,
        double throughput,
        double p50Ms,
        double p95Ms,
        double p99Ms,
        int peakThreads,
        long peakHeapMb
) {

    private static final double NANOS_PER_SECOND = 1_000_000_000.0;
    private static final double NANOS_PER_MILLI = 1_000_000.0;

    static BenchmarkResult of(String approach, long[] latenciesNanos, long elapsedNanos,
                              int peakThreads, long peakHeapMb) {
        long[] sorted = latenciesNanos.clone();
        Arrays.sort(sorted);
        double totalSeconds = elapsedNanos / NANOS_PER_SECOND;

        return new BenchmarkResult(
                approach,
                totalSeconds,
                sorted.length / totalSeconds,
                percentileMs(sorted, 50),
                percentileMs(sorted, 95),
                percentileMs(sorted, 99),
                peakThreads,
                peakHeapMb
        );
    }

    // Nearest-rank percentile.
    private static double percentileMs(long[] sorted, int percentile) {
        int rank = Math.ceilDiv(sorted.length * percentile, 100);
        return sorted[rank - 1] / NANOS_PER_MILLI;
    }
}
