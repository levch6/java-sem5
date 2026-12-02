package ua.kpi.comsys.polyglot.kotlin

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExecutorCoroutineDispatcher
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.future.future
import ua.kpi.comsys.polyglot.java.JavaProductRepository
import ua.kpi.comsys.polyglot.java.PricingSummary
import ua.kpi.comsys.polyglot.java.ProductBatchQuery
import java.math.BigDecimal
import java.util.concurrent.CompletableFuture
import java.util.concurrent.Executors

class ProductCatalogOptimizer(
    private val repository: JavaProductRepository
) : AutoCloseable {

    private val loomDispatcher: ExecutorCoroutineDispatcher =
        Executors.newVirtualThreadPerTaskExecutor().asCoroutineDispatcher()

    private val facadeScope = CoroutineScope(SupervisorJob() + loomDispatcher)

    suspend fun calculateBatchValue(
        query: ProductBatchQuery,
        defaultPrice: BigDecimal
    ): PricingSummary = coroutineScope {
        requireNonNegative(defaultPrice)

        val prices: List<BigDecimal> = query.productIds()
            .map { id -> async(loomDispatcher) { repository.findBasePrice(id) ?: defaultPrice } }
            .awaitAll()

        val sum = prices.fold(BigDecimal.ZERO, BigDecimal::add)
        PricingSummary(prices.size, sum, listOf(query.categoryFilter()))
    }

    @JvmOverloads
    @Throws(IllegalArgumentException::class)
    fun calculateBatchValueAsync(
        productIds: List<Long>,
        defaultPrice: BigDecimal = BigDecimal.TEN,
        categoryFilter: String = DEFAULT_CATEGORY
    ): CompletableFuture<PricingSummary> {
        // Invalid arguments are reported to the caller directly, not through the future.
        requireNonNegative(defaultPrice)
        val query = ProductBatchQuery(productIds, categoryFilter)

        return facadeScope.future { calculateBatchValue(query, defaultPrice) }
    }

    override fun close() {
        facadeScope.cancel()
        loomDispatcher.close()
    }

    private fun requireNonNegative(defaultPrice: BigDecimal) {
        require(defaultPrice.signum() >= 0) { "Default price cannot be negative" }
    }

    companion object {
        const val DEFAULT_CATEGORY = "ALL"

        @JvmStatic
        @JvmOverloads
        fun create(repository: JavaProductRepository = JavaProductRepository()): ProductCatalogOptimizer =
            ProductCatalogOptimizer(repository)
    }
}
