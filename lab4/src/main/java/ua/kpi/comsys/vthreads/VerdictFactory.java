package ua.kpi.comsys.vthreads;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

final class VerdictFactory {

    private static final String TRACE_ID_PREFIX = "TRACE-FIN-";
    private static final int APPROVAL_THRESHOLD = 650;

    private VerdictFactory() {
    }

    static ScoringVerdict create(CreditRequest request, List<RiskScore> scores, long startNanos) {
        boolean blacklisted = scores.stream().anyMatch(RiskScore::isBlacklisted);
        int finalScore = blacklisted ? 0 : averageScore(scores);
        boolean approved = !blacklisted && finalScore >= APPROVAL_THRESHOLD;
        long processingTimeMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startNanos);

        return new ScoringVerdict(
                TRACE_ID_PREFIX + UUID.randomUUID(), request, finalScore, approved, processingTimeMs);
    }

    private static int averageScore(List<RiskScore> scores) {
        return scores.stream().mapToInt(RiskScore::score).sum() / scores.size();
    }
}
