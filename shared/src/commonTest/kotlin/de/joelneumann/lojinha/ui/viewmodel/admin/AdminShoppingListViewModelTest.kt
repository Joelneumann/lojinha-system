package de.joelneumann.lojinha.ui.viewmodel.admin

import de.joelneumann.lojinha.domain.model.*
import de.joelneumann.lojinha.domain.repository.AdminNoteRepository
import de.joelneumann.lojinha.domain.repository.DiningHallCategoryRepository
import de.joelneumann.lojinha.domain.repository.ProductRepository
import de.joelneumann.lojinha.domain.repository.ShoppingListRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.*

@OptIn(ExperimentalCoroutinesApi::class)
class AdminShoppingListViewModelTest {

    private val testDispatcher = UnconfinedTestDispatcher()

    @BeforeTest
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @AfterTest
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private class FakeShoppingListRepository : ShoppingListRepository {
        val itemsFlow = MutableStateFlow<List<ShoppingListItem>>(emptyList())
        var failNextWrite = false

        private fun checkFailure() {
            if (failNextWrite) {
                failNextWrite = false
                throw IllegalStateException("Simulated repository failure")
            }
        }

        override fun getItemsFlow(): Flow<List<ShoppingListItem>> = itemsFlow
        override suspend fun getAllItems(): List<ShoppingListItem> = itemsFlow.value

        override suspend fun addOrUpdateItem(item: ShoppingListItem) {
            checkFailure()
            val existing = itemsFlow.value.find {
                (item.id.isNotBlank() && it.id == item.id) ||
                    (it.source == item.source && item.productId != null && it.productId == item.productId)
            }
            itemsFlow.value = if (existing != null) {
                itemsFlow.value.map {
                    if (it.id == existing.id) it.copy(productId = it.productId ?: item.productId, name = item.name, quantity = item.quantity, isConfirmedForCurrentExport = true) else it
                }
            } else {
                itemsFlow.value + item
            }
        }

        override suspend fun updateItem(item: ShoppingListItem) {
            checkFailure()
            itemsFlow.value = itemsFlow.value.map { if (it.id == item.id) item else it }
        }

        override suspend fun confirmItem(id: String) {
            checkFailure()
            itemsFlow.value = itemsFlow.value.map { if (it.id == id) it.copy(isConfirmedForCurrentExport = true) else it }
        }

        override suspend fun unconfirmItem(id: String) {
            checkFailure()
            itemsFlow.value = itemsFlow.value.map { if (it.id == id) it.copy(isConfirmedForCurrentExport = false) else it }
        }

        override suspend fun updateItemsOrder(items: List<ShoppingListItem>) {
            checkFailure()
            itemsFlow.value = items.mapIndexed { idx, item -> item.copy(sortOrder = idx) }
        }

        override suspend fun deleteItem(id: String) {
            checkFailure()
            itemsFlow.value = itemsFlow.value.filter { it.id != id }
        }

        override suspend fun clearItemsBySource(source: ShoppingListSource) {
            checkFailure()
            itemsFlow.value = itemsFlow.value.filter { it.source != source }
        }

        override suspend fun clearAllItems() {
            checkFailure()
            itemsFlow.value = emptyList()
        }

        override suspend fun commitExportBaseline() {
            itemsFlow.value = itemsFlow.value.map {
                it.copy(lastExportedName = it.name, lastExportedQuantity = it.quantity, isConfirmedForCurrentExport = false)
            }
        }
    }

