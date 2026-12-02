package ua.kpi.comsys.polyglot.java;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

import java.math.BigDecimal;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@Timeout(5)
class JavaProductRepositoryTest {

    private final JavaProductRepository repository = new JavaProductRepository();

    @Test
    void returnsPriceForKnownProduct() {
        assertEquals(new BigDecimal("199.99"), repository.findBasePrice(1L));
    }

    @Test
    void returnsNullForUnknownProduct() {
        assertNull(repository.findBasePrice(42L));
    }

    @Test
    void simulatesDatabaseDelay() {
        long start = System.nanoTime();

        repository.findBasePrice(1L);

        long elapsedMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start);
        assertTrue(elapsedMs >= 150, () -> "Lookup took " + elapsedMs + " ms");
    }

    @Test
    void restoresInterruptFlag() {
        Thread.currentThread().interrupt();

        assertThrows(IllegalStateException.class, () -> repository.findBasePrice(1L));
        assertTrue(Thread.interrupted());
    }

    @Test
    void returnsStoreLocation() {
        assertEquals("KPI-COMSYS-MAIN", repository.getStoreLocation());
    }
}
