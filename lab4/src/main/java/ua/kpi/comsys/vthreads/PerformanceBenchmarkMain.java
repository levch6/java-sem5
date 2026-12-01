package ua.kpi.comsys.vthreads;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class PerformanceBenchmarkMain {

    private static final int WARM_UP_REQUESTS = 1_000;
    private static final int BENCHMARK_REQUESTS = 10_000;
    private static final int DEFAULT_POOL_SIZE = 10;

    public static void main(String[] args) throws InterruptedException {
        int poolSize = args.length > 0 ? Integer.parseInt(args[0]) : DEFAULT_POOL_SIZE;
        System.out.printf("Pool size: %d, available processors: %d%n",
                poolSize, Runtime.getRuntime().availableProcessors());

        printReport(runBenchmarks(poolSize));
    }

    private static List<BenchmarkResult> runBenchmarks(int poolSize) throws InterruptedException {
        List<RiskAgency> agencies = SimulatedRiskAgency.createAll();
        BenchmarkRunner runner = new BenchmarkRunner(WARM_UP_REQUESTS, BENCHMARK_REQUESTS);
        List<BenchmarkResult> results = new ArrayList<>();

        try (var engine = new ThreadPoolScoringEngine(agencies, poolSize)) {
            results.add(runner.run("ThreadPool", engine));
        }
        try (var engine = new CompletableFutureScoringEngine(agencies, poolSize)) {
            results.add(runner.run("CompletableFuture", engine));
        }
        results.add(runner.run("Virtual Threads", new VirtualThreadScoringEngine(agencies)));

        return results;
    }

    private static void printReport(List<BenchmarkResult> results) {
        double baseline = results.getFirst().throughput();

        System.out.printf("%n%-18s %10s %10s %9s %12s %12s %12s %13s %10s%n",
                "Approach", "Time, s", "Ops/sec", "Speedup", "p50, ms", "p95, ms", "p99, ms",
                "Peak threads", "Heap, MB");
        for (BenchmarkResult result : results) {
            System.out.printf(Locale.ROOT, "%-18s %10.2f %10.1f %8.1fx %12.1f %12.1f %12.1f %13d %10d%n",
                    result.approach(), result.totalSeconds(), result.throughput(),
                    result.throughput() / baseline, result.p50Ms(), result.p95Ms(), result.p99Ms(),
                    result.peakThreads(), result.peakHeapMb());
        }
    }
}
