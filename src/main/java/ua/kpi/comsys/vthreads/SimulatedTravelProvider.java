package ua.kpi.comsys.vthreads;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.ThreadLocalRandom;

public class SimulatedTravelProvider implements TravelProvider {

    private static final long MIN_DELAY_MS = 200L;
    private static final long MAX_DELAY_MS = 800L;
    private static final double FAILURE_PROBABILITY = 0.15;
    private static final double MIN_PRICE = 50.00;
    private static final double MAX_PRICE = 2500.00;
    private static final double MIN_RATING = 1.0;
    private static final double MAX_RATING = 5.0;

    private final String providerName;
    private final long minDelayMs;
    private final long maxDelayMs;
    private final double failureProbability;

    public SimulatedTravelProvider(String providerName) {
        this(providerName, MIN_DELAY_MS, MAX_DELAY_MS, FAILURE_PROBABILITY);
    }

    public SimulatedTravelProvider(String providerName, long minDelayMs, long maxDelayMs, double failureProbability) {
        this.providerName = Objects.requireNonNull(providerName, "providerName cannot be null");
        if (minDelayMs < 0 || maxDelayMs < minDelayMs) {
            throw new IllegalArgumentException("Invalid delay range");
        }
        if (failureProbability < 0.0 || failureProbability > 1.0) {
            throw new IllegalArgumentException("Invalid failure probability");
        }
        this.minDelayMs = minDelayMs;
        this.maxDelayMs = maxDelayMs;
        this.failureProbability = failureProbability;
    }

    public static List<TravelProvider> defaultProviders() {
        return List.of(
                new SimulatedTravelProvider("SkyScanner"),
                new SimulatedTravelProvider("Booking"),
                new SimulatedTravelProvider("Expedia")
        );
    }

    @Override
    public List<TravelOffer> fetchOffers(SearchQuery query) {
        ThreadLocalRandom random = ThreadLocalRandom.current();
        long delayMs = (minDelayMs == maxDelayMs)
                ? minDelayMs
                : random.nextLong(minDelayMs, maxDelayMs + 1);

        try {
            if (delayMs > 0) {
                Thread.sleep(delayMs);
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new RuntimeException("Provider interrupted", e);
        }

        if (random.nextDouble() < failureProbability) {
            throw new RuntimeException("Provider timeout");
        }

        int offerCount = random.nextInt(1, 3);
        if (offerCount == 1) {
            return List.of(generateOffer(query, random, 1));
        }
        return List.of(
                generateOffer(query, random, 1),
                generateOffer(query, random, 2)
        );
    }

    private TravelOffer generateOffer(SearchQuery query, ThreadLocalRandom random, int optionIndex) {
        double rawPrice = random.nextDouble(MIN_PRICE, MAX_PRICE);
        BigDecimal price = BigDecimal.valueOf(rawPrice).setScale(2, RoundingMode.HALF_UP);

        double rawRating = random.nextDouble(MIN_RATING, MAX_RATING);
        double rating = Math.round(rawRating * 10.0) / 10.0;

        String details = String.format(
                "%s #%d: %s -> %s (%s)",
                providerName,
                optionIndex,
                query.origin(),
                query.destination(),
                query.date()
        );

        return new TravelOffer(providerName, price, rating, details);
    }
}
