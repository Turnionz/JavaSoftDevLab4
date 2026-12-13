package ua.kpi.comsys.vthreads;

import java.util.List;

@FunctionalInterface
public interface TravelProvider {
    List<TravelOffer> fetchOffers(SearchQuery query);
}