    private class FakeProductRepository(products: List<Product> = emptyList()) : ProductRepository {
        val productsFlow = MutableStateFlow(products)
        override fun getProductsFlow(): Flow<List<Product>> = productsFlow
        override suspend fun getAllProducts(): List<Product> = productsFlow.value
        override suspend fun getProductById(id: String): Product? = productsFlow.value.find { it.id == id }
        override suspend fun getProductByBarcode(barcode: String): Product? = null
        override suspend fun saveProduct(product: Product) {}
        override suspend fun deactivateProduct(id: String) {}
        override suspend fun hardDeleteProduct(id: String) {}
        override suspend fun updateStock(productId: String, delta: Long) {}
        override suspend fun getProductHistory(productId: String, page: Int, pageSize: Int) = PagedResult<ProductHistoryEntry>(emptyList(), 0, page, pageSize, 0)
        override suspend fun recordStockAdjustment(adjustment: ProductStockAdjustment) {}
    }

    private class FakeAdminNoteRepository(notes: List<AdminNote> = emptyList()) : AdminNoteRepository {
        val notesFlow = MutableStateFlow(notes)
        val deletedIds = mutableListOf<String>()
        var failNextDelete = false
        override fun getNotesFlow(): Flow<List<AdminNote>> = notesFlow
        override suspend fun getAllNotes(): List<AdminNote> = notesFlow.value
        override suspend fun addNote(note: AdminNote) {}
        override suspend fun deleteNote(id: String) {
            if (failNextDelete) {
                failNextDelete = false
                throw IllegalStateException("Simulated note deletion failure")
            }
            deletedIds.add(id)
            notesFlow.value = notesFlow.value.filter { it.id != id }
        }
        override suspend fun deleteAllNotes() {}
    }

    @Test
    fun testRequestAddFromStockZeroNoteAndDeleteNote() = runTest {
        val clubMate = Product(id = "p-1", name = "Club Mate", basePrice = 500L, unitType = UnitType.PIECE, stockQuantity = 0L)
        val note = AdminNote(id = "n-1", message = "SYSNOTE|STOCK_ZERO|Club Mate|Alice", userId = "SYSTEM", userNameSnapshot = "System")
        val shoppingRepo = FakeShoppingListRepository()
        val productRepo = FakeProductRepository(listOf(clubMate))
        val noteRepo = FakeAdminNoteRepository(listOf(note))

        val vm = AdminShoppingListViewModel(shoppingRepo, productRepo, noteRepo)
        vm.requestAddFromStockZeroNote("Club Mate", "n-1")

        val modal = vm.pendingModalRequest.value
        assertNotNull(modal)
        assertEquals("p-1", modal.product?.id)
        assertEquals("n-1", modal.sourceNoteId)
        assertNull(modal.existingItem)

        val added = vm.confirmModalAdd(
            name = modal.customName,
            rawQuantityInput = "12",
            product = modal.product,
            sourceNoteId = modal.sourceNoteId,
            existingItem = modal.existingItem,
            removeNote = true
        )
        assertTrue(added)
        assertNull(vm.pendingModalRequest.value)
        assertTrue(noteRepo.deletedIds.contains("n-1"))
        assertEquals(1, vm.items.value.size)
        assertEquals("Club Mate", vm.items.value[0].name)
    }

    @Test
    fun testOverwriteNoticeWhenProductAlreadyExists() = runTest {
        val bananas = Product(id = "p-2", name = "Bananas", basePrice = 300L, unitType = UnitType.WEIGHT, stockQuantity = 1000L)
        val shoppingRepo = FakeShoppingListRepository()
        val productRepo = FakeProductRepository(listOf(bananas))
        val vm = AdminShoppingListViewModel(shoppingRepo, productRepo)

        vm.requestAddProduct(bananas)
        vm.confirmModalAdd("Bananas", "2,5", bananas, null, null, removeNote = false)

        // Request adding Bananas again -> existingItem should be populated with normalized numeric quantity
        vm.requestAddProduct(bananas)
        val secondModal = vm.pendingModalRequest.value
        assertNotNull(secondModal)
        assertNotNull(secondModal.existingItem)
        assertEquals("2,5", secondModal.existingItem?.quantity)
    }

