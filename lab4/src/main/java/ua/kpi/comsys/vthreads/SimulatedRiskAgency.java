package ua.kpi.comsys.vthreads;

import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

public class SimulatedRiskAgency implements RiskAgency {

    private static final int MIN_DELAY_MS = 300;
    private static final int MAX_DELAY_MS = 700;
    private static final int MIN_SCORE = 300;
    private static final int MAX_SCORE = 850;
    private static final double BLACKLIST_PROBABILITY = 0.05;

    private final String name;

    public SimulatedRiskAgency(String name) {
        this.name = name;
    }

    public static List<RiskAgency> createAll() {
        return List.of(
                new SimulatedRiskAgency("Bureau CreditHistory"),
                new SimulatedRiskAgency("BankInternalScoring"),
                new SimulatedRiskAgency("BlacklistRegistry")
        );
    }

    @Override
    public RiskScore assess(CreditRequest request) {
        ThreadLocalRandom random = ThreadLocalRandom.current();
        simulateNetworkCall(random.nextInt(MIN_DELAY_MS, MAX_DELAY_MS + 1));

        int score = random.nextInt(MIN_SCORE, MAX_SCORE + 1);
        boolean blacklisted = random.nextDouble() < BLACKLIST_PROBABILITY;
        return new RiskScore(name, score, blacklisted);
    }

    private void simulateNetworkCall(int delayMs) {
        try {
            Thread.sleep(delayMs);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new ScoringException(name + " call was interrupted", e);
        }
    }
}
