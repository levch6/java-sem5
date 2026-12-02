package ua.kpi.comsys.polyglot.java;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ProductRecordsTest {

    @Test
    void queryRejectsNullArguments() {
        assertThrows(NullPointerException.class, () -> new ProductBatchQuery(null, "ALL"));
        assertThrows(NullPointerException.class, () -> new ProductBatchQuery(List.of(1L), null));
    }

    @Test
    void queryRejectsNullProductId() {
        assertThrows(NullPointerException.class, () -> new ProductBatchQuery(Arrays.asList(1L, null), "ALL"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", " ", "\t"})
    void queryRejectsBlankCategory(String category) {
        assertThrows(IllegalArgumentException.class, () -> new ProductBatchQuery(List.of(1L), category));
    }

    @Test
    void queryCopiesProductIds() {
        List<Long> ids = new ArrayList<>(List.of(1L, 2L));
        ProductBatchQuery query = new ProductBatchQuery(ids, "ALL");

        ids.add(3L);

        assertEquals(List.of(1L, 2L), query.productIds());
        assertThrows(UnsupportedOperationException.class, () -> query.productIds().add(4L));
    }

    @Test
    void summaryRejectsInvalidValues() {
        assertThrows(IllegalArgumentException.class, () -> new PricingSummary(-1, BigDecimal.ZERO, List.of()));
        assertThrows(NullPointerException.class, () -> new PricingSummary(0, null, List.of()));
        assertThrows(NullPointerException.class, () -> new PricingSummary(0, BigDecimal.ZERO, null));
    }

    @Test
    void summaryCopiesCategories() {
        List<String> categories = new ArrayList<>(List.of("ALL"));
        PricingSummary summary = new PricingSummary(1, BigDecimal.ONE, categories);

        categories.add("OTHER");

        assertEquals(List.of("ALL"), summary.categories());
    }
}
