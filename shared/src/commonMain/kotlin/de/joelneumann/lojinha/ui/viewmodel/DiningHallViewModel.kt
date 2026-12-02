package de.joelneumann.lojinha.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import de.joelneumann.lojinha.domain.model.DiningHallCategory
import de.joelneumann.lojinha.domain.model.DiningHallCsvImportResponse
import de.joelneumann.lojinha.domain.model.DiningHallMasterItem
import de.joelneumann.lojinha.domain.model.DiningHallMasterSelection
import de.joelneumann.lojinha.domain.model.DiningHallStateResponse
import de.joelneumann.lojinha.domain.model.Product
import de.joelneumann.lojinha.domain.model.ShoppingListItem
import de.joelneumann.lojinha.domain.model.ShoppingListSource
import de.joelneumann.lojinha.ui.i18n.I18n
import de.joelneumann.lojinha.ui.utils.containsIgnoreAccents
import de.joelneumann.lojinha.ui.utils.currentTimeMillis
import de.joelneumann.lojinha.ui.utils.filterAndRankProducts
import de.joelneumann.lojinha.ui.utils.generateUuid
import de.joelneumann.lojinha.ui.utils.sortedByAccentInsensitive
import de.joelneumann.lojinha.ui.viewmodel.admin.AdminShoppingListViewModel
import de.joelneumann.lojinha.ui.viewmodel.admin.ShoppingListModalRequest
import de.joelneumann.lojinha.util.AppLogger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

enum class DiningHallPortalTab {
    SHOPPING_LIST,
    MASTER_LIST
}

data class DiningHallQuantityRequest(
    val modalRequest: ShoppingListModalRequest,
    val category: String? = null,
    val estimatedPriceCents: Long? = null
)

