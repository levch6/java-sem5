package ua.kpi.comsys.vthreads;

import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class CompletableFutureScoringEngine implements FinancialScoringEngine, AutoCloseable {

    private final List<RiskAgency> agencies;
    private final ExecutorService executor;

    public CompletableFutureScoringEngine(List<RiskAgency> agencies, int poolSize) {
        this.agencies = List.copyOf(agencies);
        this.executor = Executors.newFixedThreadPool(poolSize);
    }

    @Override
    public ScoringVerdict evaluateRequest(CreditRequest request) {
        CreditRequestValidator.validate(request);
        long startNanos = System.nanoTime();

        List<CompletableFuture<RiskScore>> calls = agencies.stream()
                .map(agency -> CompletableFuture.supplyAsync(() -> agency.assess(request), executor))
                .toList();
        try {
            return combine(calls)
                    .thenApply(scores -> VerdictFactory.create(request, scores, startNanos))
                    .get();
        } catch (ExecutionException e) {
            throw new ScoringException("Risk agency call failed", e.getCause());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new ScoringException("Scoring was interrupted", e);
        } finally {
            calls.forEach(call -> call.cancel(true));
        }
    }

    private static CompletableFuture<List<RiskScore>> combine(List<CompletableFuture<RiskScore>> calls) {
        CompletableFuture<Void> all = CompletableFuture.allOf(calls.toArray(CompletableFuture[]::new));

        // allOf() waits for every call, so the first failure has to complete it explicitly.
        calls.forEach(call -> call.whenComplete((score, error) -> {
            if (error != null) {
                all.completeExceptionally(error);
            }
        }));

        return all.thenApply(ignored -> calls.stream().map(CompletableFuture::join).toList());
    }

    @Override
    public void close() {
        executor.close();
    }
}
