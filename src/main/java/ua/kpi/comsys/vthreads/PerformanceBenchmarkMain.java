package ua.kpi.comsys.vthreads;

import java.lang.management.ManagementFactory;
import java.lang.management.ThreadMXBean;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

public class PerformanceBenchmarkMain {

    private static final int DEFAULT_WARMUP_REQUESTS = 1_000;
    private static final int DEFAULT_EXECUTION_REQUESTS = 10_000;
    private static final int PLATFORM_POOL_SIZE = 100;

    public record BenchmarkMetrics(
            String modelName,
            long totalTimeMs,
            double throughputOpsPerSec,
            double p50LatencyMs,
            double p95LatencyMs,
            double p99LatencyMs,
            int peakPlatformThreads,
            long heapUsedMb
    ) {}

    public static void main(String[] args) {
        int warmupRequests = args.length > 0 ? Integer.parseInt(args[0]) : DEFAULT_WARMUP_REQUESTS;
        int executionRequests = args.length > 1 ? Integer.parseInt(args[1]) : DEFAULT_EXECUTION_REQUESTS;
        int platformPoolSize = args.length > 2 ? Integer.parseInt(args[2]) : PLATFORM_POOL_SIZE;

        System.out.printf(
                Locale.US,
                "=== Flight & Hotel Aggregator Benchmark (Warmup: %d, Execution: %d, Platform Pool: %d) ===%n%n",
                warmupRequests,
                executionRequests,
                platformPoolSize
        );

        List<BenchmarkMetrics> results = new ArrayList<>();

        try (ThreadPoolFlightHotelAggregator threadPoolAggregator =
                     new ThreadPoolFlightHotelAggregator(platformPoolSize)) {
            results.add(runBenchmark(
                    "1. ThreadPoolExecutor (" + platformPoolSize + ")",
                    threadPoolAggregator,
                    warmupRequests,
                    executionRequests
            ));
        }

        try (CompletableFutureFlightHotelAggregator completableFutureAggregator =
                     new CompletableFutureFlightHotelAggregator(platformPoolSize)) {
            results.add(runBenchmark(
                    "2. CompletableFuture (" + platformPoolSize + ")",
                    completableFutureAggregator,
                    warmupRequests,
                    executionRequests
            ));
        }

        VirtualThreadFlightHotelAggregator virtualThreadAggregator = new VirtualThreadFlightHotelAggregator();
        results.add(runBenchmark(
                "3. Virtual Threads",
                virtualThreadAggregator,
                warmupRequests,
                executionRequests
        ));

        printComparisonTable(results);
    }

