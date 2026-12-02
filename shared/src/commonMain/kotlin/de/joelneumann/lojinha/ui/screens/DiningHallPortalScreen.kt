package de.joelneumann.lojinha.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ListAlt
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.*
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.joelneumann.lojinha.domain.model.DiningHallCategory
import de.joelneumann.lojinha.domain.model.DiningHallMasterItem
import de.joelneumann.lojinha.domain.model.Product
import de.joelneumann.lojinha.domain.model.ShoppingListItem
import de.joelneumann.lojinha.domain.model.UnitType
import de.joelneumann.lojinha.domain.service.DiningHallMasterCsvParser
import de.joelneumann.lojinha.ui.components.admin.shoppinglist.ShoppingListQuantityDialog
import de.joelneumann.lojinha.ui.components.general.ConfirmationDialog
import de.joelneumann.lojinha.ui.components.general.HeaderBar
import de.joelneumann.lojinha.ui.components.general.LogoutButton
import de.joelneumann.lojinha.ui.components.general.SearchInputField
import de.joelneumann.lojinha.ui.i18n.I18n
import de.joelneumann.lojinha.ui.i18n.LanguageManager
import de.joelneumann.lojinha.ui.theme.*
import de.joelneumann.lojinha.ui.utils.safeRequestFocus
import de.joelneumann.lojinha.ui.utils.sortedByAccentInsensitive
import de.joelneumann.lojinha.ui.viewmodel.DiningHallPortalTab
import de.joelneumann.lojinha.ui.viewmodel.DiningHallViewModel
import de.joelneumann.lojinha.ui.viewmodel.admin.AdminShoppingListViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.yield