    @Test
    fun testRankedSearchAndCustomForceAndQuantityFilter() = runTest {
        val iceTea = Product(id = "p-1", name = "Mate Ice Tea", basePrice = 400L, unitType = UnitType.PIECE, stockQuantity = 5L)
        val clubMate = Product(id = "p-2", name = "Club Mate", basePrice = 500L, unitType = UnitType.PIECE, stockQuantity = 5L)
        val mate = Product(id = "p-3", name = "Mate", basePrice = 300L, unitType = UnitType.WEIGHT, stockQuantity = 1000L)

        val vm = AdminShoppingListViewModel(
            FakeShoppingListRepository(),
            FakeProductRepository(listOf(clubMate, iceTea, mate))
        )

        // Exact match "Mate" -> Tier 0, "Mate Ice Tea" starts with -> Tier 1, "Club Mate" word starts -> Tier 2
        val ranked = vm.getMatchingProducts("Mate")
        assertEquals(listOf("Mate", "Mate Ice Tea", "Club Mate"), ranked.map { it.name })

        // Force custom item even when "Mate" exists in catalog (Search -> Enter workflow)
        vm.requestAddCustomItem("Mate", forceCustom = true)
        val customModal = vm.pendingModalRequest.value
        assertNotNull(customModal)
        assertNull(customModal.product)
        assertEquals("Mate", customModal.customName)

        // Quantity character filtering allows arbitrary text regardless of unit type
        assertTrue(AdminShoppingListViewModel.isAllowedQuantityText("123", UnitType.PIECE))
        assertTrue(AdminShoppingListViewModel.isAllowedQuantityText("12.5", UnitType.PIECE))
        assertTrue(AdminShoppingListViewModel.isAllowedQuantityText("2 boxes", UnitType.PIECE))

        assertTrue(AdminShoppingListViewModel.isAllowedQuantityText("2,5", UnitType.WEIGHT))
        assertTrue(AdminShoppingListViewModel.isAllowedQuantityText("2.5", UnitType.WEIGHT))
        assertTrue(AdminShoppingListViewModel.isAllowedQuantityText("500g + 2kg", UnitType.WEIGHT))

        assertTrue(AdminShoppingListViewModel.isAllowedQuantityText("2 packs", null))
    }

    @Test
    fun testMoveItemAndConfirmItemPreservesStatusProperly() = runTest {
        val shoppingRepo = FakeShoppingListRepository()
        shoppingRepo.itemsFlow.value = listOf(
            ShoppingListItem(id = "1", name = "A", quantity = "1", sortOrder = 0, lastExportedName = "A", lastExportedQuantity = "1", isConfirmedForCurrentExport = false),
            ShoppingListItem(id = "2", name = "B", quantity = "2", sortOrder = 1, lastExportedName = "B", lastExportedQuantity = "2", isConfirmedForCurrentExport = false)
        )
        val vm = AdminShoppingListViewModel(shoppingRepo, FakeProductRepository())

        assertTrue(vm.items.value.all { it.isPendingReview })

        vm.moveItem(0, 1)
        vm.persistCurrentOrder()

        assertEquals("B", vm.items.value[0].name)
        assertEquals("A", vm.items.value[1].name)
        assertTrue(vm.items.value.all { it.isPendingReview })

        vm.confirmItem("1")
        assertFalse(vm.items.value.first { it.id == "1" }.isPendingReview)
        assertTrue(vm.items.value.first { it.id == "2" }.isPendingReview)

        // Focus-loss without text changes must NOT mark item edited
        val milkWithLegacy = Product(id = "p-milk", name = "Milk", basePrice = 100L, unitType = UnitType.PIECE)
        val repo2 = FakeShoppingListRepository()
        repo2.itemsFlow.value = listOf(
            ShoppingListItem(id = "m1", productId = "p-milk", name = "Milk", quantity = "10 Stk.", sortOrder = 0, lastExportedName = "Milk", lastExportedQuantity = "10 Stk.", isConfirmedForCurrentExport = false)
        )
        val vm2 = AdminShoppingListViewModel(repo2, FakeProductRepository(listOf(milkWithLegacy)))
        vm2.updateItemInPlace("m1", "Milk", "10 Stk.", confirm = false)
        assertTrue(vm2.items.value.first().isPendingReview, "Unchanged quantity on blur must remain unadjusted")
    }

