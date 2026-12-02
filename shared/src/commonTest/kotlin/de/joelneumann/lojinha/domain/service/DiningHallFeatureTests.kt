package de.joelneumann.lojinha.domain.service

import de.joelneumann.lojinha.domain.model.Product
import de.joelneumann.lojinha.domain.model.ShoppingListItem
import de.joelneumann.lojinha.domain.model.ShoppingListSource
import de.joelneumann.lojinha.domain.model.UnitType
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class DiningHallFeatureTests {

    @Test
    fun testCsvParserParsesStakeholderTwoColumnSectionedFormat() {
        val csv = """
            Lista de Compras Refeitório,
            Quant.,Produtos
            ,
            ,Limpeza
            ,Sabão em pó
            1,Toalha de papel
            2 pac,veneno para rato
            ,
            ,Açougue
            "1pac. com 7,5kg",Osso Buco
            ,Bife
        """.trimIndent()

        val parsed = DiningHallMasterCsvParser.parse(csv)
        assertEquals(5, parsed.size)

        assertEquals("Sabão em pó", parsed[0].name)
        assertEquals("1", parsed[0].defaultQuantity)
        assertEquals("Limpeza", parsed[0].category)

        assertEquals("Toalha de papel", parsed[1].name)
        assertEquals("1", parsed[1].defaultQuantity)
        assertEquals("Limpeza", parsed[1].category)

        assertEquals("veneno para rato", parsed[2].name)
        assertEquals("2 pac", parsed[2].defaultQuantity)
        assertEquals("Limpeza", parsed[2].category)

        assertEquals("Osso Buco", parsed[3].name)
        assertEquals("1pac. com 7,5kg", parsed[3].defaultQuantity)
        assertEquals("Açougue", parsed[3].category)

        assertEquals("Bife", parsed[4].name)
        assertEquals("1", parsed[4].defaultQuantity)
        assertEquals("Açougue", parsed[4].category)
    }

    @Test
    fun testCsvParserParsesAndFormatsCategoryProductFormat() {
        val csv = """
            Category,Product
            Frios,Manteiga
            Bebidas,Suco
        """.trimIndent()

        val parsed = DiningHallMasterCsvParser.parse(csv)
        assertEquals(2, parsed.size)
        assertEquals("Frios", parsed[0].category)
        assertEquals("Manteiga", parsed[0].name)
        assertEquals("Bebidas", parsed[1].category)
        assertEquals("Suco", parsed[1].name)

        val formatted = DiningHallMasterCsvParser.format(parsed, categoryOrder = listOf("Bebidas", "Frios"))
        val reparsed = DiningHallMasterCsvParser.parse(formatted)
        assertEquals(2, reparsed.size)
        assertEquals("Bebidas", reparsed[0].category)
        assertEquals("Suco", reparsed[0].name)
        assertEquals("Frios", reparsed[1].category)
        assertEquals("Manteiga", reparsed[1].name)
    }

    @Test
    fun testPriceEstimatorCalculatesPieceWeightAndCustomTotals() {
        val milk = Product(id = "p1", name = "Milk", basePrice = 550L, unitType = UnitType.PIECE)
        val cheese = Product(id = "p2", name = "Cheese", basePrice = 4000L, unitType = UnitType.WEIGHT)
        val productsById = mapOf("p1" to milk, "p2" to cheese)

        val items = listOf(
            ShoppingListItem(id = "1", productId = "p1", name = "Milk", quantity = "3", source = ShoppingListSource.LOJINHA),
            ShoppingListItem(id = "2", productId = "p2", name = "Cheese", quantity = "1,5 kg", source = ShoppingListSource.DINING_HALL),
            ShoppingListItem(id = "3", productId = null, name = "Detergent", quantity = "2", source = ShoppingListSource.DINING_HALL, estimatedPriceCents = 1200L),
            ShoppingListItem(id = "4", productId = null, name = "Unknown", quantity = "1", source = ShoppingListSource.DINING_HALL, estimatedPriceCents = null)
        )

        assertEquals(1650L, ShoppingListPriceEstimator.estimateItemPriceCents(items[0], milk))
        assertEquals(6000L, ShoppingListPriceEstimator.estimateItemPriceCents(items[1], cheese))
        assertEquals(1200L, ShoppingListPriceEstimator.estimateItemPriceCents(items[2], null))
        assertNull(ShoppingListPriceEstimator.estimateItemPriceCents(items[3], null))

        assertEquals(8850L, ShoppingListPriceEstimator.estimateTotalCents(items, productsById))
    }
}
