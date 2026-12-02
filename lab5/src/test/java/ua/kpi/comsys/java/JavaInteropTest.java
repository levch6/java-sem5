package ua.kpi.comsys.java;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import ua.kpi.comsys.polyglot.java.JavaProductRepository;
import ua.kpi.comsys.polyglot.java.PricingSummary;
import ua.kpi.comsys.polyglot.kotlin.ProductCatalogOptimizer;
import ua.kpi.comsys.polyglot.kotlin.RepositoryExtensionsKt;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

// Calls the Kotlin API exactly as a Java client sees it.
@Timeout(5)
class JavaInteropTest {

    private final JavaProductRepository repository = new JavaProductRepository();
    private final ProductCatalogOptimizer optimizer = ProductCatalogOptimizer.create(repository);

    @AfterEach
    void tearDown() {
        optimizer.close();
    }

    @Test
    void callsExtensionFunctionAsStaticMethod() {
        assertEquals("<< STORE: KPI-COMSYS-MAIN >>", RepositoryExtensionsKt.storeHeader(repository));
    }

    @Test
    void callsExtensionUnderJvmName() {
        assertEquals(new BigDecimal("49.50"),
                RepositoryExtensionsKt.findBasePriceOrDefault(repository, 2L, BigDecimal.ONE));
        assertEquals(BigDecimal.ONE, RepositoryExtensionsKt.findBasePriceOrDefault(repository, 42L, BigDecimal.ONE));
    }

    @Test
    void usesAllDefaultArguments() {
        PricingSummary summary = optimizer.calculateBatchValueAsync(List.of(1L, 42L)).join();

        assertEquals(new PricingSummary(2, new BigDecimal("209.99"), List.of("ALL")), summary);
    }

    @Test
    void overridesDefaultPrice() {
        PricingSummary summary = optimizer.calculateBatchValueAsync(List.of(2L, 42L), new BigDecimal("0.50")).join();

        assertEquals(new BigDecimal("50.00"), summary.totalCatalogValue());
    }

    @Test
    void passesAllArguments() {
        PricingSummary summary =
                optimizer.calculateBatchValueAsync(List.of(4L), BigDecimal.ZERO, "ELECTRONICS").join();

        assertEquals(new PricingSummary(1, new BigDecimal("15.75"), List.of("ELECTRONICS")), summary);
    }

    @Test
    void reportsInvalidArgumentsSynchronously() {
        assertThrows(IllegalArgumentException.class,
                () -> optimizer.calculateBatchValueAsync(List.of(1L), new BigDecimal("-1")));
        assertThrows(IllegalArgumentException.class,
                () -> optimizer.calculateBatchValueAsync(List.of(1L), BigDecimal.ONE, " "));
    }

    @Test
    void createsServiceWithDefaultRepository() {
        try (ProductCatalogOptimizer service = ProductCatalogOptimizer.create()) {
            assertEquals(new BigDecimal("1250.00"),
                    service.calculateBatchValueAsync(List.of(3L)).join().totalCatalogValue());
        }
    }

    @Test
    void runsHybridApp() {
        HybridApp.main(new String[0]);
    }
}
