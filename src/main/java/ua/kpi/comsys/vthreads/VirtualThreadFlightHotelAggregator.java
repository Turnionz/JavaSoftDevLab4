package ua.kpi.comsys.vthreads;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

public class VirtualThreadFlightHotelAggregator implements FlightHotelAggregator {

    private static final String TRACE_PREFIX = "TRACE-FLIGHT-";

    private final List<TravelProvider> providers;

    public VirtualThreadFlightHotelAggregator() {
        this(SimulatedTravelProvider.defaultProviders());
    }

    public VirtualThreadFlightHotelAggregator(List<TravelProvider> providers) {
        this.providers = List.copyOf(Objects.requireNonNull(providers, "providers cannot be null"));
    }

    @Override
    public AggregatedResult aggregateOffers(SearchQuery query) {
        SearchQueryValidator.validate(query);
        long startNanos = System.nanoTime();

        List<TravelOffer> aggregatedOffers = new ArrayList<>();
        try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
            List<Future<List<TravelOffer>>> futures = new ArrayList<>(providers.size());
            for (TravelProvider provider : providers) {
                futures.add(executor.submit(() -> provider.fetchOffers(query)));
            }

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
        }

        long executionTimeMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startNanos);
        String traceId = TRACE_PREFIX + UUID.randomUUID();
        return new AggregatedResult(traceId, query, List.copyOf(aggregatedOffers), executionTimeMs);
    }
}
