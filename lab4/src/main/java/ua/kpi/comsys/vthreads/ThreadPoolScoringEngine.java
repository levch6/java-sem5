package ua.kpi.comsys.vthreads;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletionService;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorCompletionService;
import java.util.concurrent.Future;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

public class ThreadPoolScoringEngine implements FinancialScoringEngine, AutoCloseable {

    private final List<RiskAgency> agencies;
    private final ThreadPoolExecutor executor;

    public ThreadPoolScoringEngine(List<RiskAgency> agencies, int poolSize) {
        this.agencies = List.copyOf(agencies);
        this.executor = new ThreadPoolExecutor(
                poolSize, poolSize, 0L, TimeUnit.MILLISECONDS, new LinkedBlockingQueue<>());
    }

    @Override
    public ScoringVerdict evaluateRequest(CreditRequest request) {
        CreditRequestValidator.validate(request);
        long startNanos = System.nanoTime();

        CompletionService<RiskScore> completionService = new ExecutorCompletionService<>(executor);
        List<Future<RiskScore>> calls = new ArrayList<>();
        try {
            for (RiskAgency agency : agencies) {
                calls.add(completionService.submit(() -> agency.assess(request)));
            }

            List<RiskScore> scores = new ArrayList<>();
            for (int i = 0; i < calls.size(); i++) {
                scores.add(completionService.take().get());
            }
            return VerdictFactory.create(request, scores, startNanos);
        } catch (ExecutionException e) {
            throw new ScoringException("Risk agency call failed", e.getCause());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new ScoringException("Scoring was interrupted", e);
        } finally {
            calls.forEach(call -> call.cancel(true));
        }
    }

    @Override
    public void close() {
        executor.close();
    }
}
