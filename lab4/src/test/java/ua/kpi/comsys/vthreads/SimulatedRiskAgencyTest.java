package ua.kpi.comsys.vthreads;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

import java.math.BigDecimal;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@Timeout(10)
class SimulatedRiskAgencyTest {

    private static final CreditRequest REQUEST = new CreditRequest("1234567890", new BigDecimal("50000"), 24);

    @Test
    void createsThreeNamedAgencies() {
        List<String> names = SimulatedRiskAgency.createAll().stream()
                .map(agency -> agency.assess(REQUEST).agencyName())
                .toList();

        assertEquals(List.of("Bureau CreditHistory", "BankInternalScoring", "BlacklistRegistry"), names);
    }

    @Test
    void generatesScoresWithinRange() throws Exception {
        RiskAgency agency = new SimulatedRiskAgency("agency");
        Callable<RiskScore> call = () -> agency.assess(REQUEST);

        try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
            for (Future<RiskScore> future : executor.invokeAll(Collections.nCopies(1_000, call))) {
                int score = future.get().score();
                assertTrue(score >= 300 && score <= 850, () -> "Unexpected score: " + score);
            }
        }
    }

    @Test
    void blocksForAtLeastMinimumDelay() {
        long start = System.nanoTime();

        new SimulatedRiskAgency("agency").assess(REQUEST);

        assertTrue(TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start) >= 300);
    }

    @Test
    void restoresInterruptFlagWhenInterrupted() {
        Thread.currentThread().interrupt();

        assertThrows(ScoringException.class, () -> new SimulatedRiskAgency("agency").assess(REQUEST));
        assertTrue(Thread.interrupted());
    }
}
