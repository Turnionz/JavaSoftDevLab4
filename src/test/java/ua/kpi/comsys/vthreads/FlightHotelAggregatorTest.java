package ua.kpi.comsys.vthreads;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FlightHotelAggregatorTest {

    private static SearchQuery validQuery() {
        return new SearchQuery("KBP", "LHR", LocalDate.now().plusDays(14));
    }

    static Stream<FlightHotelAggregator> defaultAggregators() {
        return Stream.of(
                new ThreadPoolFlightHotelAggregator(6),
                new CompletableFutureFlightHotelAggregator(6),
                new VirtualThreadFlightHotelAggregator()
        );
    }

    private static List<FlightHotelAggregator> createAggregatorsWithProviders(List<TravelProvider> providers) {
        return List.of(
                new ThreadPoolFlightHotelAggregator(4, providers),
                new CompletableFutureFlightHotelAggregator(4, providers),
                new VirtualThreadFlightHotelAggregator(providers)
        );
    }

    @ParameterizedTest
    @MethodSource("defaultAggregators")
    @DisplayName("All implementations validate SearchQuery before executing providers")
    void shouldValidateInvalidQueryAcrossAllImplementations(FlightHotelAggregator aggregator) {
        assertThrows(IllegalArgumentException.class, () -> aggregator.aggregateOffers(null));
        assertThrows(IllegalArgumentException.class,
                () -> aggregator.aggregateOffers(new SearchQuery("KBP", "KBP", LocalDate.now().plusDays(5))));
        assertThrows(IllegalArgumentException.class,
                () -> aggregator.aggregateOffers(new SearchQuery("abc", "LHR", LocalDate.now().plusDays(5))));
        assertThrows(IllegalArgumentException.class,
                () -> aggregator.aggregateOffers(new SearchQuery("KBP", "LHR", LocalDate.now().minusDays(1))));

        if (aggregator instanceof AutoCloseable closeable) {
            assertDoesNotThrow(closeable::close);
        }
    }

    @Test
    @DisplayName("All implementations aggregate offers from all 3 providers in parallel")
    void shouldAggregateOffersFromAllProvidersInParallel() {
        List<TravelProvider> deterministicProviders = List.of(
                new SimulatedTravelProvider("SkyScanner", 220, 220, 0.0),
                new SimulatedTravelProvider("Booking", 220, 220, 0.0),
                new SimulatedTravelProvider("Expedia", 220, 220, 0.0)
        );

        SearchQuery query = validQuery();
        for (FlightHotelAggregator aggregator : createAggregatorsWithProviders(deterministicProviders)) {
            long startNanos = System.nanoTime();
            AggregatedResult result = aggregator.aggregateOffers(query);
            long wallTimeMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startNanos);

            assertNotNull(result);
            assertTrue(result.traceId().startsWith("TRACE-FLIGHT-"));
            String uuidPart = result.traceId().substring("TRACE-FLIGHT-".length());
            assertDoesNotThrow(() -> UUID.fromString(uuidPart));

            assertEquals(query, result.query());
            assertTrue(result.offers().size() >= 3);
            assertTrue(wallTimeMs < 550, "Expected parallel execution under 550ms, got: " + wallTimeMs + "ms");

            for (TravelOffer offer : result.offers()) {
                assertTrue(offer.price().compareTo(new BigDecimal("50.00")) >= 0);
                assertTrue(offer.price().compareTo(new BigDecimal("2500.00")) <= 0);
                assertTrue(offer.rating() >= 1.0 && offer.rating() <= 5.0);
            }

            if (aggregator instanceof AutoCloseable closeable) {
                assertDoesNotThrow(closeable::close);
            }
        }
    }

    @Test
    @DisplayName("All implementations ignore timed-out providers and return offers from surviving ones")
    void shouldIgnoreFailedProvidersAndMergeSuccessfulOffers() {
        TravelProvider failingProvider = query -> {
            throw new RuntimeException("Provider timeout");
        };
        TravelProvider healthyBooking = new SimulatedTravelProvider("Booking", 50, 50, 0.0);
        TravelProvider healthyExpedia = new SimulatedTravelProvider("Expedia", 50, 50, 0.0);

        List<TravelProvider> mixedProviders = List.of(failingProvider, healthyBooking, healthyExpedia);
        SearchQuery query = validQuery();

        for (FlightHotelAggregator aggregator : createAggregatorsWithProviders(mixedProviders)) {
            AggregatedResult result = aggregator.aggregateOffers(query);

            assertNotNull(result);
            assertTrue(result.offers().size() >= 2);
            assertTrue(result.offers().stream().noneMatch(o -> o.providerName().equals("SkyScanner")));

            if (aggregator instanceof AutoCloseable closeable) {
                assertDoesNotThrow(closeable::close);
            }
        }
    }

    @Test
    @DisplayName("All implementations return empty offer list when all 3 providers fail")
    void shouldReturnEmptyOffersWhenAllProvidersFail() {
        TravelProvider failingProvider = query -> {
            throw new RuntimeException("Provider timeout");
        };
        List<TravelProvider> allFailing = List.of(failingProvider, failingProvider, failingProvider);
        SearchQuery query = validQuery();

        for (FlightHotelAggregator aggregator : createAggregatorsWithProviders(allFailing)) {
            AggregatedResult result = aggregator.aggregateOffers(query);

            assertNotNull(result);
            assertTrue(result.offers().isEmpty());

            if (aggregator instanceof AutoCloseable closeable) {
                assertDoesNotThrow(closeable::close);
            }
        }
    }
}
