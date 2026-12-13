package ua.kpi.comsys.vthreads;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Future;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

public class ThreadPoolFlightHotelAggregator implements FlightHotelAggregator, AutoCloseable {

    private static final int DEFAULT_POOL_SIZE = 100;
    private static final String TRACE_PREFIX = "TRACE-FLIGHT-";

    private final ThreadPoolExecutor executor;
    private final List<TravelProvider> providers;

    public ThreadPoolFlightHotelAggregator() {
        this(DEFAULT_POOL_SIZE, SimulatedTravelProvider.defaultProviders());
    }

    public ThreadPoolFlightHotelAggregator(int poolSize) {
        this(poolSize, SimulatedTravelProvider.defaultProviders());
    }

    public ThreadPoolFlightHotelAggregator(int poolSize, List<TravelProvider> providers) {
        if (poolSize <= 0) {
            throw new IllegalArgumentException("poolSize must be greater than 0");
        }
        this.providers = List.copyOf(Objects.requireNonNull(providers, "providers cannot be null"));
        this.executor = new ThreadPoolExecutor(
                poolSize,
                poolSize,
                0L,
                TimeUnit.MILLISECONDS,
                new LinkedBlockingQueue<>()
        );
    }

    @Override
    public AggregatedResult aggregateOffers(SearchQuery query) {
        SearchQueryValidator.validate(query);
        long startNanos = System.nanoTime();

        List<Future<List<TravelOffer>>> futures = new ArrayList<>(providers.size());
        for (TravelProvider provider : providers) {
            futures.add(executor.submit(() -> provider.fetchOffers(query)));
        }

        List<TravelOffer> aggregatedOffers = new ArrayList<>();
        for (Future<List<TravelOffer>> future : futures) {
            try {
                List<TravelOffer> providerOffers = future.get();
                if (providerOffers != null) {
                    aggregatedOffers.addAll(providerOffers);
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            } catch (ExecutionException ignored) {
                // Ignore failed provider per specification
            }
        }

        long executionTimeMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startNanos);
        String traceId = TRACE_PREFIX + UUID.randomUUID();
        return new AggregatedResult(traceId, query, List.copyOf(aggregatedOffers), executionTimeMs);
    }

    @Override
    public void close() {
        executor.shutdown();
        try {
            if (!executor.awaitTermination(10, TimeUnit.SECONDS)) {
                executor.shutdownNow();
            }
        } catch (InterruptedException e) {
            executor.shutdownNow();
            Thread.currentThread().interrupt();
        }
    }
}
