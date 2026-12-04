package de.joelneumann.lojinha.domain.service

import kotlin.test.Test
import kotlin.test.assertEquals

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
        assertEquals("Limpeza", parsed[0].category)

        assertEquals("Toalha de papel", parsed[1].name)
        assertEquals("Limpeza", parsed[1].category)

        assertEquals("veneno para rato", parsed[2].name)
        assertEquals("Limpeza", parsed[2].category)

        assertEquals("Osso Buco", parsed[3].name)
        assertEquals("Açougue", parsed[3].category)

        assertEquals("Bife", parsed[4].name)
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
}
