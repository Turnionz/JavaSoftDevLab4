package ua.kpi.comsys.vthreads;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

class SearchQueryValidationTest {

    @Test
    @DisplayName("validate throws IllegalArgumentException when SearchQuery is null")
    void shouldThrowWhenQueryIsNull() {
        assertThrows(IllegalArgumentException.class, () -> SearchQueryValidator.validate(null));
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"   ", "kbp", "Kbp", "KB", "KBPA", "123", "K1P"})
    @DisplayName("validate throws IllegalArgumentException for invalid origin IATA code")
    void shouldThrowForInvalidOrigin(String invalidOrigin) {
        SearchQuery query = new SearchQuery(invalidOrigin, "LHR", LocalDate.now().plusDays(10));
        assertThrows(IllegalArgumentException.class, () -> SearchQueryValidator.validate(query));
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"   ", "lhr", "Lhr", "LH", "LHRA", "999"})
    @DisplayName("validate throws IllegalArgumentException for invalid destination IATA code")
    void shouldThrowForInvalidDestination(String invalidDestination) {
        SearchQuery query = new SearchQuery("KBP", invalidDestination, LocalDate.now().plusDays(10));
        assertThrows(IllegalArgumentException.class, () -> SearchQueryValidator.validate(query));
    }

    @Test
    @DisplayName("validate throws IllegalArgumentException when destination equals origin")
    void shouldThrowWhenDestinationEqualsOrigin() {
        SearchQuery query = new SearchQuery("JFK", "JFK", LocalDate.now().plusDays(5));
        assertThrows(IllegalArgumentException.class, () -> SearchQueryValidator.validate(query));
    }

    @Test
    @DisplayName("validate throws IllegalArgumentException when date is null, in the past, or more than 1 year ahead")
    void shouldThrowForInvalidDate() {
        assertThrows(IllegalArgumentException.class,
                () -> SearchQueryValidator.validate(new SearchQuery("KBP", "CDG", null)));
        assertThrows(IllegalArgumentException.class,
                () -> SearchQueryValidator.validate(new SearchQuery("KBP", "CDG", LocalDate.now().minusDays(1))));
        assertThrows(IllegalArgumentException.class,
                () -> SearchQueryValidator.validate(new SearchQuery("KBP", "CDG", LocalDate.now().plusYears(1).plusDays(1))));
    }

    @Test
    @DisplayName("validate accepts valid IATA codes and boundary dates")
    void shouldAcceptValidQueries() {
        assertDoesNotThrow(() -> SearchQueryValidator.validate(
                new SearchQuery("KBP", "FRA", LocalDate.now())
        ));
        assertDoesNotThrow(() -> SearchQueryValidator.validate(
                new SearchQuery("LHR", "JFK", LocalDate.now().plusYears(1))
        ));
    }
}
