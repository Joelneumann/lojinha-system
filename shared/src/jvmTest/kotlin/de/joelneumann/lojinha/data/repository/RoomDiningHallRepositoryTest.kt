package de.joelneumann.lojinha.data.repository

import androidx.room.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import de.joelneumann.lojinha.data.database.AppDatabase
import de.joelneumann.lojinha.data.database.AppDatabase_Impl
import de.joelneumann.lojinha.domain.model.DiningHallMasterItem
import de.joelneumann.lojinha.domain.model.ShoppingListItem
import de.joelneumann.lojinha.domain.model.ShoppingListSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import java.io.File
import java.nio.file.Files
import kotlin.test.*

class RoomDiningHallRepositoryTest {

    private lateinit var tempDir: File
    private lateinit var db: AppDatabase
    private lateinit var shoppingRepo: RoomShoppingListRepositoryImpl
    private lateinit var masterRepo: RoomDiningHallMasterRepositoryImpl

    @BeforeTest
    fun setup() {
        tempDir = Files.createTempDirectory("dining_hall_repo_test").toFile()
        val dbFile = File(tempDir, "test_dining_hall.db")
        val builder = Room.databaseBuilder<AppDatabase>(
            name = dbFile.absolutePath,
            factory = { AppDatabase_Impl() }
        )
        builder.setDriver(BundledSQLiteDriver())
        builder.setQueryCoroutineContext(Dispatchers.IO)
        db = builder.build()

        shoppingRepo = RoomShoppingListRepositoryImpl(db.shoppingListItemDao())
        masterRepo = RoomDiningHallMasterRepositoryImpl(db.diningHallMasterItemDao())
    }

    @AfterTest
    fun tearDown() {
        db.close()
        tempDir.deleteRecursively()
    }

    @Test
    fun testLojinhaAndDiningHallItemsWithSameProductStaySeparateAndClearBySource() = runTest {
        shoppingRepo.addOrUpdateItem(
            ShoppingListItem(
                productId = "prod-milk",
                name = "Milk",
                quantity = "2",
                source = ShoppingListSource.LOJINHA
            )
        )
        shoppingRepo.addOrUpdateItem(
            ShoppingListItem(
                productId = "prod-milk",
                name = "Milk",
                quantity = "10",
                source = ShoppingListSource.DINING_HALL,
                category = "Frios"
            )
        )

        val all = shoppingRepo.getAllItems()
        assertEquals(2, all.size, "Same product from Lojinha and Dining Hall must stay separate")
        val lojinha = all.first { it.source == ShoppingListSource.LOJINHA }
        val diningHall = all.first { it.source == ShoppingListSource.DINING_HALL }
        assertEquals("2", lojinha.quantity)
        assertEquals("10", diningHall.quantity)
        assertEquals("Frios", diningHall.category)

        shoppingRepo.clearItemsBySource(ShoppingListSource.DINING_HALL)
        val remaining = shoppingRepo.getAllItems()
        assertEquals(1, remaining.size)
        assertEquals(ShoppingListSource.LOJINHA, remaining.first().source)
    }

    @Test
    fun testMasterListCrudAndOrdering() = runTest {
        masterRepo.addOrUpdateItem(
            DiningHallMasterItem(
                name = "Sabão em pó",
                defaultQuantity = "2",
                category = "Limpeza",
                estimatedPriceCents = 1500L
            )
        )
        masterRepo.addOrUpdateItem(
            DiningHallMasterItem(
                productId = "prod-rice",
                name = "Arroz",
                defaultQuantity = "4",
                category = "Fardos"
            )
        )

        val items = masterRepo.getAllItems()
        assertEquals(2, items.size)
        assertEquals("Limpeza", items[0].category)
        assertEquals(1500L, items[0].estimatedPriceCents)
        assertEquals("prod-rice", items[1].productId)

        masterRepo.deleteItem(items[0].id)
        assertEquals(1, masterRepo.getAllItems().size)
    }
}
