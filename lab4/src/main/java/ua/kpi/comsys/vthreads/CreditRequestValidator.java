package ua.kpi.comsys.vthreads;

import java.math.BigDecimal;
import java.util.regex.Pattern;

final class CreditRequestValidator {

    private static final Pattern TAX_ID_PATTERN = Pattern.compile("\\d{10}");
    private static final BigDecimal MIN_AMOUNT = new BigDecimal("1000.00");
    private static final BigDecimal MAX_AMOUNT = new BigDecimal("1000000.00");
    private static final int MIN_TERM_MONTHS = 1;
    private static final int MAX_TERM_MONTHS = 120;

    private CreditRequestValidator() {
    }

    static void validate(CreditRequest request) {
        if (request == null) {
            throw new IllegalArgumentException("Credit request cannot be null");
        }
        validateTaxId(request.taxId());
        validateAmount(request.requestedAmount());
        validateTerm(request.termMonths());
    }

    private static void validateTaxId(String taxId) {
        if (taxId == null || !TAX_ID_PATTERN.matcher(taxId).matches()) {
            throw new IllegalArgumentException("Tax ID must contain exactly 10 digits");
        }
    }

    private static void validateAmount(BigDecimal amount) {
        if (amount == null || amount.compareTo(MIN_AMOUNT) < 0 || amount.compareTo(MAX_AMOUNT) > 0) {
            throw new IllegalArgumentException(
                    "Requested amount must be between " + MIN_AMOUNT + " and " + MAX_AMOUNT + " UAH");
        }
    }

    private static void validateTerm(int termMonths) {
        if (termMonths < MIN_TERM_MONTHS || termMonths > MAX_TERM_MONTHS) {
            throw new IllegalArgumentException(
                    "Term must be between " + MIN_TERM_MONTHS + " and " + MAX_TERM_MONTHS + " months");
        }
    }
}