    @Test
    fun testUnconfirmWorkflowForConfirmedEditedAndNewItems() = runTest {
        val shoppingRepo = FakeShoppingListRepository()
        shoppingRepo.itemsFlow.value = listOf(
            ShoppingListItem(
                id = "c1",
                name = "Confirmed Item",
                quantity = "5",
                sortOrder = 0,
                lastExportedName = "Confirmed Item",
                lastExportedQuantity = "5",
                isConfirmedForCurrentExport = true
            ),
            ShoppingListItem(
                id = "e1",
                name = "Edited Item",
                quantity = "8",
                sortOrder = 1,
                lastExportedName = "Edited Item",
                lastExportedQuantity = "4",
                isConfirmedForCurrentExport = true
            ),
            ShoppingListItem(
                id = "n1",
                name = "New Item",
                quantity = "3",
                sortOrder = 2,
                lastExportedName = null,
                lastExportedQuantity = null,
                isConfirmedForCurrentExport = true
            )
        )
        val vm = AdminShoppingListViewModel(shoppingRepo, FakeProductRepository())

        // 1. Unconfirm Confirmed -> moves to Unadjusted (isPendingReview == true)
        vm.unconfirmItem("c1")
        val c1AfterUnconfirm = vm.items.value.first { it.id == "c1" }
        assertTrue(c1AfterUnconfirm.isPendingReview)
        assertFalse(c1AfterUnconfirm.isConfirmedForCurrentExport)

        // 2. Unconfirm Edited -> keeps edited text while moving to Unadjusted; re-confirming restores Edited
        vm.unconfirmItem("e1")
        val e1AfterUnconfirm = vm.items.value.first { it.id == "e1" }
        assertEquals("8", e1AfterUnconfirm.quantity)
        assertTrue(e1AfterUnconfirm.isPendingReview)
        assertTrue(e1AfterUnconfirm.isContentChanged)

        vm.confirmItem("e1")
        val e1AfterReconfirm = vm.items.value.first { it.id == "e1" }
        assertTrue(e1AfterReconfirm.isReviewedForExport)
        assertTrue(e1AfterReconfirm.isContentChanged)

        // 3. Attempting to unconfirm New item is a no-op
        vm.unconfirmItem("n1")
        val n1After = vm.items.value.first { it.id == "n1" }
        assertTrue(n1After.isNewlyAdded)
        assertFalse(n1After.isPendingReview)
    }

    @Test
    fun testArbitraryQuantityAcceptedAcrossAllProductTypes() = runTest {
        for (unitType in listOf(UnitType.PIECE, UnitType.WEIGHT, null)) {
            assertEquals("25", AdminShoppingListViewModel.normalizeInlineQuantity("25", unitType))
            assertEquals("25.5", AdminShoppingListViewModel.normalizeInlineQuantity(" 25.5 ", unitType))
            assertEquals("2 boxes", AdminShoppingListViewModel.normalizeInlineQuantity("2 boxes", unitType))
            assertEquals("500g", AdminShoppingListViewModel.normalizeInlineQuantity("500g", unitType))
            assertEquals("0", AdminShoppingListViewModel.normalizeInlineQuantity("0", unitType))
            assertEquals("1 pac. com 7,5kg", AdminShoppingListViewModel.normalizeInlineQuantity("  1 pac. com 7,5kg  ", unitType))
            assertNull(AdminShoppingListViewModel.normalizeInlineQuantity("", unitType))
            assertNull(AdminShoppingListViewModel.normalizeInlineQuantity("   ", unitType))
        }

        val pieceProduct = Product(id = "p-piece", name = "Soda", basePrice = 200L, unitType = UnitType.PIECE, stockQuantity = 5L)
        val weightProduct = Product(id = "p-weight", name = "Apples", basePrice = 300L, unitType = UnitType.WEIGHT, stockQuantity = 1000L)
        val repo = FakeShoppingListRepository()
        val vm = AdminShoppingListViewModel(repo, FakeProductRepository(listOf(pieceProduct, weightProduct)))

        assertTrue(vm.confirmModalAdd("Soda", "2 crates (24x)", pieceProduct, null, null, removeNote = false))
        assertTrue(vm.confirmModalAdd("Apples", "500g + 2kg", weightProduct, null, null, removeNote = false))

        assertEquals("2 crates (24x)", vm.items.value.first { it.productId == "p-piece" }.quantity)
        assertEquals("500g + 2kg", vm.items.value.first { it.productId == "p-weight" }.quantity)

        val sodaId = vm.items.value.first { it.productId == "p-piece" }.id
        vm.updateItemInPlace(sodaId, "Soda", "3 packs", confirm = true)
        assertEquals("3 packs", vm.items.value.first { it.id == sodaId }.quantity)
    }