    private static BenchmarkMetrics runBenchmark(
            String modelName,
            FlightHotelAggregator aggregator,
            int warmupRequests,
            int executionRequests
    ) {
        System.out.println("Running [" + modelName + "]...");
        SearchQuery sampleQuery = new SearchQuery("KBP", "LHR", LocalDate.now().plusDays(30));

        // Phase 1: Warm-up Phase
        System.out.println("  -> Warm-up phase (" + warmupRequests + " requests)...");
        executeConcurrentBatch(aggregator, sampleQuery, warmupRequests);

        System.gc();
        ThreadMXBean threadMXBean = ManagementFactory.getThreadMXBean();
        threadMXBean.resetPeakThreadCount();

        // Phase 2: Execution Phase
        System.out.println("  -> Execution phase (" + executionRequests + " concurrent requests)...");
        long batchStartNanos = System.nanoTime();
        long[] latenciesNanos = executeConcurrentBatch(aggregator, sampleQuery, executionRequests);
        long batchTotalNanos = System.nanoTime() - batchStartNanos;

        int peakPlatformThreads = threadMXBean.getPeakThreadCount();
        Runtime runtime = Runtime.getRuntime();
        long heapUsedMb = (runtime.totalMemory() - runtime.freeMemory()) / (1024 * 1024);

        Arrays.sort(latenciesNanos);
        double p50Ms = percentileMs(latenciesNanos, 0.50);
        double p95Ms = percentileMs(latenciesNanos, 0.95);
        double p99Ms = percentileMs(latenciesNanos, 0.99);

        long totalTimeMs = TimeUnit.NANOSECONDS.toMillis(batchTotalNanos);
        double elapsedSeconds = batchTotalNanos / 1_000_000_000.0;
        double throughputOpsPerSec = elapsedSeconds > 0 ? executionRequests / elapsedSeconds : 0.0;

        BenchmarkMetrics metrics = new BenchmarkMetrics(
                modelName,
                totalTimeMs,
                throughputOpsPerSec,
                p50Ms,
                p95Ms,
                p99Ms,
                peakPlatformThreads,
                heapUsedMb
        );

        System.out.printf(
                Locale.US,
                "  -> Done in %d ms | Throughput: %.2f ops/sec | p50: %.2f ms, p95: %.2f ms, p99: %.2f ms | Peak OS Threads: %d | Heap: %d MB%n%n",
                metrics.totalTimeMs(),
                metrics.throughputOpsPerSec(),
                metrics.p50LatencyMs(),
                metrics.p95LatencyMs(),
                metrics.p99LatencyMs(),
                metrics.peakPlatformThreads(),
                metrics.heapUsedMb()
        );

        return metrics;
    }

    private static long[] executeConcurrentBatch(
            FlightHotelAggregator aggregator,
            SearchQuery query,
            int requestCount
    ) {
        long[] latenciesNanos = new long[requestCount];
        try (ExecutorService clientDriver = Executors.newVirtualThreadPerTaskExecutor()) {
            List<Future<Long>> tasks = new ArrayList<>(requestCount);
            for (int i = 0; i < requestCount; i++) {
                tasks.add(clientDriver.submit(() -> {
                    long start = System.nanoTime();
                    aggregator.aggregateOffers(query);
                    return System.nanoTime() - start;
                }));
            }

            for (int i = 0; i < requestCount; i++) {
                try {
                    latenciesNanos[i] = tasks.get(i).get();
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    throw new RuntimeException("Benchmark interrupted", e);
                } catch (ExecutionException e) {
                    throw new RuntimeException("Benchmark request failed", e.getCause());
                }
            }
        }
        return latenciesNanos;
    }

    private static double percentileMs(long[] sortedLatenciesNanos, double percentile) {
        if (sortedLatenciesNanos.length == 0) {
            return 0.0;
        }
        int index = (int) Math.ceil(percentile * sortedLatenciesNanos.length) - 1;
        int boundedIndex = Math.max(0, Math.min(index, sortedLatenciesNanos.length - 1));
        return sortedLatenciesNanos[boundedIndex] / 1_000_000.0;
    }

    private static void printComparisonTable(List<BenchmarkMetrics> results) {
        System.out.println("========================================================================================================================");
        System.out.printf(
                "%-28s | %-12s | %-14s | %-10s | %-10s | %-10s | %-14s | %-10s%n",
                "Implementation",
                "Total (ms)",
                "Throughput",
                "p50 (ms)",
                "p95 (ms)",
                "p99 (ms)",
                "Peak OS Thds",
                "Heap (MB)"
        );
        System.out.println("------------------------------------------------------------------------------------------------------------------------");
        for (BenchmarkMetrics m : results) {
            System.out.printf(
                    Locale.US,
                    "%-28s | %-12d | %10.2f/s | %10.2f | %10.2f | %10.2f | %14d | %10d%n",
                    m.modelName(),
                    m.totalTimeMs(),
                    m.throughputOpsPerSec(),
                    m.p50LatencyMs(),
                    m.p95LatencyMs(),
                    m.p99LatencyMs(),
                    m.peakPlatformThreads(),
                    m.heapUsedMb()
            );
        }
        System.out.println("========================================================================================================================");
    }
}