class DiningHallViewModel(
    private val onFetchState: suspend () -> DiningHallStateResponse,
    private val onAddOrUpdateShoppingItem: suspend (ShoppingListItem) -> Unit,
    private val onUpdateShoppingItem: suspend (ShoppingListItem) -> Unit,
    private val onReorderShoppingItems: suspend (List<ShoppingListItem>) -> Unit,
    private val onDeleteShoppingItem: suspend (String) -> Unit,
    private val onClearShoppingList: suspend () -> Unit,
    private val onAddOrUpdateMasterItem: suspend (DiningHallMasterItem) -> Unit,
    private val onUpdateMasterItem: suspend (DiningHallMasterItem) -> Unit,
    private val onReorderMasterItems: suspend (List<DiningHallMasterItem>) -> Unit,
    private val onDeleteMasterItem: suspend (String) -> Unit,
    private val onAddFromMaster: suspend (List<DiningHallMasterSelection>) -> Unit,
    private val onImportMasterCsv: suspend (String) -> DiningHallCsvImportResponse,
    private val onAddCategory: suspend (DiningHallCategory) -> Unit = {},
    private val onRenameCategory: suspend (DiningHallCategory) -> Unit = {},
    private val onReorderCategories: suspend (List<DiningHallCategory>) -> Unit = {},
    private val onDeleteCategory: suspend (String) -> Unit = {}
) : ViewModel() {

    private val _activeTab = MutableStateFlow(DiningHallPortalTab.SHOPPING_LIST)
    val activeTab: StateFlow<DiningHallPortalTab> = _activeTab.asStateFlow()

    private val _shoppingItems = MutableStateFlow<List<ShoppingListItem>>(emptyList())
    val shoppingItems: StateFlow<List<ShoppingListItem>> = _shoppingItems.asStateFlow()

    private val _masterItems = MutableStateFlow<List<DiningHallMasterItem>>(emptyList())
    val masterItems: StateFlow<List<DiningHallMasterItem>> = _masterItems.asStateFlow()

    private val _categories = MutableStateFlow<List<DiningHallCategory>>(emptyList())
    val categories: StateFlow<List<DiningHallCategory>> = _categories.asStateFlow()

    private val _products = MutableStateFlow<List<Product>>(emptyList())
    val products: StateFlow<List<Product>> = _products.asStateFlow()

    private val _productsById = MutableStateFlow<Map<String, Product>>(emptyMap())
    val productsById: StateFlow<Map<String, Product>> = _productsById.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _selectedCategoryFilter = MutableStateFlow<String?>(null)
    val selectedCategoryFilter: StateFlow<String?> = _selectedCategoryFilter.asStateFlow()

    private val _selectedMasterIds = MutableStateFlow<Set<String>>(emptySet())
    val selectedMasterIds: StateFlow<Set<String>> = _selectedMasterIds.asStateFlow()

    private val _selectedShoppingIds = MutableStateFlow<Set<String>>(emptySet())
    val selectedShoppingIds: StateFlow<Set<String>> = _selectedShoppingIds.asStateFlow()

    private val _pendingQuantityRequest = MutableStateFlow<DiningHallQuantityRequest?>(null)
    val pendingQuantityRequest: StateFlow<DiningHallQuantityRequest?> = _pendingQuantityRequest.asStateFlow()

    private val _isLoading = MutableStateFlow(true)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()

    init {
        refresh()
    }

    fun refresh() {
        viewModelScope.launch {
            _isLoading.value = true
            try {
                val state = onFetchState()
                _shoppingItems.value = state.shoppingItems.sortedWith(compareBy<ShoppingListItem> { it.sortOrder }.thenBy { it.createdAt })
                _masterItems.value = state.masterItems.sortedWith(compareBy<DiningHallMasterItem> { it.sortOrder }.thenBy { it.createdAt })
                _categories.value = state.categories.sortedWith(compareBy<DiningHallCategory> { it.sortOrder }.thenBy { it.createdAt })
                _productsById.value = state.products.associateBy { it.id }
                _products.value = state.products.filter { it.isActive }.sortedByAccentInsensitive { it.name }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                AppLogger.error(TAG, "Failed to load Dining Hall state: ${e.message}", e)
                _errorMessage.value = e.message
            } finally {
                _isLoading.value = false
            }
        }
    }

    fun setActiveTab(tab: DiningHallPortalTab) {
        _activeTab.value = tab
    }

    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun setCategoryFilter(category: String?) {
        _selectedCategoryFilter.value = category
    }

    fun requestAddToShoppingList(
        name: String,
        product: Product?,
        category: String? = null,
        estimatedPriceCents: Long? = null
    ) {
        val cleanName = name.trim()
        if (cleanName.isBlank()) return
        val existing = if (product != null) {
            _shoppingItems.value.find { it.productId == product.id }
                ?: _shoppingItems.value.find { it.name.equals(product.name, ignoreCase = true) }
        } else {
            _shoppingItems.value.find { it.productId == null && it.name.equals(cleanName, ignoreCase = true) }
        }
        _pendingQuantityRequest.value = DiningHallQuantityRequest(
            modalRequest = ShoppingListModalRequest(
                product = product,
                customName = product?.name ?: cleanName,
                sourceNoteId = null,
                existingItem = existing
            ),
            category = category?.trim()?.ifBlank { null },
            estimatedPriceCents = estimatedPriceCents
        )
    }

    fun dismissQuantityRequest() {
        _pendingQuantityRequest.value = null
    }

    fun confirmQuantityRequest(
        name: String,
        rawQuantity: String,
        categoryOverride: String? = null,
        useCategoryOverride: Boolean = false
    ): Boolean {
        val req = _pendingQuantityRequest.value ?: return false
        val effectiveCategory = if (useCategoryOverride) categoryOverride else req.category
        val ok = addShoppingItem(
            name = name,
            rawQuantity = rawQuantity,
            product = req.modalRequest.product,
            category = effectiveCategory,
            estimatedPriceCents = req.estimatedPriceCents
        )
        if (ok) {
            _pendingQuantityRequest.value = null
        }
        return ok
    }

    fun countItemsUsingCategory(categoryName: String): Int {
        val clean = categoryName.trim()
        if (clean.isBlank()) return 0
        val masterCount = _masterItems.value.count { it.category?.trim().equals(clean, ignoreCase = true) }
        val shoppingCount = _shoppingItems.value.count { it.category?.trim().equals(clean, ignoreCase = true) }
        return masterCount + shoppingCount
    }

    fun getMatchingProducts(query: String): List<Product> {
        return _products.value.filterAndRankProducts(query).take(8)
    }

    fun getMatchingMasterItems(query: String): List<DiningHallMasterItem> {
        val trimmed = query.trim()
        if (trimmed.isBlank()) return emptyList()
        return _masterItems.value
            .filter { it.name.containsIgnoreAccents(trimmed) }
            .sortedWith(
                compareByDescending<DiningHallMasterItem> { it.name.startsWith(trimmed, ignoreCase = true) }
                    .thenBy { it.name.lowercase() }
            )
            .take(8)
    }

    fun addShoppingItem(
        name: String,
        rawQuantity: String,
        product: Product?,
        category: String? = null,
        estimatedPriceCents: Long? = null
    ): Boolean {
        val cleanName = name.trim()
        if (cleanName.isBlank()) return false
        val formattedQty = AdminShoppingListViewModel.formatQuantityInput(rawQuantity, product) ?: return false
        val cleanCategory = category?.trim()?.ifBlank { null }

        val existing = if (product != null) {
            _shoppingItems.value.find { it.productId == product.id }
                ?: _shoppingItems.value.find { it.name.equals(product.name, ignoreCase = true) }
        } else {
            _shoppingItems.value.find { it.productId == null && it.name.equals(cleanName, ignoreCase = true) }
        }

        val itemToSave = if (existing != null) {
            existing.copy(
                productId = existing.productId ?: product?.id,
                name = cleanName,
                quantity = formattedQty,
                source = ShoppingListSource.DINING_HALL,
                category = cleanCategory ?: existing.category,
                estimatedPriceCents = estimatedPriceCents ?: existing.estimatedPriceCents,
                isConfirmedForCurrentExport = true
            )
        } else {
            val nextOrder = (_shoppingItems.value.maxOfOrNull { it.sortOrder } ?: -1) + 1
            ShoppingListItem(
                id = generateUuid(),
                productId = product?.id,
                name = cleanName,
                quantity = formattedQty,
                source = ShoppingListSource.DINING_HALL,
                category = cleanCategory,
                estimatedPriceCents = estimatedPriceCents,
                sortOrder = nextOrder,
                createdAt = currentTimeMillis(),
                isConfirmedForCurrentExport = true
            )
        }

        val previous = _shoppingItems.value
        _shoppingItems.value = if (existing != null) {
            previous.map { if (it.id == existing.id) itemToSave else it }
        } else {
            previous + itemToSave
        }
        _searchQuery.value = ""

        viewModelScope.launch {
            try {
                onAddOrUpdateShoppingItem(itemToSave)
                refreshQuietly()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                AppLogger.error(TAG, "Failed to add shopping item: ${e.message}", e)
                _shoppingItems.value = previous
                _errorMessage.value = e.message
            }
        }
        return true
    }

    fun updateShoppingItemInPlace(
        id: String,
        newName: String,
        newQuantity: String,
        newCategory: String?,
        newEstimatedPriceCents: Long?
    ) {
        val current = _shoppingItems.value.find { it.id == id } ?: return
        val unitType = current.productId?.let { _productsById.value[it]?.unitType }
        val cleanName = newName.trim().ifBlank { current.name }
        val normalizedQty = AdminShoppingListViewModel.normalizeInlineQuantity(newQuantity, unitType) ?: current.quantity
        val cleanCategory = newCategory?.trim()?.ifBlank { null }

        if (cleanName == current.name &&
            normalizedQty == current.quantity &&
            cleanCategory == current.category &&
            newEstimatedPriceCents == current.estimatedPriceCents
        ) {
            return
        }

        val updated = current.copy(
            name = cleanName,
            quantity = normalizedQty,
            category = cleanCategory,
            estimatedPriceCents = newEstimatedPriceCents,
            isConfirmedForCurrentExport = true
        )
        val previous = _shoppingItems.value
        _shoppingItems.value = previous.map { if (it.id == id) updated else it }

        viewModelScope.launch {
            try {
                onUpdateShoppingItem(updated)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                AppLogger.error(TAG, "Failed to update shopping item: ${e.message}", e)
                _shoppingItems.value = previous
                _errorMessage.value = e.message
            }
        }
    }

    fun moveShoppingItem(id: String, delta: Int) {
        val current = _shoppingItems.value.toMutableList()
        val fromIndex = current.indexOfFirst { it.id == id }
        val toIndex = fromIndex + delta
        if (fromIndex !in current.indices || toIndex !in current.indices) return
        val moved = current.removeAt(fromIndex)
        current.add(toIndex, moved)
        val reindexed = current.mapIndexed { idx, item -> item.copy(sortOrder = idx) }
        val previous = _shoppingItems.value
        _shoppingItems.value = reindexed

        viewModelScope.launch {
            try {
                onReorderShoppingItems(reindexed)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                AppLogger.error(TAG, "Failed to reorder shopping items: ${e.message}", e)
                _shoppingItems.value = previous
                _errorMessage.value = e.message
            }
        }
    }

    fun deleteShoppingItem(id: String) {
        val previous = _shoppingItems.value
        _shoppingItems.value = previous.filter { it.id != id }
        _selectedShoppingIds.value = _selectedShoppingIds.value - id
        viewModelScope.launch {
            try {
                onDeleteShoppingItem(id)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                AppLogger.error(TAG, "Failed to delete shopping item: ${e.message}", e)
                _shoppingItems.value = previous
                _errorMessage.value = e.message
            }
        }
    }

    fun toggleShoppingSelection(id: String) {
        val current = _selectedShoppingIds.value
        _selectedShoppingIds.value = if (id in current) current - id else current + id
    }

    fun selectAllVisibleShopping(visibleIds: List<String>) {
        val current = _selectedShoppingIds.value
        val allSelected = visibleIds.isNotEmpty() && visibleIds.all { it in current }
        _selectedShoppingIds.value = if (allSelected) {
            current - visibleIds.toSet()
        } else {
            current + visibleIds
        }
    }

    fun deleteSelectedShoppingItems() {
        val idsToDelete = _selectedShoppingIds.value
        if (idsToDelete.isEmpty()) return
        val previous = _shoppingItems.value
        _shoppingItems.value = previous.filter { it.id !in idsToDelete }
        _selectedShoppingIds.value = emptySet()
        viewModelScope.launch {
            try {
                for (id in idsToDelete) {
                    onDeleteShoppingItem(id)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                AppLogger.error(TAG, "Failed to delete selected shopping items: ${e.message}", e)
                _shoppingItems.value = previous
                _errorMessage.value = e.message
            }
        }
    }

    fun toggleMasterSelection(id: String) {
        val current = _selectedMasterIds.value
        _selectedMasterIds.value = if (id in current) current - id else current + id
    }

    fun selectAllVisibleMaster(visibleIds: List<String>) {
        val current = _selectedMasterIds.value
        val allSelected = visibleIds.isNotEmpty() && visibleIds.all { it in current }
        _selectedMasterIds.value = if (allSelected) {
            current - visibleIds.toSet()
        } else {
            current + visibleIds
        }
    }

    fun addSelectedMasterWithQtyOne() {
        val selectedIds = _selectedMasterIds.value
        if (selectedIds.isEmpty()) return
        val selections = _masterItems.value
            .filter { it.id in selectedIds }
            .map { item -> DiningHallMasterSelection(masterItemId = item.id, quantity = "1") }
        if (selections.isEmpty()) return
        viewModelScope.launch {
            try {
                onAddFromMaster(selections)
                _selectedMasterIds.value = emptySet()
                refreshQuietly()
                _statusMessage.value = I18n.get().shoppingListAddedToast("${selections.size}")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                AppLogger.error(TAG, "Failed to add selected master items: ${e.message}", e)
                _errorMessage.value = e.message
            }
        }
    }

    fun clearShoppingList() {
        val previous = _shoppingItems.value
        _shoppingItems.value = emptyList()
        viewModelScope.launch {
            try {
                onClearShoppingList()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                AppLogger.error(TAG, "Failed to clear shopping list: ${e.message}", e)
                _shoppingItems.value = previous
                _errorMessage.value = e.message
            }
        }
    }

    fun addMasterItem(
        name: String,
        rawDefaultQty: String,
        product: Product?,
        category: String? = null,
        estimatedPriceCents: Long? = null
    ): Boolean {
        val cleanName = name.trim()
        if (cleanName.isBlank()) return false
        val qty = rawDefaultQty.trim().ifBlank { "1" }
        val cleanCategory = category?.trim()?.ifBlank { null }

        val existing = if (product != null) {
            _masterItems.value.find { it.productId == product.id }
                ?: _masterItems.value.find { it.name.equals(product.name, ignoreCase = true) }
        } else {
            _masterItems.value.find { it.productId == null && it.name.equals(cleanName, ignoreCase = true) }
        }

        val itemToSave = if (existing != null) {
            existing.copy(
                productId = existing.productId ?: product?.id,
                name = cleanName,
                defaultQuantity = qty,
                category = cleanCategory ?: existing.category,
                estimatedPriceCents = estimatedPriceCents ?: existing.estimatedPriceCents
            )
        } else {
            val nextOrder = (_masterItems.value.maxOfOrNull { it.sortOrder } ?: -1) + 1
            DiningHallMasterItem(
                id = generateUuid(),
                productId = product?.id,
                name = cleanName,
                defaultQuantity = qty,
                category = cleanCategory,
                estimatedPriceCents = estimatedPriceCents,
                sortOrder = nextOrder,
                createdAt = currentTimeMillis()
            )
        }

        val previous = _masterItems.value
        _masterItems.value = if (existing != null) {
            previous.map { if (it.id == existing.id) itemToSave else it }
        } else {
            previous + itemToSave
        }
        _searchQuery.value = ""

        viewModelScope.launch {
            try {
                onAddOrUpdateMasterItem(itemToSave)
                refreshQuietly()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                AppLogger.error(TAG, "Failed to add master item: ${e.message}", e)
                _masterItems.value = previous
                _errorMessage.value = e.message
            }
        }
        return true
    }

    fun updateMasterItemInPlace(
        id: String,
        newName: String,
        newDefaultQty: String,
        newCategory: String?,
        newEstimatedPriceCents: Long?
    ) {
        val current = _masterItems.value.find { it.id == id } ?: return
        val cleanName = newName.trim().ifBlank { current.name }
        val cleanQty = newDefaultQty.trim().ifBlank { current.defaultQuantity }
        val cleanCategory = newCategory?.trim()?.ifBlank { null }

        if (cleanName == current.name &&
            cleanQty == current.defaultQuantity &&
            cleanCategory == current.category &&
            newEstimatedPriceCents == current.estimatedPriceCents
        ) {
            return
        }

        val updated = current.copy(
            name = cleanName,
            defaultQuantity = cleanQty,
            category = cleanCategory,
            estimatedPriceCents = newEstimatedPriceCents
        )
        val previous = _masterItems.value
        _masterItems.value = previous.map { if (it.id == id) updated else it }

        viewModelScope.launch {
            try {
                onUpdateMasterItem(updated)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                AppLogger.error(TAG, "Failed to update master item: ${e.message}", e)
                _masterItems.value = previous
                _errorMessage.value = e.message
            }
        }
    }

    fun deleteMasterItem(id: String) {
        val previous = _masterItems.value
        _masterItems.value = previous.filter { it.id != id }
        viewModelScope.launch {
            try {
                onDeleteMasterItem(id)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                AppLogger.error(TAG, "Failed to delete master item: ${e.message}", e)
                _masterItems.value = previous
                _errorMessage.value = e.message
            }
        }
    }

    fun importMasterCsv(csvContent: String) {
        if (csvContent.isBlank()) return
        viewModelScope.launch {
            try {
                val res = onImportMasterCsv(csvContent)
                refreshQuietly()
                _statusMessage.value = I18n.get().diningHallMasterCsvImportedToast(res.importedCount, res.skippedCount)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                AppLogger.error(TAG, "Failed to import master CSV: ${e.message}", e)
                _errorMessage.value = e.message
            }
        }
    }

    fun addCategory(name: String) {
        val clean = name.trim()
        if (clean.isBlank()) return
        if (_categories.value.any { it.name.equals(clean, ignoreCase = true) }) return
        val newCat = DiningHallCategory(
            id = generateUuid(),
            name = clean,
            sortOrder = (_categories.value.maxOfOrNull { it.sortOrder } ?: -1) + 1,
            createdAt = currentTimeMillis()
        )
        val previous = _categories.value
        _categories.value = previous + newCat
        viewModelScope.launch {
            try {
                onAddCategory(newCat)
                refreshQuietly()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _categories.value = previous
                _errorMessage.value = e.message
            }
        }
    }

    fun renameCategory(id: String, newName: String) {
        val clean = newName.trim()
        if (clean.isBlank()) return
        val current = _categories.value.find { it.id == id } ?: return
        if (current.name == clean) return
        if (_categories.value.any { it.id != id && it.name.equals(clean, ignoreCase = true) }) return
        val updated = current.copy(name = clean)
        val previousCats = _categories.value
        val previousMaster = _masterItems.value
        val previousShopping = _shoppingItems.value
        _categories.value = previousCats.map { if (it.id == id) updated else it }
        _masterItems.value = previousMaster.map { if (it.category.equals(current.name, ignoreCase = true)) it.copy(category = clean) else it }
        _shoppingItems.value = previousShopping.map { if (it.category.equals(current.name, ignoreCase = true)) it.copy(category = clean) else it }
        viewModelScope.launch {
            try {
                onRenameCategory(updated)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _categories.value = previousCats
                _masterItems.value = previousMaster
                _shoppingItems.value = previousShopping
                _errorMessage.value = e.message
            }
        }
    }

    fun moveCategory(id: String, delta: Int) {
        val current = _categories.value.toMutableList()
        val fromIdx = current.indexOfFirst { it.id == id }
        val toIdx = fromIdx + delta
        if (fromIdx !in current.indices || toIdx !in current.indices) return
        val moved = current.removeAt(fromIdx)
        current.add(toIdx, moved)
        val reindexed = current.mapIndexed { idx, cat -> cat.copy(sortOrder = idx) }
        val previous = _categories.value
        _categories.value = reindexed
        viewModelScope.launch {
            try {
                onReorderCategories(reindexed)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _categories.value = previous
                _errorMessage.value = e.message
            }
        }
    }

    fun deleteCategory(id: String) {
        val target = _categories.value.find { it.id == id } ?: return
        val previousCats = _categories.value
        val previousMaster = _masterItems.value
        val previousShopping = _shoppingItems.value
        _categories.value = previousCats.filter { it.id != id }
        _masterItems.value = previousMaster.map { if (it.category.equals(target.name, ignoreCase = true)) it.copy(category = null) else it }
        _shoppingItems.value = previousShopping.map { if (it.category.equals(target.name, ignoreCase = true)) it.copy(category = null) else it }
        viewModelScope.launch {
            try {
                onDeleteCategory(id)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _categories.value = previousCats
                _masterItems.value = previousMaster
                _shoppingItems.value = previousShopping
                _errorMessage.value = e.message
            }
        }
    }

    fun clearStatusMessage() {
        _statusMessage.value = null
    }

    fun clearError() {
        _errorMessage.value = null
    }

    fun reportError(message: String) {
        _errorMessage.value = message
    }

    private suspend fun refreshQuietly() {
        try {
            val state = onFetchState()
            _shoppingItems.value = state.shoppingItems.sortedWith(compareBy<ShoppingListItem> { it.sortOrder }.thenBy { it.createdAt })
            _masterItems.value = state.masterItems.sortedWith(compareBy<DiningHallMasterItem> { it.sortOrder }.thenBy { it.createdAt })
            _categories.value = state.categories.sortedWith(compareBy<DiningHallCategory> { it.sortOrder }.thenBy { it.createdAt })
            _productsById.value = state.products.associateBy { it.id }
            _products.value = state.products.filter { it.isActive }.sortedByAccentInsensitive { it.name }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            AppLogger.warn(TAG, "Silent refresh failed: ${e.message}")
        }
    }

    private companion object {
        const val TAG = "DiningHallViewModel"
    }
}
