package ua.kpi.comsys.vthreads;

import java.time.LocalDate;
import java.util.regex.Pattern;

public final class SearchQueryValidator {

    private static final Pattern IATA_CODE_PATTERN = Pattern.compile("^[A-Z]{3}$");

    private SearchQueryValidator() {
    }

    public static void validate(SearchQuery query) {
        if (query == null) {
            throw new IllegalArgumentException("SearchQuery cannot be null");
        }
        validateIataCode(query.origin(), "origin");
        validateIataCode(query.destination(), "destination");

        if (query.origin().equals(query.destination())) {
            throw new IllegalArgumentException("destination must not be equal to origin: " + query.destination());
        }

        LocalDate date = query.date();
        if (date == null) {
            throw new IllegalArgumentException("date cannot be null");
        }

        LocalDate today = LocalDate.now();
        LocalDate maxAllowedDate = today.plusYears(1);
        if (date.isBefore(today) || date.isAfter(maxAllowedDate)) {
            throw new IllegalArgumentException(
                    "date must be between " + today + " and " + maxAllowedDate + ", got: " + date
            );
        }
    }

    private static void validateIataCode(String code, String fieldName) {
        if (code == null || !IATA_CODE_PATTERN.matcher(code).matches()) {
            throw new IllegalArgumentException(
                    fieldName + " must be a 3-letter uppercase IATA code, got: " + code
            );
        }
    }
}
