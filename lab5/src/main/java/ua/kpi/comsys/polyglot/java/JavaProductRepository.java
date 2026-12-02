package ua.kpi.comsys.polyglot.java;

import org.jspecify.annotations.Nullable;

import java.math.BigDecimal;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

public class JavaProductRepository {

    private static final int MIN_DELAY_MS = 150;
    private static final int MAX_DELAY_MS = 250;

    private final Map<Long, BigDecimal> basePrices;

    public JavaProductRepository() {
        this.basePrices = Map.of(
                1L, new BigDecimal("199.99"),
                2L, new BigDecimal("49.50"),
                3L, new BigDecimal("1250.00"),
                4L, new BigDecimal("15.75"),
                5L, new BigDecimal("899.00")
        );
    }

    // This function may return NULL
    public @Nullable BigDecimal findBasePrice(long productId) {
        simulateDatabaseCall();
        return basePrices.get(productId);
    }

    public String getStoreLocation() {
        return "KPI-COMSYS-MAIN";
    }

    private static void simulateDatabaseCall() {
        try {
            Thread.sleep(ThreadLocalRandom.current().nextInt(MIN_DELAY_MS, MAX_DELAY_MS + 1));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Price lookup was interrupted", e);
        }
    }
}
