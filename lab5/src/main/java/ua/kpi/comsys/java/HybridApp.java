package ua.kpi.comsys.java;

import ua.kpi.comsys.polyglot.java.JavaProductRepository;
import ua.kpi.comsys.polyglot.java.PricingSummary;
import ua.kpi.comsys.polyglot.kotlin.ProductCatalogOptimizer;
import ua.kpi.comsys.polyglot.kotlin.RepositoryExtensionsKt;

import java.util.List;
import java.util.concurrent.CompletableFuture;

public class HybridApp {

    public static void main(String[] args) {
        System.out.println("=== Java 25 - Kotlin Polyglot Interop Application ===");

        var repo = new JavaProductRepository();

        String badge = RepositoryExtensionsKt.storeHeader(repo);
        System.out.println("Extension Result: " + badge);

        try (var service = ProductCatalogOptimizer.create(repo)) {
            // Product 42 is unknown, so the default price is used for it.
            CompletableFuture<PricingSummary> future = service.calculateBatchValueAsync(List.of(1L, 2L, 3L, 42L));

            var result = future.join();
            System.out.println("Processed result; " + result);
        }
    }
}
