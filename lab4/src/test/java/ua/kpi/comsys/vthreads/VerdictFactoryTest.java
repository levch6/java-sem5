package ua.kpi.comsys.vthreads;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class VerdictFactoryTest {

    private static final CreditRequest REQUEST = new CreditRequest("1234567890", new BigDecimal("50000"), 24);

    private static RiskScore score(int value) {
        return new RiskScore("agency", value, false);
    }

    @ParameterizedTest
    @CsvSource({
            "650, 650, 650, 650, true",
            "649, 650, 650, 649, false",
            "850, 850, 850, 850, true",
            "300, 300, 300, 300, false",
            "850, 800, 300, 650, true"
    })
    void averagesScoresAndAppliesThreshold(int first, int second, int third, int expectedScore, boolean approved) {
        List<RiskScore> scores = List.of(score(first), score(second), score(third));

        ScoringVerdict verdict = VerdictFactory.create(REQUEST, scores, System.nanoTime());

        assertEquals(expectedScore, verdict.finalScore());
        assertEquals(approved, verdict.approved());
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 1, 2})
    void rejectsWhenAnyAgencyReportsBlacklist(int blacklistedIndex) {
        List<RiskScore> scores = IntStream.range(0, 3)
                .mapToObj(i -> new RiskScore("agency-" + i, 850, i == blacklistedIndex))
                .toList();

        ScoringVerdict verdict = VerdictFactory.create(REQUEST, scores, System.nanoTime());

        assertEquals(0, verdict.finalScore());
        assertFalse(verdict.approved());
    }

    @Test
    void fillsRequestTraceIdAndProcessingTime() {
        long startNanos = System.nanoTime() - TimeUnit.MILLISECONDS.toNanos(250);

        ScoringVerdict verdict = VerdictFactory.create(REQUEST, List.of(score(700)), startNanos);

        assertSame(REQUEST, verdict.request());
        assertTrue(verdict.traceId().startsWith("TRACE-FIN-"));
        assertDoesNotThrow(() -> UUID.fromString(verdict.traceId().substring("TRACE-FIN-".length())));
        assertTrue(verdict.processingTimeMs() >= 250);
    }
}
