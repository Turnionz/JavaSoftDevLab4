package ua.kpi.comsys.vthreads;

import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

public class CompletableFutureFlightHotelAggregator implements FlightHotelAggregator, AutoCloseable {

    private static final int DEFAULT_POOL_SIZE = 100;
    private static final String TRACE_PREFIX = "TRACE-FLIGHT-";

    private final Executor executor;
    private final ExecutorService managedExecutor;
    private final List<TravelProvider> providers;

    public CompletableFutureFlightHotelAggregator() {
        this(DEFAULT_POOL_SIZE, SimulatedTravelProvider.defaultProviders());
    }

    public CompletableFutureFlightHotelAggregator(int poolSize) {
        this(poolSize, SimulatedTravelProvider.defaultProviders());
    }

    public CompletableFutureFlightHotelAggregator(int poolSize, List<TravelProvider> providers) {
        if (poolSize <= 0) {
            throw new IllegalArgumentException("poolSize must be greater than 0");
        }
        this.providers = List.copyOf(Objects.requireNonNull(providers, "providers cannot be null"));
        this.managedExecutor = Executors.newFixedThreadPool(poolSize);
        this.executor = this.managedExecutor;
    }

    public CompletableFutureFlightHotelAggregator(Executor executor, List<TravelProvider> providers) {
        this.executor = Objects.requireNonNull(executor, "executor cannot be null");
        this.providers = List.copyOf(Objects.requireNonNull(providers, "providers cannot be null"));
        this.managedExecutor = null;
    }

    @Override
    public AggregatedResult aggregateOffers(SearchQuery query) {
        SearchQueryValidator.validate(query);
        long startNanos = System.nanoTime();

        List<CompletableFuture<List<TravelOffer>>> futures = providers.stream()
                .map(provider -> CompletableFuture
                        .supplyAsync(() -> provider.fetchOffers(query), executor)
                        .exceptionally(ex -> List.of()))
                .toList();

        CompletableFuture<Void> allDone = CompletableFuture.allOf(
                futures.toArray(CompletableFuture[]::new)
        );

        List<TravelOffer> aggregatedOffers = allDone
                .thenApply(ignored -> futures.stream()
                        .map(CompletableFuture::join)
                        .filter(Objects::nonNull)
                        .flatMap(List::stream)
                        .toList())
                .join();

        long executionTimeMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startNanos);
        String traceId = TRACE_PREFIX + UUID.randomUUID();
        return new AggregatedResult(traceId, query, aggregatedOffers, executionTimeMs);
    }

    @Override
    public void close() {
        if (managedExecutor != null) {
            managedExecutor.shutdown();
            try {
                if (!managedExecutor.awaitTermination(10, TimeUnit.SECONDS)) {
                    managedExecutor.shutdownNow();
                }
            } catch (InterruptedException e) {
                managedExecutor.shutdownNow();
                Thread.currentThread().interrupt();
            }
        }
    }
}