    @Test
    fun testForceCustomDoesNotMatchOrCorruptCatalogItem() = runTest {
        val clubMate = Product(id = "p-1", name = "Club Mate", basePrice = 500L, unitType = UnitType.PIECE, stockQuantity = 5L)
        val repo = FakeShoppingListRepository()
        val vm = AdminShoppingListViewModel(repo, FakeProductRepository(listOf(clubMate)))

        vm.requestAddProduct(clubMate)
        vm.confirmModalAdd("Club Mate", "10", clubMate, null, null, removeNote = false)

        vm.requestAddCustomItem("Club Mate", forceCustom = true)
        val customModal = vm.pendingModalRequest.value
        assertNotNull(customModal)
        assertNull(customModal.product)
        assertNull(customModal.existingItem, "Custom item prompt must not overwrite catalog-linked row")

        vm.confirmModalAdd("Club Mate", "2 packs", null, null, customModal.existingItem, removeNote = false)
        assertEquals(2, vm.items.value.size)
        assertEquals("10", vm.items.value.first { it.productId == "p-1" }.quantity)
        assertEquals("2 packs", vm.items.value.first { it.productId == null }.quantity)
    }

    @Test
    fun testOptimisticMutationRollsBackOnFailure() = runTest {
        val repo = FakeShoppingListRepository()
        repo.itemsFlow.value = listOf(
            ShoppingListItem(id = "i1", name = "Milk", quantity = "5", sortOrder = 0, lastExportedName = "Milk", lastExportedQuantity = "5")
        )
        val vm = AdminShoppingListViewModel(repo, FakeProductRepository())

        repo.failNextWrite = true
        vm.deleteItem("i1")
        assertEquals(1, vm.items.value.size, "Failed delete must roll back optimistic removal")
        assertNotNull(vm.errorMessage.value)
        vm.clearError()

        repo.failNextWrite = true
        vm.updateItemInPlace("i1", "Milk", "12", confirm = true)
        assertEquals("5", vm.items.value.first().quantity, "Failed update must roll back optimistic edit")
        assertTrue(vm.items.value.first().isPendingReview)
        vm.clearError()

        repo.failNextWrite = true
        vm.clearAllItems()
        assertEquals(1, vm.items.value.size, "Failed clearAll must roll back optimistic clear")
    }

