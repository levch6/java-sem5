package ua.kpi.comsys.vthreads;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletionService;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorCompletionService;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class VirtualThreadScoringEngine implements FinancialScoringEngine {

    private final List<RiskAgency> agencies;

    public VirtualThreadScoringEngine(List<RiskAgency> agencies) {
        this.agencies = List.copyOf(agencies);
    }

    @Override
    public ScoringVerdict evaluateRequest(CreditRequest request) {
        CreditRequestValidator.validate(request);
        long startNanos = System.nanoTime();

        // close() waits for all subtasks, so no virtual thread outlives the request.
        try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
            try {
                return VerdictFactory.create(request, callAgencies(executor, request), startNanos);
            } finally {
                executor.shutdownNow();
            }
        } catch (ExecutionException e) {
            throw new ScoringException("Risk agency call failed", e.getCause());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new ScoringException("Scoring was interrupted", e);
        }
    }

    private List<RiskScore> callAgencies(ExecutorService executor, CreditRequest request)
            throws InterruptedException, ExecutionException {
        CompletionService<RiskScore> completionService = new ExecutorCompletionService<>(executor);
        for (RiskAgency agency : agencies) {
            completionService.submit(() -> agency.assess(request));
        }

        List<RiskScore> scores = new ArrayList<>();
        for (int i = 0; i < agencies.size(); i++) {
            scores.add(completionService.take().get());
        }
        return scores;
    }
}
