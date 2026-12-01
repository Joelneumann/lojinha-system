package de.joelneumann.lojinha.domain.service

import de.joelneumann.lojinha.domain.model.DiningHallMasterItem
import de.joelneumann.lojinha.domain.model.Product
import de.joelneumann.lojinha.domain.model.ShoppingListItem
import de.joelneumann.lojinha.domain.model.UnitType
import kotlin.math.round

object ShoppingListPriceEstimator {

    /**
     * Parses a numeric quantity for a Lojinha product (count for PIECE, kg for WEIGHT).
     */
    fun parseNumericQuantity(rawQuantity: String, unitType: UnitType): Double? {
        val trimmed = rawQuantity.trim()
        if (trimmed.isBlank()) return null

        return when (unitType) {
            UnitType.PIECE -> {
                val digits = trimmed.takeWhile { it.isDigit() }
                val qty = digits.toLongOrNull() ?: return null
                if (qty <= 0L) null else qty.toDouble()
            }
            UnitType.WEIGHT -> {
                val lower = trimmed.lowercase()
                val kgValue = when {
                    lower.endsWith("kg") -> lower.dropLast(2).trim().replace(',', '.').toDoubleOrNull()
                    lower.endsWith("g") -> lower.dropLast(1).trim().replace(',', '.').toDoubleOrNull()?.div(1000.0)
                    else -> trimmed.replace(',', '.').toDoubleOrNull()
                } ?: return null
                if (!kgValue.isFinite() || kgValue <= 0.0) null else kgValue
            }
        }
    }

    /**
     * Estimates the item's total price in cents:
     * - If linked to a Lojinha [Product], multiplies `product.basePrice` by the parsed quantity.
     * - Otherwise falls back to [ShoppingListItem.estimatedPriceCents].
     */
    fun estimateItemPriceCents(item: ShoppingListItem, product: Product?): Long? {
        if (product != null) {
            val qty = parseNumericQuantity(item.quantity, product.unitType) ?: return item.estimatedPriceCents
            val estimated = round(qty * product.basePrice)
            return if (estimated.isFinite() && estimated >= 0.0) estimated.toLong() else item.estimatedPriceCents
        }
        return item.estimatedPriceCents
    }

    fun estimateMasterItemPriceCents(item: DiningHallMasterItem, product: Product?): Long? {
        if (product != null) {
            val qty = parseNumericQuantity(item.defaultQuantity, product.unitType) ?: return item.estimatedPriceCents
            val estimated = round(qty * product.basePrice)
            return if (estimated.isFinite() && estimated >= 0.0) estimated.toLong() else item.estimatedPriceCents
        }
        return item.estimatedPriceCents
    }

    fun estimateTotalCents(items: List<ShoppingListItem>, productsById: Map<String, Product>): Long {
        var total = 0L
        for (item in items) {
            val product = item.productId?.let { productsById[it] }
            val cents = estimateItemPriceCents(item, product)
            if (cents != null && cents > 0L) {
                total += cents
            }
        }
        return total
    }
}