    @Test
    fun testNoteDeletionFailureAfterItemAddKeepsAddedItem() = runTest {
        val clubMate = Product(id = "p-1", name = "Club Mate", basePrice = 500L, unitType = UnitType.PIECE, stockQuantity = 0L)
        val note = AdminNote(id = "n-1", message = "SYSNOTE|STOCK_ZERO|Club Mate|Alice", userId = "SYSTEM", userNameSnapshot = "System")
        val shoppingRepo = FakeShoppingListRepository()
        val productRepo = FakeProductRepository(listOf(clubMate))
        val noteRepo = FakeAdminNoteRepository(listOf(note)).apply { failNextDelete = true }

        val vm = AdminShoppingListViewModel(shoppingRepo, productRepo, noteRepo)
        vm.confirmModalAdd("Club Mate", "6", clubMate, sourceNoteId = "n-1", existingItem = null, removeNote = true)

        assertEquals(1, vm.items.value.size)
        assertNotNull(vm.statusMessage.value)
        assertEquals("Simulated note deletion failure", vm.errorMessage.value)
    }

    @Test
    fun testCancellationExceptionIsRethrownAndNotSurfacedAsError() = runTest {
        val cancellingRepo = object : ShoppingListRepository {
            private val flow = MutableStateFlow(
                listOf(ShoppingListItem(id = "i1", name = "Milk", quantity = "1", sortOrder = 0))
            )
            override fun getItemsFlow(): Flow<List<ShoppingListItem>> = flow
            override suspend fun getAllItems(): List<ShoppingListItem> = flow.value
            override suspend fun addOrUpdateItem(item: ShoppingListItem) = throw kotlinx.coroutines.CancellationException("cancelled")
            override suspend fun updateItem(item: ShoppingListItem) = throw kotlinx.coroutines.CancellationException("cancelled")
            override suspend fun confirmItem(id: String) = throw kotlinx.coroutines.CancellationException("cancelled")
            override suspend fun unconfirmItem(id: String) = throw kotlinx.coroutines.CancellationException("cancelled")
            override suspend fun updateItemsOrder(items: List<ShoppingListItem>) = throw kotlinx.coroutines.CancellationException("cancelled")
            override suspend fun deleteItem(id: String) = throw kotlinx.coroutines.CancellationException("cancelled")
            override suspend fun clearItemsBySource(source: ShoppingListSource) = throw kotlinx.coroutines.CancellationException("cancelled")
            override suspend fun clearAllItems() = throw kotlinx.coroutines.CancellationException("cancelled")
            override suspend fun commitExportBaseline() {}
        }

        val vm = AdminShoppingListViewModel(cancellingRepo, FakeProductRepository())
        vm.deleteItem("i1")
        vm.confirmItem("i1")
        vm.persistCurrentOrder()

        assertNull(vm.errorMessage.value, "CancellationException must not set errorMessage")
    }

    private class FakeDiningHallCategoryRepository(
        categories: List<DiningHallCategory> = emptyList()
    ) : DiningHallCategoryRepository {
        val categoriesFlow = MutableStateFlow(categories)
        override fun getCategoriesFlow(): Flow<List<DiningHallCategory>> = categoriesFlow
        override suspend fun getAllCategories(): List<DiningHallCategory> = categoriesFlow.value
        override suspend fun addCategory(category: DiningHallCategory) {}
        override suspend fun renameCategory(id: String, newName: String) {}
        override suspend fun updateCategoriesOrder(categories: List<DiningHallCategory>) {}
        override suspend fun deleteCategory(id: String) {}
    }

