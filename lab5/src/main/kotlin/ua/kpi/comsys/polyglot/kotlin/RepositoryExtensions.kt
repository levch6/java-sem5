package ua.kpi.comsys.polyglot.kotlin

import ua.kpi.comsys.polyglot.java.JavaProductRepository
import java.math.BigDecimal

fun JavaProductRepository.storeHeader(): String = "<< STORE: ${getStoreLocation()} >>"

// Without @JvmName Java would see a static findBasePrice that is easy to confuse with the member method.
@JvmName("findBasePriceOrDefault")
fun JavaProductRepository.findBasePrice(productId: Long, defaultPrice: BigDecimal): BigDecimal =
    findBasePrice(productId) ?: defaultPrice
