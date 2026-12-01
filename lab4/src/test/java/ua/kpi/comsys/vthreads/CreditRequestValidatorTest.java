package ua.kpi.comsys.vthreads;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

class CreditRequestValidatorTest {

    private static final String TAX_ID = "1234567890";
    private static final BigDecimal AMOUNT = new BigDecimal("50000.00");
    private static final int TERM = 24;

    private static void assertInvalid(CreditRequest request) {
        assertThrows(IllegalArgumentException.class, () -> CreditRequestValidator.validate(request));
    }

    private static void assertValid(CreditRequest request) {
        assertDoesNotThrow(() -> CreditRequestValidator.validate(request));
    }

    @Test
    void rejectsNullRequest() {
        assertInvalid(null);
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"123456789", "12345678901", "12345abcde", " 1234567890", "1234567890\n", "١٢٣٤٥٦٧٨٩٠"})
    void rejectsInvalidTaxId(String taxId) {
        assertInvalid(new CreditRequest(taxId, AMOUNT, TERM));
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"-5000", "0", "999.99", "1000000.01"})
    void rejectsInvalidAmount(BigDecimal amount) {
        assertInvalid(new CreditRequest(TAX_ID, amount, TERM));
    }

    @ParameterizedTest
    @ValueSource(strings = {"1000", "1000.00", "1000000", "1000000.00"})
    void acceptsBoundaryAmounts(BigDecimal amount) {
        assertValid(new CreditRequest(TAX_ID, amount, TERM));
    }

    @ParameterizedTest
    @ValueSource(ints = {Integer.MIN_VALUE, -1, 0, 121})
    void rejectsInvalidTerm(int termMonths) {
        assertInvalid(new CreditRequest(TAX_ID, AMOUNT, termMonths));
    }

    @ParameterizedTest
    @ValueSource(ints = {1, 120})
    void acceptsBoundaryTerms(int termMonths) {
        assertValid(new CreditRequest(TAX_ID, AMOUNT, termMonths));
    }
}