    @Test
    fun testSortDiningHallItemsByCategoryPlacesLojinhaFirstAndRespectsConfiguredOrder() = runTest {
        val shoppingRepo = FakeShoppingListRepository()
        shoppingRepo.itemsFlow.value = listOf(
            ShoppingListItem(id = "d-uncat", name = "Zucchini", quantity = "2", source = ShoppingListSource.DINING_HALL, category = null, sortOrder = 0, lastExportedName = "Zucchini", lastExportedQuantity = "2", isConfirmedForCurrentExport = false),
            ShoppingListItem(id = "l-1", name = "Club Mate", quantity = "10", source = ShoppingListSource.LOJINHA, category = null, sortOrder = 1),
            ShoppingListItem(id = "d-extra-b", name = "Soap", quantity = "1", source = ShoppingListSource.DINING_HALL, category = "Zebra Extras", sortOrder = 2),
            ShoppingListItem(id = "d-cat2-b", name = "Água", quantity = "3", source = ShoppingListSource.DINING_HALL, category = "Bebidas", sortOrder = 3),
            ShoppingListItem(id = "l-2", name = "Almonds", quantity = "500g", source = ShoppingListSource.LOJINHA, category = null, sortOrder = 4),
            ShoppingListItem(id = "d-cat1", name = "Sabão", quantity = "2", source = ShoppingListSource.DINING_HALL, category = "Limpeza", sortOrder = 5),
            ShoppingListItem(id = "d-cat2-a", name = "Abacaxi Suco", quantity = "1", source = ShoppingListSource.DINING_HALL, category = "bebidas", sortOrder = 6),
            ShoppingListItem(id = "d-extra-a", name = "Broom", quantity = "1", source = ShoppingListSource.DINING_HALL, category = "Alpha Extras", sortOrder = 7)
        )
        // Configured order: Limpeza (0), Bebidas (1) — even though Bebidas is alphabetically earlier
        val categoryRepo = FakeDiningHallCategoryRepository(
            listOf(
                DiningHallCategory(id = "c1", name = "Limpeza", sortOrder = 0),
                DiningHallCategory(id = "c2", name = "Bebidas", sortOrder = 1)
            )
        )

        val vm = AdminShoppingListViewModel(shoppingRepo, FakeProductRepository(), diningHallCategoryRepository = categoryRepo)
        vm.sortDiningHallItemsByCategory()

        // Lojinha items stay first in original relative order (Club Mate, Almonds),
        // followed by Limpeza (Sabão), Bebidas (Abacaxi Suco, Água), extra categories (Alpha Extras, Zebra Extras), Uncategorized (Zucchini)
        assertEquals(
            listOf("l-1", "l-2", "d-cat1", "d-cat2-a", "d-cat2-b", "d-extra-a", "d-extra-b", "d-uncat"),
            vm.items.value.map { it.id }
        )
        assertEquals((0..7).toList(), vm.items.value.map { it.sortOrder })
        assertEquals(
            listOf("l-1", "l-2", "d-cat1", "d-cat2-a", "d-cat2-b", "d-extra-a", "d-extra-b", "d-uncat"),
            shoppingRepo.itemsFlow.value.map { it.id }
        )
        // Must not show a status toast and must preserve review status on unadjusted items
        assertNull(vm.statusMessage.value)
        assertTrue(vm.items.value.first { it.id == "d-uncat" }.isPendingReview)
    }

    @Test
    fun testSortDiningHallItemsByCategoryRollsBackOnFailureAndHandlesNoDiningHallItems() = runTest {
        val shoppingRepo = FakeShoppingListRepository()
        shoppingRepo.itemsFlow.value = listOf(
            ShoppingListItem(id = "l-1", name = "Club Mate", quantity = "10", source = ShoppingListSource.LOJINHA, sortOrder = 0)
        )
        val vm = AdminShoppingListViewModel(shoppingRepo, FakeProductRepository())
        // No Dining Hall items -> no-op
        vm.sortDiningHallItemsByCategory()
        assertEquals(listOf("l-1"), vm.items.value.map { it.id })

        // Add Dining Hall items and fail write -> must roll back
        shoppingRepo.itemsFlow.value = listOf(
            ShoppingListItem(id = "d-1", name = "Zucchini", quantity = "2", source = ShoppingListSource.DINING_HALL, category = null, sortOrder = 0),
            ShoppingListItem(id = "d-2", name = "Apple", quantity = "1", source = ShoppingListSource.DINING_HALL, category = "Fruit", sortOrder = 1)
        )
        shoppingRepo.failNextWrite = true
        vm.sortDiningHallItemsByCategory()
        assertEquals(listOf("d-1", "d-2"), vm.items.value.map { it.id })
        assertNotNull(vm.errorMessage.value)
    }
}
