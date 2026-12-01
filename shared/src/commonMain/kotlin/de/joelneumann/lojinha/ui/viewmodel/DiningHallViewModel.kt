package de.joelneumann.lojinha.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import de.joelneumann.lojinha.domain.model.DiningHallCsvImportResponse
import de.joelneumann.lojinha.domain.model.DiningHallMasterItem
import de.joelneumann.lojinha.domain.model.DiningHallMasterSelection
import de.joelneumann.lojinha.domain.model.DiningHallStateResponse
import de.joelneumann.lojinha.domain.model.Product
import de.joelneumann.lojinha.domain.model.ShoppingListItem
import de.joelneumann.lojinha.domain.model.ShoppingListSource
import de.joelneumann.lojinha.ui.i18n.I18n
import de.joelneumann.lojinha.ui.utils.currentTimeMillis
import de.joelneumann.lojinha.ui.utils.filterAndRankProducts
import de.joelneumann.lojinha.ui.utils.generateUuid
import de.joelneumann.lojinha.ui.utils.sortedByAccentInsensitive
import de.joelneumann.lojinha.ui.viewmodel.admin.AdminShoppingListViewModel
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
    private val onImportMasterCsv: suspend (String) -> DiningHallCsvImportResponse
) : ViewModel() {

    private val _activeTab = MutableStateFlow(DiningHallPortalTab.SHOPPING_LIST)
    val activeTab: StateFlow<DiningHallPortalTab> = _activeTab.asStateFlow()

    private val _shoppingItems = MutableStateFlow<List<ShoppingListItem>>(emptyList())
    val shoppingItems: StateFlow<List<ShoppingListItem>> = _shoppingItems.asStateFlow()

    private val _masterItems = MutableStateFlow<List<DiningHallMasterItem>>(emptyList())
    val masterItems: StateFlow<List<DiningHallMasterItem>> = _masterItems.asStateFlow()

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

    fun getMatchingProducts(query: String): List<Product> {
        return _products.value.filterAndRankProducts(query).take(8)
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
        _selectedMasterIds.value = _selectedMasterIds.value - id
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

    fun addSingleMasterToShoppingList(masterItem: DiningHallMasterItem, quantityOverride: String? = null) {
        addBatchMasterToShoppingList(
            listOf(
                DiningHallMasterSelection(
                    masterItemId = masterItem.id,
                    quantity = quantityOverride?.trim()?.ifBlank { null } ?: masterItem.defaultQuantity
                )
            ),
            clearSelection = false
        )
    }

    fun addSelectedMasterToShoppingList(quantityOverrides: Map<String, String> = emptyMap()) {
        val selectedIds = _selectedMasterIds.value
        if (selectedIds.isEmpty()) return
        val selections = _masterItems.value
            .filter { it.id in selectedIds }
            .map { item ->
                DiningHallMasterSelection(
                    masterItemId = item.id,
                    quantity = quantityOverrides[item.id]?.trim()?.ifBlank { null } ?: item.defaultQuantity
                )
            }
        addBatchMasterToShoppingList(selections, clearSelection = true)
    }

    private fun addBatchMasterToShoppingList(
        selections: List<DiningHallMasterSelection>,
        clearSelection: Boolean
    ) {
        if (selections.isEmpty()) return
        viewModelScope.launch {
            try {
                onAddFromMaster(selections)
                if (clearSelection) {
                    _selectedMasterIds.value = emptySet()
                }
                refreshQuietly()
                _statusMessage.value = I18n.get().shoppingListAddedToast("${selections.size}")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                AppLogger.error(TAG, "Failed to add from master list: ${e.message}", e)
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
