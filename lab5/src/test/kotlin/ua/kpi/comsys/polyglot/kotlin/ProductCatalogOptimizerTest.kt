package ua.kpi.comsys.polyglot.kotlin

import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.Timeout
import ua.kpi.comsys.polyglot.java.JavaProductRepository
import ua.kpi.comsys.polyglot.java.ProductBatchQuery
import java.math.BigDecimal
import java.util.concurrent.CancellationException
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.CyclicBarrier
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

@Timeout(5)
class ProductCatalogOptimizerTest {

    private val optimizers = mutableListOf<ProductCatalogOptimizer>()

    @AfterEach
    fun tearDown() {
        optimizers.forEach(ProductCatalogOptimizer::close)
    }

    private fun optimizer(repository: JavaProductRepository = JavaProductRepository()) =
        ProductCatalogOptimizer(repository).also(optimizers::add)

    private fun stubRepository(lookup: (Long) -> BigDecimal?) = object : JavaProductRepository() {
        override fun findBasePrice(productId: Long): BigDecimal? = lookup(productId)
    }

    @Test
    fun sumsKnownPricesAndUsesDefaultForUnknown() = runBlocking {
        val query = ProductBatchQuery(listOf(1L, 2L, 99L, 100L), "BOOKS")

        val summary = optimizer().calculateBatchValue(query, BigDecimal("5.00"))

        assertEquals(4, summary.processedCount())
        assertEquals(BigDecimal("259.49"), summary.totalCatalogValue())
        assertEquals(listOf("BOOKS"), summary.categories())
    }

    @Test
    fun returnsZeroForEmptyQuery() = runBlocking {
        val summary = optimizer().calculateBatchValue(ProductBatchQuery(emptyList(), "ALL"), BigDecimal.ONE)

        assertEquals(0, summary.processedCount())
        assertEquals(BigDecimal.ZERO, summary.totalCatalogValue())
    }

    @Test
    fun loadsPricesInParallel() = runBlocking {
        // The barrier opens only if all five lookups run at the same time.
        val barrier = CyclicBarrier(5)
        val repository = stubRepository {
            barrier.await(2, TimeUnit.SECONDS)
            BigDecimal.ONE
        }

        val summary = optimizer(repository).calculateBatchValue(
            ProductBatchQuery(listOf(1L, 2L, 3L, 4L, 5L), "ALL"), BigDecimal.ZERO
        )

        assertEquals(BigDecimal("5"), summary.totalCatalogValue())
    }

    @Test
    fun runsLookupsOnVirtualThreads() = runBlocking {
        val threads = ConcurrentLinkedQueue<Thread>()
        val repository = stubRepository {
            threads.add(Thread.currentThread())
            BigDecimal.ONE
        }

        optimizer(repository).calculateBatchValue(ProductBatchQuery(listOf(1L, 2L, 3L), "ALL"), BigDecimal.ZERO)

        assertEquals(3, threads.size)
        assertTrue(threads.all(Thread::isVirtual))
    }

    @Test
    fun propagatesRepositoryFailure() {
        val repository = stubRepository { id ->
            if (id == 2L) throw IllegalStateException("Database is down") else BigDecimal.ONE
        }

        val thrown = assertThrows(IllegalStateException::class.java) {
            runBlocking {
                optimizer(repository).calculateBatchValue(ProductBatchQuery(listOf(1L, 2L), "ALL"), BigDecimal.ONE)
            }
        }

        assertEquals("Database is down", thrown.message)
    }

    @Test
    fun rejectsNegativeDefaultPrice() {
        assertThrows(IllegalArgumentException::class.java) {
            runBlocking {
                optimizer().calculateBatchValue(ProductBatchQuery(listOf(1L), "ALL"), BigDecimal("-0.01"))
            }
        }
    }

    @Test
    fun facadeDoesNotCallRepositoryForInvalidArguments() {
        val calls = AtomicInteger()
        val service = optimizer(stubRepository { calls.incrementAndGet(); BigDecimal.ONE })

        assertThrows(IllegalArgumentException::class.java) {
            service.calculateBatchValueAsync(listOf(1L), BigDecimal("-1"))
        }
        assertEquals(0, calls.get())
    }

    @Test
    fun facadeCompletesExceptionallyOnRepositoryFailure() {
        val service = optimizer(stubRepository { throw IllegalStateException("Database is down") })

        val future = service.calculateBatchValueAsync(listOf(1L))

        val thrown = assertThrows(Exception::class.java) { future.join() }
        assertTrue(thrown.cause is IllegalStateException)
    }

    @Test
    fun cancelsNewWorkAfterClose() {
        val service = optimizer()
        service.close()

        val future = service.calculateBatchValueAsync(listOf(1L))

        assertThrows(CancellationException::class.java) { future.join() }
    }
}
