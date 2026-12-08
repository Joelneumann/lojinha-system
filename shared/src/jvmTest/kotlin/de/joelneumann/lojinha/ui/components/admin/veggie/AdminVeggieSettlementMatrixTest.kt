package de.joelneumann.lojinha.ui.components.admin.veggie

import de.joelneumann.lojinha.domain.model.VeggieQuantityScaling
import de.joelneumann.lojinha.domain.model.VeggieRoundStatus
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class AdminVeggieSettlementMatrixTest {

    @Test
    fun testEqualIntegerAndDecimalValuesAreNotHighlighted() {
        val twoUnits = VeggieQuantityScaling.fromWholeUnits(2)
        assertFalse(isDeliveredDifferentFromOrdered("2", twoUnits, deliveryAllowDecimals = false))
        assertFalse(isDeliveredDifferentFromOrdered("2", twoUnits, deliveryAllowDecimals = true))
        assertFalse(isDeliveredDifferentFromOrdered("2.0", twoUnits, deliveryAllowDecimals = true))
        assertFalse(isDeliveredDifferentFromOrdered("2,0", twoUnits, deliveryAllowDecimals = true))

        val oneAndHalf = VeggieQuantityScaling.fromDouble(1.5, allowDecimals = true)
        assertFalse(isDeliveredDifferentFromOrdered("1.5", oneAndHalf, deliveryAllowDecimals = true))
        assertFalse(isDeliveredDifferentFromOrdered("1,5", oneAndHalf, deliveryAllowDecimals = true))
    }

    @Test
    fun testDifferentValuesAreHighlighted() {
        val twoUnits = VeggieQuantityScaling.fromWholeUnits(2)
        assertTrue(isDeliveredDifferentFromOrdered("3", twoUnits, deliveryAllowDecimals = false))
        assertTrue(isDeliveredDifferentFromOrdered("1", twoUnits, deliveryAllowDecimals = false))
        assertTrue(isDeliveredDifferentFromOrdered("0", twoUnits, deliveryAllowDecimals = false))

        val oneAndHalf = VeggieQuantityScaling.fromDouble(1.5, allowDecimals = true)
        assertTrue(isDeliveredDifferentFromOrdered("1.25", oneAndHalf, deliveryAllowDecimals = true))
        assertTrue(isDeliveredDifferentFromOrdered("2", oneAndHalf, deliveryAllowDecimals = true))
        assertTrue(isDeliveredDifferentFromOrdered("0", oneAndHalf, deliveryAllowDecimals = true))
    }

    @Test
    fun testEmptyInputIsTreatedAsZero() {
        val twoUnits = VeggieQuantityScaling.fromWholeUnits(2)
        assertTrue(isDeliveredDifferentFromOrdered("", twoUnits, deliveryAllowDecimals = false))
        assertTrue(isDeliveredDifferentFromOrdered("   ", twoUnits, deliveryAllowDecimals = true))

        assertFalse(isDeliveredDifferentFromOrdered("", 0L, deliveryAllowDecimals = false))
        assertFalse(isDeliveredDifferentFromOrdered("", 0L, deliveryAllowDecimals = true))
    }

    @Test
    fun testProductPriceMissingOrZeroWhenBothEmptyOrZero() {
        assertTrue(isProductPriceMissingOrZero(null, null))
        assertTrue(isProductPriceMissingOrZero("", ""))
        assertTrue(isProductPriceMissingOrZero("   ", "   "))
        assertTrue(isProductPriceMissingOrZero("0", ""))
        assertTrue(isProductPriceMissingOrZero("", "0,00"))
        assertTrue(isProductPriceMissingOrZero("0,00", "0.00"))
        assertTrue(isProductPriceMissingOrZero("0", "0"))
    }

    @Test
    fun testProductPriceNotMissingWhenEitherFieldIsPositive() {
        assertFalse(isProductPriceMissingOrZero("5,00", ""))
        assertFalse(isProductPriceMissingOrZero("5.00", "0,00"))
        assertFalse(isProductPriceMissingOrZero("", "12,50"))
        assertFalse(isProductPriceMissingOrZero("0,00", "12.50"))
        assertFalse(isProductPriceMissingOrZero("5,00", "10,00"))
    }

    @Test
    fun testShouldHighlightMissingPriceRespectsRoundStatus() {
        assertFalse(shouldHighlightMissingPrice(null, "", ""))
        assertFalse(shouldHighlightMissingPrice(VeggieRoundStatus.OPEN, "", ""))
        assertFalse(shouldHighlightMissingPrice(VeggieRoundStatus.OPEN, "0,00", "0,00"))

        assertTrue(shouldHighlightMissingPrice(VeggieRoundStatus.CLOSED, "", ""))
        assertTrue(shouldHighlightMissingPrice(VeggieRoundStatus.CLOSED, "0", "0,00"))
        assertTrue(shouldHighlightMissingPrice(VeggieRoundStatus.SETTLED, "0,00", ""))

        assertFalse(shouldHighlightMissingPrice(VeggieRoundStatus.CLOSED, "4,50", "0,00"))
        assertFalse(shouldHighlightMissingPrice(VeggieRoundStatus.SETTLED, "", "15,00"))
    }

    @Test
    fun testCompactMatrixMetricsAreStrictlyTighterThanNormalMetrics() {
        val normal = matrixLayoutMetrics(isCompactHeight = false)
        val compact = matrixLayoutMetrics(isCompactHeight = true)

        assertTrue(compact.headerHeight < normal.headerHeight)
        assertTrue(compact.inputHeight < normal.inputHeight)
        assertTrue(compact.rowVerticalPadding < normal.rowVerticalPadding)
        assertTrue(compact.cellVerticalSpacing < normal.cellVerticalSpacing)
        assertTrue(compact.rowDividerHeight < normal.rowDividerHeight)
        assertTrue(compact.productNameMaxLines <= normal.productNameMaxLines)
    }
}