@Composable
fun DiningHallPortalScreen(
    viewModel: DiningHallViewModel,
    onPickCsvFile: (((String) -> Unit) -> Unit)? = null,
    onExportCsvFile: ((fileName: String, csvContent: String) -> Unit)? = null,
    onLogout: () -> Unit
) {
    val activeTab by viewModel.activeTab.collectAsState()
    val shoppingItems by viewModel.shoppingItems.collectAsState()
    val masterItems by viewModel.masterItems.collectAsState()
    val categories by viewModel.categories.collectAsState()
    val products by viewModel.products.collectAsState()
    val productsById by viewModel.productsById.collectAsState()
    val searchQuery by viewModel.searchQuery.collectAsState()
    val selectedCategoryFilter by viewModel.selectedCategoryFilter.collectAsState()
    val selectedMasterIds by viewModel.selectedMasterIds.collectAsState()
    val selectedShoppingIds by viewModel.selectedShoppingIds.collectAsState()
    val pendingQuantityRequest by viewModel.pendingQuantityRequest.collectAsState()
    val isLoading by viewModel.isLoading.collectAsState()
    val statusMessage by viewModel.statusMessage.collectAsState()
    val errorMessage by viewModel.errorMessage.collectAsState()

    val strings = I18n.current
    val focusManager = LocalFocusManager.current
    val coroutineScope = rememberCoroutineScope()
    var showClearConfirm by remember { mutableStateOf(false) }
    var showDeleteSelectedConfirm by remember { mutableStateOf(false) }
    var showAddSelectedConfirm by remember { mutableStateOf(false) }
    var showManageCategoriesDialog by remember { mutableStateOf(false) }
    var editingMasterItem by remember { mutableStateOf<DiningHallMasterItem?>(null) }
    var pendingAddMasterRequest by remember { mutableStateOf<Pair<String, Product?>?>(null) }
    var pendingDeleteShoppingItem by remember { mutableStateOf<ShoppingListItem?>(null) }
    var pendingDeleteMasterItem by remember { mutableStateOf<DiningHallMasterItem?>(null) }
    var showCsvPasteDialog by remember { mutableStateOf(false) }
    var csvPasteText by remember { mutableStateOf("") }
    var selectedAddCategory by remember { mutableStateOf<String?>(null) }
    val collapsedShoppingSections = remember { mutableStateMapOf<String, Boolean>() }
    val collapsedMasterSections = remember { mutableStateMapOf<String, Boolean>() }

    // Ordered category names: configured categories first (in sortOrder), then any extra names from items
    val categoryNames = remember(categories, masterItems, shoppingItems) {
        val configured = categories.map { it.name }
        val configuredLower = configured.map { it.lowercase() }.toSet()
        val extras = (masterItems.mapNotNull { it.category?.trim()?.ifBlank { null } } +
            shoppingItems.mapNotNull { it.category?.trim()?.ifBlank { null } })
            .distinctBy { it.lowercase() }
            .filter { it.lowercase() !in configuredLower }
        configured + extras
    }

    val matchingProducts = remember(searchQuery, products, activeTab) {
        if (activeTab == DiningHallPortalTab.MASTER_LIST) viewModel.getMatchingProducts(searchQuery) else emptyList()
    }
    val matchingMasterItems = remember(searchQuery, masterItems, activeTab) {
        if (activeTab == DiningHallPortalTab.SHOPPING_LIST) viewModel.getMatchingMasterItems(searchQuery) else emptyList()
    }
    val totalSuggestionsCount = if (activeTab == DiningHallPortalTab.SHOPPING_LIST) {
        matchingMasterItems.size + 1
    } else {
        matchingProducts.size + 1
    }
    var highlightedSuggestionIndex by remember(searchQuery, activeTab, totalSuggestionsCount) {
        mutableStateOf(0)
    }

    val activateSuggestionAt: (Int) -> Unit = { idx ->
        val clean = searchQuery.trim()
        if (clean.isNotBlank()) {
            if (activeTab == DiningHallPortalTab.SHOPPING_LIST) {
                val masterItem = matchingMasterItems.getOrNull(idx)
                if (masterItem != null) {
                    val linkedProduct = masterItem.productId?.let { productsById[it] }
                    viewModel.requestAddToShoppingList(
                        name = masterItem.name,
                        product = linkedProduct,
                        category = masterItem.category,
                        estimatedPriceCents = null
                    )
                } else {
                    viewModel.requestAddToShoppingList(clean, null, null)
                }
            } else {
                val product = matchingProducts.getOrNull(idx)
                if (product != null) {
                    pendingAddMasterRequest = product.name to product
                } else {
                    pendingAddMasterRequest = clean to null
                }
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(SurfaceContainerLight)
    ) {
        // Shared HeaderBar (matching user portals) with Language Selector + LogoutButton
        HeaderBar(
            title = strings.diningHallPortalTitle,
            onLanguageSelected = { lang ->
                LanguageManager.setLanguage(lang)
            },
            actions = {
                LogoutButton(onClick = onLogout)
            }
        )

        // Attached Tab Switcher
        Surface(
            color = SurfaceWhite,
            shadowElevation = 2.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.Start,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    val tabs = listOf(
                        Triple(DiningHallPortalTab.SHOPPING_LIST, "${strings.diningHallTabShoppingList} (${shoppingItems.size})", Icons.Default.ShoppingCart),
                        Triple(DiningHallPortalTab.MASTER_LIST, "${strings.diningHallTabMasterList} (${masterItems.size})", Icons.AutoMirrored.Filled.ListAlt)
                    )
                    tabs.forEach { (tab, label, icon) ->
                        val selected = activeTab == tab
                        Surface(
                            color = if (selected) AccentNavy else SurfaceContainerLight,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, if (selected) AccentNavy else DividerBorder),
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { viewModel.setActiveTab(tab) }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = icon,
                                    contentDescription = null,
                                    tint = if (selected) SurfaceWhite else PrimaryNavy,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = label,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (selected) SurfaceWhite else PrimaryNavy
                                )
                            }
                        }
                    }
                }
            }
        }

        if (statusMessage != null) {
            Surface(
                color = ColorSuccessEmerald.copy(alpha = 0.12f),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp),
                shape = RoundedCornerShape(8.dp),
                border = BorderStroke(1.dp, ColorSuccessEmerald.copy(alpha = 0.35f))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(statusMessage ?: "", fontSize = 13.sp, color = PrimaryNavy, fontWeight = FontWeight.Medium)
                    IconButton(onClick = viewModel::clearStatusMessage, modifier = Modifier.size(24.dp)) {
                        Icon(Icons.Default.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                    }
                }
            }
        }

        if (isLoading && shoppingItems.isEmpty() && masterItems.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = AccentNavy)
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 20.dp, vertical = 14.dp)
            ) {
                // Search & Add Bar (56.dp height matching AdminShoppingListTabScreen) + Category Selector
                Row(
                    modifier = Modifier.fillMaxWidth().height(56.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                        SearchInputField(
                            query = searchQuery,
                            onQueryChange = viewModel::updateSearchQuery,
                            placeholder = strings.shoppingListSearchOrAddPlaceholder,
                            onSearchSubmitted = {
                                if (searchQuery.isNotBlank()) {
                                    activateSuggestionAt(highlightedSuggestionIndex)
                                }
                            },
                            onKeyDown = { event ->
                                if (searchQuery.isNotBlank() && event.type == KeyEventType.KeyDown) {
                                    when (event.key) {
                                        Key.DirectionDown -> {
                                            highlightedSuggestionIndex = (highlightedSuggestionIndex + 1) % totalSuggestionsCount
                                            true
                                        }
                                        Key.DirectionUp -> {
                                            highlightedSuggestionIndex = (highlightedSuggestionIndex - 1 + totalSuggestionsCount) % totalSuggestionsCount
                                            true
                                        }
                                        Key.Tab -> {
                                            highlightedSuggestionIndex = if (event.isShiftPressed) {
                                                (highlightedSuggestionIndex - 1 + totalSuggestionsCount) % totalSuggestionsCount
                                            } else {
                                                (highlightedSuggestionIndex + 1) % totalSuggestionsCount
                                            }
                                            true
                                        }
                                        Key.Enter, Key.NumPadEnter -> {
                                            activateSuggestionAt(highlightedSuggestionIndex)
                                            true
                                        }
                                        else -> false
                                    }
                                } else {
                                    false
                                }
                            },
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                    if (activeTab == DiningHallPortalTab.MASTER_LIST) {
                        CategorySelectorDropdown(
                            selectedCategory = selectedAddCategory,
                            availableCategories = categoryNames,
                            placeholder = strings.shoppingListUncategorizedLabel,
                            onSelectCategory = { selectedAddCategory = it },
                            modifier = Modifier.width(190.dp).fillMaxHeight()
                        )
                    }
                    Button(
                        onClick = {
                            val clean = searchQuery.trim()
                            if (clean.isNotBlank()) {
                                if (activeTab == DiningHallPortalTab.SHOPPING_LIST) {
                                    viewModel.requestAddToShoppingList(clean, null, null)
                                } else {
                                    pendingAddMasterRequest = clean to null
                                }
                            }
                        },
                        enabled = searchQuery.isNotBlank(),
                        colors = ButtonDefaults.buttonColors(containerColor = AccentNavy),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxHeight()
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(strings.shoppingListAddBtn, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    }
                }

                // Inline Search Suggestions Dropdown (with Custom Item always as the last entry)
                if (searchQuery.isNotBlank()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Surface(
                        color = SurfaceWhite,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, DividerBorder),
                        shadowElevation = 2.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            if (activeTab == DiningHallPortalTab.SHOPPING_LIST) {
                                matchingMasterItems.forEachIndexed { idx, masterItem ->
                                    if (idx > 0) HorizontalDivider(color = DividerBorder)
                                    val isHighlighted = idx == highlightedSuggestionIndex
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .background(if (isHighlighted) AccentNavy.copy(alpha = 0.10f) else Color.Transparent)
                                            .clickable { activateSuggestionAt(idx) }
                                            .padding(horizontal = 14.dp, vertical = 10.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Text(
                                                text = masterItem.name,
                                                fontSize = 14.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = PrimaryNavy
                                            )
                                            masterItem.category?.trim()?.takeIf { it.isNotBlank() }?.let { cat ->
                                                Surface(
                                                    color = SurfaceContainerLight,
                                                    shape = RoundedCornerShape(4.dp),
                                                    border = BorderStroke(1.dp, DividerBorder)
                                                ) {
                                                    Text(
                                                        text = cat,
                                                        fontSize = 10.sp,
                                                        fontWeight = FontWeight.Medium,
                                                        color = TextSecondarySubtle,
                                                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                                val customIdx = matchingMasterItems.size
                                if (customIdx > 0) HorizontalDivider(color = DividerBorder)
                                val isCustomHighlighted = customIdx == highlightedSuggestionIndex
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(if (isCustomHighlighted) AccentNavy.copy(alpha = 0.10f) else Color.Transparent)
                                        .clickable { activateSuggestionAt(customIdx) }
                                        .padding(horizontal = 14.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(Icons.Default.AddCircleOutline, contentDescription = null, tint = AccentNavy, modifier = Modifier.size(18.dp))
                                    Text(
                                        text = strings.shoppingListAddCustomItem(searchQuery.trim()),
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = AccentNavy
                                    )
                                }
                            } else {
                                matchingProducts.forEachIndexed { idx, product ->
                                    if (idx > 0) HorizontalDivider(color = DividerBorder)
                                    val isHighlighted = idx == highlightedSuggestionIndex
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .background(if (isHighlighted) AccentNavy.copy(alpha = 0.10f) else Color.Transparent)
                                            .clickable { activateSuggestionAt(idx) }
                                            .padding(horizontal = 14.dp, vertical = 10.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Text(
                                                text = product.name,
                                                fontSize = 14.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = PrimaryNavy
                                            )
                                            Surface(
                                                color = AccentNavy.copy(alpha = 0.10f),
                                                shape = RoundedCornerShape(4.dp)
                                            ) {
                                                Text(
                                                    text = strings.lojinhaSourceBadge,
                                                    fontSize = 10.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = AccentNavy,
                                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                                val customIdx = matchingProducts.size
                                if (customIdx > 0) HorizontalDivider(color = DividerBorder)
                                val isCustomHighlighted = customIdx == highlightedSuggestionIndex
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(if (isCustomHighlighted) AccentNavy.copy(alpha = 0.10f) else Color.Transparent)
                                        .clickable { activateSuggestionAt(customIdx) }
                                        .padding(horizontal = 14.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(Icons.Default.AddCircleOutline, contentDescription = null, tint = AccentNavy, modifier = Modifier.size(18.dp))
                                    Text(
                                        text = strings.shoppingListAddCustomItem(searchQuery.trim()),
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = AccentNavy
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                when (activeTab) {
                    DiningHallPortalTab.SHOPPING_LIST -> {
                        val shoppingSections = remember(shoppingItems, categoryNames, strings.shoppingListUncategorizedLabel) {
                            groupIntoSections(
                                items = shoppingItems,
                                categoryNames = categoryNames,
                                uncategorizedLabel = strings.shoppingListUncategorizedLabel,
                                getCategory = { it.category },
                                getName = { it.name },
                                getId = { it.id }
                            )
                        }
                        val orderedVisibleShoppingItems = remember(shoppingSections, collapsedShoppingSections.toMap()) {
                            shoppingSections.flatMap { (title, items) ->
                                if (collapsedShoppingSections[title] == true) emptyList() else items
                            }
                        }
                        val qtyFocusRequesters = remember(orderedVisibleShoppingItems) {
                            orderedVisibleShoppingItems.associate { it.id to FocusRequester() }
                        }

                        val visibleShoppingIds = remember(orderedVisibleShoppingItems) { orderedVisibleShoppingItems.map { it.id } }
                        val allShoppingSelected = visibleShoppingIds.isNotEmpty() && visibleShoppingIds.all { it in selectedShoppingIds }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = strings.shoppingListCountText(shoppingItems.size),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = TextSecondarySubtle
                            )
                            if (shoppingItems.isNotEmpty()) {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    OutlinedButton(
                                        onClick = { viewModel.selectAllVisibleShopping(visibleShoppingIds) },
                                        shape = RoundedCornerShape(8.dp)
                                    ) {
                                        Text(
                                            text = if (allShoppingSelected) strings.diningHallMasterDeselectAll else strings.diningHallMasterSelectAll,
                                            fontSize = 12.sp
                                        )
                                    }
                                    if (selectedShoppingIds.isNotEmpty()) {
                                        Button(
                                            onClick = { showDeleteSelectedConfirm = true },
                                            colors = ButtonDefaults.buttonColors(containerColor = ColorDangerCrimson),
                                            shape = RoundedCornerShape(8.dp)
                                        ) {
                                            Icon(Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(16.dp), tint = SurfaceWhite)
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text(strings.diningHallDeleteSelectedBtn(selectedShoppingIds.size), fontSize = 12.sp, color = SurfaceWhite, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                    OutlinedButton(
                                        onClick = { showClearConfirm = true },
                                        shape = RoundedCornerShape(8.dp),
                                        colors = ButtonDefaults.outlinedButtonColors(contentColor = ColorDangerCrimson)
                                    ) {
                                        Icon(Icons.Default.DeleteSweep, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(strings.shoppingListClearAllBtn, fontSize = 12.sp)
                                    }
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        if (shoppingItems.isEmpty()) {
                            Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                                Text(
                                    text = strings.shoppingListEmptyTitle,
                                    fontSize = 15.sp,
                                    color = TextSecondaryMuted
                                )
                            }
                        } else {
                            LazyColumn(
                                modifier = Modifier.weight(1f).fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                                contentPadding = PaddingValues(bottom = 12.dp)
                            ) {
                                shoppingSections.forEach { (sectionTitle, sectionItems) ->
                                    val isCollapsed = collapsedShoppingSections[sectionTitle] == true
                                    item(key = "sh-section-$sectionTitle") {
                                        CategorySectionHeader(
                                            title = sectionTitle,
                                            count = sectionItems.size,
                                            isCollapsed = isCollapsed,
                                            onToggle = { collapsedShoppingSections[sectionTitle] = !isCollapsed }
                                        )
                                    }
                                    if (!isCollapsed) {
                                        itemsIndexed(sectionItems, key = { _, it -> it.id }) { _, item ->
                                            val globalIdx = orderedVisibleShoppingItems.indexOfFirst { it.id == item.id }
                                            DiningHallShoppingRow(
                                                item = item,
                                                linkedProduct = item.productId?.let { productsById[it] },
                                                isSelected = item.id in selectedShoppingIds,
                                                onToggleSelect = { viewModel.toggleShoppingSelection(item.id) },
                                                qtyFocusRequester = qtyFocusRequesters[item.id],
                                                onTabQuantity = { reverse ->
                                                    val targetIdx = if (reverse) globalIdx - 1 else globalIdx + 1
                                                    val targetItem = orderedVisibleShoppingItems.getOrNull(targetIdx)
                                                    if (targetItem != null) {
                                                        coroutineScope.launch {
                                                            qtyFocusRequesters[targetItem.id]?.safeRequestFocus()
                                                        }
                                                    } else {
                                                        focusManager.clearFocus()
                                                    }
                                                },
                                                onUpdateQuantity = { newQty ->
                                                    viewModel.updateShoppingItemInPlace(
                                                        id = item.id,
                                                        newName = item.name,
                                                        newQuantity = newQty,
                                                        newCategory = item.category,
                                                        newEstimatedPriceCents = null
                                                    )
                                                },
                                                onRemoveZeroQuantity = { viewModel.deleteShoppingItem(item.id) },
                                                onDelete = { pendingDeleteShoppingItem = item }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    DiningHallPortalTab.MASTER_LIST -> {
                        val filteredMaster = remember(masterItems, selectedCategoryFilter) {
                            when (selectedCategoryFilter) {
                                null -> masterItems
                                UNCATEGORIZED_KEY -> masterItems.filter { it.category.isNullOrBlank() }
                                else -> masterItems.filter { it.category.equals(selectedCategoryFilter, ignoreCase = true) }
                            }
                        }

                        val masterSections = remember(filteredMaster, categoryNames, strings.shoppingListUncategorizedLabel) {
                            groupIntoSections(
                                items = filteredMaster,
                                categoryNames = categoryNames,
                                uncategorizedLabel = strings.shoppingListUncategorizedLabel,
                                getCategory = { it.category },
                                getName = { it.name },
                                getId = { it.id }
                            )
                        }

                        // Master List Toolbar: Category filter dropdown + Batch Add + Categories + CSV Import/Export
                        Row(
                            modifier = Modifier.fillMaxWidth().height(42.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val catOptions = buildList {
                                add(null to "${strings.shoppingListFilterAll} (${masterItems.size})")
                                categoryNames.forEach { cat ->
                                    val count = masterItems.count { it.category.equals(cat, ignoreCase = true) }
                                    if (count > 0) add(cat to "$cat ($count)")
                                }
                                val uncatCount = masterItems.count { it.category.isNullOrBlank() }
                                if (uncatCount > 0) add(UNCATEGORIZED_KEY to "${strings.shoppingListUncategorizedLabel} ($uncatCount)")
                            }
                            CategoryFilterDropdown(
                                selectedKey = selectedCategoryFilter,
                                options = catOptions,
                                onSelectKey = { viewModel.setCategoryFilter(it) },
                                modifier = Modifier.width(220.dp).fillMaxHeight()
                            )

                            Spacer(modifier = Modifier.width(8.dp))

                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                val visibleMasterIds = remember(filteredMaster) { filteredMaster.map { it.id } }
                                val allMasterSelected = visibleMasterIds.isNotEmpty() && visibleMasterIds.all { it in selectedMasterIds }

                                if (filteredMaster.isNotEmpty()) {
                                    OutlinedButton(
                                        onClick = { viewModel.selectAllVisibleMaster(visibleMasterIds) },
                                        shape = RoundedCornerShape(8.dp)
                                    ) {
                                        Text(
                                            text = if (allMasterSelected) strings.diningHallMasterDeselectAll else strings.diningHallMasterSelectAll,
                                            fontSize = 12.sp
                                        )
                                    }
                                }

                                if (selectedMasterIds.isNotEmpty()) {
                                    Button(
                                        onClick = { showAddSelectedConfirm = true },
                                        colors = ButtonDefaults.buttonColors(containerColor = ColorSuccessEmerald),
                                        shape = RoundedCornerShape(8.dp)
                                    ) {
                                        Text(
                                            text = strings.diningHallMasterAddSelectedBtn(selectedMasterIds.size),
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = SurfaceWhite
                                        )
                                    }
                                }

                                OutlinedButton(
                                    onClick = { showManageCategoriesDialog = true },
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Icon(Icons.Default.Category, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(strings.diningHallManageCategoriesBtn, fontSize = 12.sp)
                                }

                                OutlinedButton(
                                    onClick = {
                                        if (onPickCsvFile != null) {
                                            onPickCsvFile { csv -> viewModel.importMasterCsv(csv) }
                                        } else {
                                            showCsvPasteDialog = true
                                        }
                                    },
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Icon(Icons.Default.UploadFile, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(strings.diningHallMasterImportCsvBtn, fontSize = 12.sp)
                                }

                                if (onExportCsvFile != null) {
                                    OutlinedButton(
                                        onClick = {
                                            val csv = DiningHallMasterCsvParser.format(
                                                items = masterItems,
                                                categoryOrder = categoryNames
                                            )
                                            onExportCsvFile("dining_hall_master_list.csv", csv)
                                        },
                                        enabled = masterItems.isNotEmpty(),
                                        shape = RoundedCornerShape(8.dp)
                                    ) {
                                        Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(strings.diningHallMasterExportCsvBtn, fontSize = 12.sp)
                                    }
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        if (filteredMaster.isEmpty()) {
                            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(strings.diningHallMasterEmptyTitle, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = PrimaryNavy)
                                    Text(strings.diningHallMasterEmptyHint, fontSize = 13.sp, color = TextSecondaryMuted)
                                }
                            }
                        } else {
                            LazyColumn(
                                modifier = Modifier.fillMaxSize(),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                                contentPadding = PaddingValues(bottom = 16.dp)
                            ) {
                                masterSections.forEach { (sectionTitle, sectionItems) ->
                                    val isCollapsed = collapsedMasterSections[sectionTitle] == true
                                    item(key = "section-$sectionTitle") {
                                        CategorySectionHeader(
                                            title = sectionTitle,
                                            count = sectionItems.size,
                                            isCollapsed = isCollapsed,
                                            onToggle = { collapsedMasterSections[sectionTitle] = !isCollapsed }
                                        )
                                    }

                                    if (!isCollapsed) {
                                        itemsIndexed(sectionItems, key = { _, it -> it.id }) { _, item ->
                                            val linkedProduct = item.productId?.let { productsById[it] }
                                            DiningHallMasterRow(
                                                item = item,
                                                linkedProduct = linkedProduct,
                                                isSelected = item.id in selectedMasterIds,
                                                onToggleSelect = { viewModel.toggleMasterSelection(item.id) },
                                                onEdit = { editingMasterItem = item },
                                                onAddSingle = {
                                                    viewModel.requestAddToShoppingList(
                                                        name = item.name,
                                                        product = linkedProduct,
                                                        category = item.category,
                                                        estimatedPriceCents = item.estimatedPriceCents
                                                    )
                                                }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Quantity Modal (same as AdminShoppingListTabScreen)
    pendingQuantityRequest?.let { req ->
        ShoppingListQuantityDialog(
            request = req.modalRequest,
            onDismiss = viewModel::dismissQuantityRequest,
            onConfirm = { name, rawQty, _ ->
                viewModel.confirmQuantityRequest(
                    name = name,
                    rawQuantity = rawQty
                )
            }
        )
    }

    // Add Master Item Modal (when adding from search bar / suggestions on Master List tab)
    pendingAddMasterRequest?.let { (initialName, product) ->
        val draftItem = remember(initialName, product, selectedAddCategory) {
            DiningHallMasterItem(
                id = "",
                productId = product?.id,
                name = product?.name ?: initialName,
                defaultQuantity = "1",
                category = selectedAddCategory
            )
        }
        EditMasterItemDialog(
            item = draftItem,
            availableCategories = categoryNames,
            isNewItem = true,
            onDismiss = { pendingAddMasterRequest = null },
            onSave = { newName, newCategory ->
                viewModel.addMasterItem(
                    name = newName,
                    rawDefaultQty = "1",
                    product = product,
                    category = newCategory,
                    estimatedPriceCents = null
                )
                pendingAddMasterRequest = null
            },
            onDelete = { pendingAddMasterRequest = null }
        )
    }

    // Edit Master Item Modal (change category, name, or delete)
    editingMasterItem?.let { item ->
        EditMasterItemDialog(
            item = item,
            availableCategories = categoryNames,
            isNewItem = false,
            onDismiss = { editingMasterItem = null },
            onSave = { newName, newCategory ->
                viewModel.updateMasterItemInPlace(
                    id = item.id,
                    newName = newName,
                    newDefaultQty = item.defaultQuantity,
                    newCategory = newCategory,
                    newEstimatedPriceCents = null
                )
                editingMasterItem = null
            },
            onDelete = {
                editingMasterItem = null
                pendingDeleteMasterItem = item
            }
        )
    }

    pendingDeleteShoppingItem?.let { target ->
        ConfirmationDialog(
            title = strings.delete,
            message = "${strings.delete} \"${target.name}\"?",
            confirmText = strings.delete,
            cancelText = strings.cancel,
            onDismiss = { pendingDeleteShoppingItem = null },
            onConfirm = {
                viewModel.deleteShoppingItem(target.id)
                pendingDeleteShoppingItem = null
            },
            confirmButtonColor = ColorDangerCrimson
        )
    }

    pendingDeleteMasterItem?.let { target ->
        ConfirmationDialog(
            title = strings.delete,
            message = "${strings.delete} \"${target.name}\"?",
            confirmText = strings.delete,
            cancelText = strings.cancel,
            onDismiss = { pendingDeleteMasterItem = null },
            onConfirm = {
                viewModel.deleteMasterItem(target.id)
                pendingDeleteMasterItem = null
            },
            confirmButtonColor = ColorDangerCrimson
        )
    }

    if (showManageCategoriesDialog) {
        ManageCategoriesDialog(
            categories = categories,
            countItemsUsingCategory = viewModel::countItemsUsingCategory,
            onDismiss = { showManageCategoriesDialog = false },
            onAddCategory = viewModel::addCategory,
            onRenameCategory = viewModel::renameCategory,
            onMoveCategory = viewModel::moveCategory,
            onDeleteCategory = viewModel::deleteCategory
        )
    }

    if (showClearConfirm) {
        ConfirmationDialog(
            title = strings.shoppingListClearAllTitle,
            message = strings.shoppingListClearAllMsg,
            confirmText = strings.shoppingListClearAllBtn,
            cancelText = strings.cancel,
            onDismiss = { showClearConfirm = false },
            onConfirm = {
                showClearConfirm = false
                viewModel.clearShoppingList()
            },
            confirmButtonColor = ColorDangerCrimson
        )
    }

    if (showDeleteSelectedConfirm) {
        ConfirmationDialog(
            title = strings.delete,
            message = strings.diningHallDeleteSelectedMsg(selectedShoppingIds.size),
            confirmText = strings.delete,
            cancelText = strings.cancel,
            onDismiss = { showDeleteSelectedConfirm = false },
            onConfirm = {
                showDeleteSelectedConfirm = false
                viewModel.deleteSelectedShoppingItems()
            },
            confirmButtonColor = ColorDangerCrimson
        )
    }

    if (showAddSelectedConfirm) {
        ConfirmationDialog(
            title = strings.diningHallMasterAddSelectedBtn(selectedMasterIds.size),
            message = "${strings.diningHallMasterAddSelectedBtn(selectedMasterIds.size)} (×1)?",
            confirmText = strings.confirm,
            cancelText = strings.cancel,
            onDismiss = { showAddSelectedConfirm = false },
            onConfirm = {
                showAddSelectedConfirm = false
                viewModel.addSelectedMasterWithQtyOne()
            },
            confirmButtonColor = ColorSuccessEmerald
        )
    }

    if (showCsvPasteDialog) {
        AlertDialog(
            onDismissRequest = { showCsvPasteDialog = false },
            containerColor = SurfaceWhite,
            title = { Text(strings.diningHallMasterImportCsvBtn, fontWeight = FontWeight.Bold, color = PrimaryNavy) },
            text = {
                OutlinedTextField(
                    value = csvPasteText,
                    onValueChange = { csvPasteText = it },
                    modifier = Modifier.fillMaxWidth().height(200.dp)
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.importMasterCsv(csvPasteText)
                        csvPasteText = ""
                        showCsvPasteDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = AccentNavy)
                ) {
                    Text(strings.diningHallMasterImportCsvBtn, color = SurfaceWhite)
                }
            },
            dismissButton = {
                OutlinedButton(onClick = { showCsvPasteDialog = false }) {
                    Text(strings.cancel)
                }
            }
        )
    }

    if (errorMessage != null) {
        AlertDialog(
            onDismissRequest = viewModel::clearError,
            containerColor = SurfaceWhite,
            title = { Text(strings.errorTitle, fontWeight = FontWeight.Bold, color = ColorDangerCrimson) },
            text = { Text(errorMessage ?: "", color = PrimaryNavy) },
            confirmButton = {
                Button(onClick = viewModel::clearError, colors = ButtonDefaults.buttonColors(containerColor = AccentNavy)) {
                    Text(strings.ok, color = SurfaceWhite)
                }
            }
        )
    }
}

private fun <T> groupIntoSections(
    items: List<T>,
    categoryNames: List<String>,
    uncategorizedLabel: String,
    getCategory: (T) -> String?,
    getName: (T) -> String,
    getId: (T) -> String
): List<Pair<String, List<T>>> {
    val grouped = mutableListOf<Pair<String, List<T>>>()
    val assignedIds = mutableSetOf<String>()
    for (cat in categoryNames) {
        val matching = items
            .filter { getCategory(it).equals(cat, ignoreCase = true) }
            .sortedByAccentInsensitive { getName(it) }
        if (matching.isNotEmpty()) {
            grouped.add(cat to matching)
            matching.forEach { assignedIds.add(getId(it)) }
        }
    }
    val uncategorized = items
        .filter { getId(it) !in assignedIds }
        .sortedByAccentInsensitive { getName(it) }
    if (uncategorized.isNotEmpty()) {
        grouped.add(uncategorizedLabel to uncategorized)
    }
    return grouped
}

@Composable
private fun CategorySectionHeader(
    title: String,
    count: Int,
    isCollapsed: Boolean,
    onToggle: () -> Unit
) {
    Surface(
        color = PrimaryNavy.copy(alpha = 0.08f),
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(1.dp, DividerBorder),
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp)
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onToggle)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = if (isCollapsed) Icons.Default.ChevronRight else Icons.Default.ExpandMore,
                    contentDescription = null,
                    tint = PrimaryNavy,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = title,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = PrimaryNavy
                )
            }
            Text(
                text = "$count",
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = TextSecondarySubtle
            )
        }
    }
}

@Composable
private fun CategoryFilterDropdown(
    selectedKey: String?,
    options: List<Pair<String?, String>>,
    onSelectKey: (String?) -> Unit,
    modifier: Modifier = Modifier
) {
    var expanded by remember { mutableStateOf(false) }
    val selectedLabel = options.firstOrNull { it.first == selectedKey }?.second
        ?: options.firstOrNull()?.second
        ?: ""

    Box(modifier = modifier) {
        Surface(
            color = SurfaceWhite,
            shape = RoundedCornerShape(8.dp),
            border = BorderStroke(1.dp, DividerBorder),
            modifier = Modifier
                .fillMaxSize()
                .clip(RoundedCornerShape(8.dp))
                .clickable { expanded = true }
        ) {
            Row(
                modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = selectedLabel,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = PrimaryNavy,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Icon(
                    imageVector = Icons.Default.ArrowDropDown,
                    contentDescription = null,
                    tint = TextSecondaryMuted,
                    modifier = Modifier.size(18.dp)
                )
            }
        }

        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            containerColor = SurfaceWhite
        ) {
            options.forEach { (key, label) ->
                DropdownMenuItem(
                    text = {
                        Text(
                            text = label,
                            fontSize = 13.sp,
                            fontWeight = if (key == selectedKey) FontWeight.Bold else FontWeight.Normal,
                            color = PrimaryNavy
                        )
                    },
                    onClick = {
                        expanded = false
                        onSelectKey(key)
                    }
                )
            }
        }
    }
}

@Composable
private fun CategorySelectorDropdown(
    selectedCategory: String?,
    availableCategories: List<String>,
    placeholder: String,
    onSelectCategory: (String?) -> Unit,
    modifier: Modifier = Modifier
) {
    var expanded by remember { mutableStateOf(false) }
    val displayLabel = selectedCategory?.trim()?.takeIf { it.isNotBlank() } ?: placeholder

    Box(modifier = modifier) {
        Surface(
            color = SurfaceWhite,
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(1.dp, DividerBorder),
            modifier = Modifier
                .fillMaxSize()
                .clip(RoundedCornerShape(12.dp))
                .clickable { expanded = true }
        ) {
            Row(
                modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = displayLabel,
                    fontSize = 13.sp,
                    fontWeight = if (selectedCategory != null) FontWeight.SemiBold else FontWeight.Normal,
                    color = if (selectedCategory != null) PrimaryNavy else TextSecondaryMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Icon(
                    imageVector = Icons.Default.ArrowDropDown,
                    contentDescription = null,
                    tint = TextSecondaryMuted,
                    modifier = Modifier.size(18.dp)
                )
            }
        }

        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            containerColor = SurfaceWhite
        ) {
            DropdownMenuItem(
                text = { Text(placeholder, fontSize = 13.sp, color = TextSecondaryMuted) },
                onClick = {
                    expanded = false
                    onSelectCategory(null)
                }
            )
            availableCategories.forEach { cat ->
                DropdownMenuItem(
                    text = {
                        Text(
                            text = cat,
                            fontSize = 13.sp,
                            fontWeight = if (cat.equals(selectedCategory, ignoreCase = true)) FontWeight.Bold else FontWeight.Normal,
                            color = PrimaryNavy
                        )
                    },
                    onClick = {
                        expanded = false
                        onSelectCategory(cat)
                    }
                )
            }
        }
    }
}

@Composable
private fun ManageCategoriesDialog(
    categories: List<DiningHallCategory>,
    countItemsUsingCategory: (String) -> Int,
    onDismiss: () -> Unit,
    onAddCategory: (String) -> Unit,
    onRenameCategory: (id: String, newName: String) -> Unit,
    onMoveCategory: (id: String, delta: Int) -> Unit,
    onDeleteCategory: (id: String) -> Unit
) {
    val strings = I18n.current
    var newCategoryName by remember { mutableStateOf("") }
    var pendingDeleteCategory by remember { mutableStateOf<DiningHallCategory?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SurfaceWhite,
        shape = RoundedCornerShape(16.dp),
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Default.Category, contentDescription = null, tint = PrimaryNavy)
                Text(strings.diningHallManageCategoriesTitle, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = PrimaryNavy)
            }
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = newCategoryName,
                        onValueChange = { newCategoryName = it },
                        placeholder = { Text(strings.diningHallNewCategoryPlaceholder, fontSize = 13.sp) },
                        singleLine = true,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f)
                    )
                    Button(
                        onClick = {
                            if (newCategoryName.isNotBlank()) {
                                onAddCategory(newCategoryName)
                                newCategoryName = ""
                            }
                        },
                        enabled = newCategoryName.isNotBlank(),
                        colors = ButtonDefaults.buttonColors(containerColor = AccentNavy),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxHeight()
                    ) {
                        Text(strings.diningHallAddCategoryBtn, color = SurfaceWhite, fontWeight = FontWeight.Bold)
                    }
                }

                if (categories.isEmpty()) {
                    Text(strings.diningHallNoCategoriesHint, fontSize = 13.sp, color = TextSecondaryMuted)
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxWidth().heightIn(max = 320.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        itemsIndexed(categories, key = { _, it -> it.id }) { idx, cat ->
                            var editName by remember(cat.id, cat.name) { mutableStateOf(cat.name) }
                            Surface(
                                color = SurfaceContainerLight,
                                shape = RoundedCornerShape(8.dp),
                                border = BorderStroke(1.dp, DividerBorder),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Column {
                                        IconButton(
                                            onClick = { onMoveCategory(cat.id, -1) },
                                            enabled = idx > 0,
                                            modifier = Modifier.size(20.dp)
                                        ) {
                                            Icon(Icons.Default.KeyboardArrowUp, contentDescription = null, modifier = Modifier.size(16.dp))
                                        }
                                        IconButton(
                                            onClick = { onMoveCategory(cat.id, 1) },
                                            enabled = idx < categories.lastIndex,
                                            modifier = Modifier.size(20.dp)
                                        ) {
                                            Icon(Icons.Default.KeyboardArrowDown, contentDescription = null, modifier = Modifier.size(16.dp))
                                        }
                                    }
                                    OutlinedTextField(
                                        value = editName,
                                        onValueChange = { editName = it },
                                        singleLine = true,
                                        modifier = Modifier.weight(1f)
                                    )
                                    IconButton(
                                        onClick = { onRenameCategory(cat.id, editName) },
                                        enabled = editName.isNotBlank() && editName.trim() != cat.name,
                                        modifier = Modifier.size(30.dp)
                                    ) {
                                        Icon(Icons.Default.Check, contentDescription = null, tint = ColorSuccessEmerald, modifier = Modifier.size(18.dp))
                                    }
                                    IconButton(
                                        onClick = { pendingDeleteCategory = cat },
                                        modifier = Modifier.size(30.dp)
                                    ) {
                                        Icon(Icons.Default.Delete, contentDescription = null, tint = ColorDangerCrimson, modifier = Modifier.size(18.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onDismiss,
                colors = ButtonDefaults.buttonColors(containerColor = AccentNavy),
                shape = RoundedCornerShape(8.dp)
            ) {
                Text(strings.ok, color = SurfaceWhite)
            }
        }
    )

    pendingDeleteCategory?.let { target ->
        val usedCount = countItemsUsingCategory(target.name)
        val message = if (usedCount > 0) {
            strings.diningHallDeleteCategoryMsg(target.name) + "\n\n" +
                strings.diningHallDeleteCategoryInUseWarning(target.name, usedCount)
        } else {
            strings.diningHallDeleteCategoryMsg(target.name)
        }
        ConfirmationDialog(
            title = strings.diningHallDeleteCategoryTitle,
            message = message,
            confirmText = strings.delete,
            cancelText = strings.cancel,
            onDismiss = { pendingDeleteCategory = null },
            onConfirm = {
                onDeleteCategory(target.id)
                pendingDeleteCategory = null
            },
            confirmButtonColor = ColorDangerCrimson
        )
    }
}

@Composable
private fun EditMasterItemDialog(
    item: DiningHallMasterItem,
    availableCategories: List<String>,
    isNewItem: Boolean = false,
    onDismiss: () -> Unit,
    onSave: (newName: String, newCategory: String?) -> Unit,
    onDelete: () -> Unit
) {
    val strings = I18n.current
    var nameText by remember(item.id) { mutableStateOf(item.name) }
    var selectedCategory by remember(item.id) { mutableStateOf(item.category) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SurfaceWhite,
        shape = RoundedCornerShape(16.dp),
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Default.Edit, contentDescription = null, tint = PrimaryNavy)
                Text(strings.diningHallEditMasterItemTitle, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = PrimaryNavy)
            }
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(strings.diningHallMasterItemNameLabel, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = PrimaryNavy)
                    OutlinedTextField(
                        value = nameText,
                        onValueChange = { nameText = it },
                        singleLine = true,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(strings.diningHallMasterItemCategoryLabel, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = PrimaryNavy)
                    CategorySelectorDropdown(
                        selectedCategory = selectedCategory,
                        availableCategories = availableCategories,
                        placeholder = strings.shoppingListUncategorizedLabel,
                        onSelectCategory = { selectedCategory = it },
                        modifier = Modifier.fillMaxWidth().height(48.dp)
                    )
                }
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (!isNewItem) {
                    OutlinedButton(
                        onClick = onDelete,
                        shape = RoundedCornerShape(8.dp),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = ColorDangerCrimson)
                    ) {
                        Icon(Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(strings.delete)
                    }
                }
                Button(
                    onClick = {
                        val cleanName = nameText.trim()
                        if (cleanName.isNotBlank()) {
                            onSave(cleanName, selectedCategory)
                        }
                    },
                    enabled = nameText.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(containerColor = AccentNavy),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(strings.save, color = SurfaceWhite, fontWeight = FontWeight.Bold)
                }
            }
        },
        dismissButton = {
            OutlinedButton(onClick = onDismiss, shape = RoundedCornerShape(8.dp)) {
                Text(strings.cancel)
            }
        }
    )
}

@Composable
private fun DiningHallShoppingRow(
    item: ShoppingListItem,
    linkedProduct: Product?,
    isSelected: Boolean,
    onToggleSelect: () -> Unit,
    qtyFocusRequester: FocusRequester?,
    onTabQuantity: (reverse: Boolean) -> Unit,
    onUpdateQuantity: (newQuantity: String) -> Unit,
    onRemoveZeroQuantity: () -> Unit,
    onDelete: () -> Unit
) {
    val strings = I18n.current
    val focusManager = LocalFocusManager.current
    val unitType = linkedProduct?.unitType
    val unitLabel = when (unitType) {
        UnitType.PIECE -> strings.unitPieceBadge
        UnitType.WEIGHT -> "kg"
        null -> null
    }
    val editableQty = remember(item.id, item.quantity, unitType) {
        AdminShoppingListViewModel.extractEditableNumericPart(item.quantity, unitType)
    }

    var qtyField by remember(item.id, editableQty) { mutableStateOf(TextFieldValue(editableQty)) }

    val commitIfChanged = {
        if (isZeroQuantityText(qtyField.text)) {
            onRemoveZeroQuantity()
        } else {
            val normalizedQty = AdminShoppingListViewModel.normalizeInlineQuantity(qtyField.text, unitType)
            if (normalizedQty == null) {
                qtyField = TextFieldValue(editableQty)
            } else if (normalizedQty != item.quantity) {
                onUpdateQuantity(normalizedQty)
            }
        }
    }

    val resetAndClearFocus = {
        qtyField = TextFieldValue(editableQty)
        focusManager.clearFocus()
    }

    Surface(
        color = if (isSelected) AccentNavy.copy(alpha = 0.04f) else SurfaceWhite,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, if (isSelected) AccentNavy else DividerBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Checkbox(
                checked = isSelected,
                onCheckedChange = { onToggleSelect() },
                modifier = Modifier.focusProperties { canFocus = false }
            )
            Text(
                text = item.name,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                color = PrimaryNavy,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )

            if (linkedProduct != null) {
                Surface(
                    color = AccentNavy.copy(alpha = 0.1f),
                    shape = RoundedCornerShape(4.dp)
                ) {
                    Text(
                        text = strings.lojinhaSourceBadge,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = AccentNavy,
                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                    )
                }
            }

            Row(
                modifier = Modifier.width(135.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                DiningHallInlineTextField(
                    value = qtyField,
                    onValueChange = { newVal ->
                        if (AdminShoppingListViewModel.isAllowedQuantityText(newVal.text, unitType)) {
                            qtyField = newVal
                        }
                    },
                    onCommit = commitIfChanged,
                    onCancel = resetAndClearFocus,
                    onEnterAction = {
                        commitIfChanged()
                        onTabQuantity(false)
                    },
                    onTabNavigate = onTabQuantity,
                    textStyle = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Bold, color = PrimaryNavy),
                    selectAllOnFocus = true,
                    focusRequester = qtyFocusRequester,
                    modifier = Modifier.weight(1f)
                )
                if (unitLabel != null) {
                    Text(
                        text = unitLabel,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = TextSecondaryMuted
                    )
                }
            }

            IconButton(
                onClick = onDelete,
                modifier = Modifier.size(32.dp).focusProperties { canFocus = false }
            ) {
                Icon(Icons.Default.Delete, contentDescription = null, tint = ColorDangerCrimson, modifier = Modifier.size(18.dp))
            }
        }
    }
}

@Composable
private fun DiningHallMasterRow(
    item: DiningHallMasterItem,
    linkedProduct: Product?,
    isSelected: Boolean,
    onToggleSelect: () -> Unit,
    onEdit: () -> Unit,
    onAddSingle: () -> Unit
) {
    val strings = I18n.current

    Surface(
        color = if (isSelected) AccentNavy.copy(alpha = 0.04f) else SurfaceWhite,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, if (isSelected) AccentNavy else DividerBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Checkbox(
                checked = isSelected,
                onCheckedChange = { onToggleSelect() }
            )
            Text(
                text = item.name,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                color = PrimaryNavy,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            if (linkedProduct != null) {
                Surface(
                    color = AccentNavy.copy(alpha = 0.1f),
                    shape = RoundedCornerShape(4.dp)
                ) {
                    Text(
                        text = strings.lojinhaSourceBadge,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = AccentNavy,
                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                    )
                }
            }
            IconButton(onClick = onEdit, modifier = Modifier.size(32.dp)) {
                Icon(Icons.Default.Edit, contentDescription = null, tint = PrimaryNavy, modifier = Modifier.size(18.dp))
            }
            Button(
                onClick = onAddSingle,
                colors = ButtonDefaults.buttonColors(containerColor = AccentNavy),
                shape = RoundedCornerShape(8.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                modifier = Modifier.height(34.dp)
            ) {
                Text(strings.diningHallMasterAddSingleBtn, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = SurfaceWhite)
            }
        }
    }
}

@Composable
private fun DiningHallInlineTextField(
    value: TextFieldValue,
    onValueChange: (TextFieldValue) -> Unit,
    onCommit: () -> Unit,
    onCancel: () -> Unit,
    onEnterAction: () -> Unit,
    onTabNavigate: (reverse: Boolean) -> Unit,
    textStyle: TextStyle,
    placeholder: String? = null,
    selectAllOnFocus: Boolean = false,
    focusRequester: FocusRequester? = null,
    modifier: Modifier = Modifier
) {
    var isFocused by remember { mutableStateOf(false) }
    var selectAllPending by remember { mutableStateOf(false) }
    var suppressNextBlurCommit by remember { mutableStateOf(false) }
    val latestValue by rememberUpdatedState(value)
    val internalFocusRequester = remember(focusRequester) { focusRequester ?: FocusRequester() }

    LaunchedEffect(selectAllPending) {
        if (selectAllPending) {
            delay(250L)
            selectAllPending = false
        }
    }

    LaunchedEffect(isFocused, selectAllOnFocus) {
        if (isFocused && selectAllOnFocus) {
            yield()
            if (isFocused && selectAllPending) {
                onValueChange(latestValue.copy(selection = TextRange(0, latestValue.text.length)))
            }
        }
    }

    BasicTextField(
        value = value,
        onValueChange = { newValue ->
            if (selectAllOnFocus && selectAllPending && isFocused && newValue.text == latestValue.text) {
                onValueChange(newValue.copy(selection = TextRange(0, newValue.text.length)))
            } else {
                selectAllPending = false
                onValueChange(newValue)
            }
        },
        singleLine = true,
        textStyle = textStyle,
        cursorBrush = SolidColor(AccentNavy),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { onEnterAction() }),
        modifier = modifier
            .focusRequester(internalFocusRequester)
            .onFocusChanged { focusState ->
                val wasFocused = isFocused
                isFocused = focusState.isFocused
                if (!wasFocused && focusState.isFocused) {
                    suppressNextBlurCommit = false
                    if (selectAllOnFocus) {
                        selectAllPending = true
                        onValueChange(latestValue.copy(selection = TextRange(0, latestValue.text.length)))
                    }
                } else if (wasFocused && !focusState.isFocused) {
                    selectAllPending = false
                    if (suppressNextBlurCommit) {
                        suppressNextBlurCommit = false
                    } else {
                        onCommit()
                    }
                }
            }
            .onPreviewKeyEvent { event ->
                if (event.type == KeyEventType.KeyDown) {
                    when (event.key) {
                        Key.Escape -> {
                            suppressNextBlurCommit = true
                            onCancel()
                            true
                        }
                        Key.Tab -> {
                            suppressNextBlurCommit = true
                            onCommit()
                            onTabNavigate(event.isShiftPressed)
                            true
                        }
                        Key.Enter, Key.NumPadEnter -> {
                            suppressNextBlurCommit = true
                            onEnterAction()
                            true
                        }
                        else -> false
                    }
                } else {
                    false
                }
            },
        decorationBox = { innerTextField ->
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(if (isFocused) SurfaceWhite else SurfaceContainerLight, RoundedCornerShape(6.dp))
                    .border(
                        width = if (isFocused) 1.5.dp else 1.dp,
                        color = if (isFocused) AccentNavy else Color.Transparent,
                        shape = RoundedCornerShape(6.dp)
                    )
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                if (value.text.isEmpty() && placeholder != null) {
                    Text(placeholder, fontSize = 11.sp, color = TextSecondaryMuted, maxLines = 1)
                }
                innerTextField()
            }
        }
    )
}

private const val UNCATEGORIZED_KEY = "__UNCATEGORIZED__"

private fun isZeroQuantityText(raw: String): Boolean {
    val clean = raw.trim().replace(',', '.')
    if (clean.isBlank()) return false
    val num = clean.toDoubleOrNull() ?: return false
    return num == 0.0
}
