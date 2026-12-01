package de.joelneumann.lojinha.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.joelneumann.lojinha.domain.model.DiningHallMasterItem
import de.joelneumann.lojinha.domain.model.Product
import de.joelneumann.lojinha.domain.model.ShoppingListItem
import de.joelneumann.lojinha.domain.model.UnitType
import de.joelneumann.lojinha.domain.service.ShoppingListPriceEstimator
import de.joelneumann.lojinha.ui.components.general.ConfirmationDialog
import de.joelneumann.lojinha.ui.components.general.SearchInputField
import de.joelneumann.lojinha.ui.i18n.I18n
import de.joelneumann.lojinha.ui.theme.*
import de.joelneumann.lojinha.ui.utils.Formatting
import de.joelneumann.lojinha.ui.viewmodel.DiningHallPortalTab
import de.joelneumann.lojinha.ui.viewmodel.DiningHallViewModel
import de.joelneumann.lojinha.ui.viewmodel.admin.AdminShoppingListViewModel
import kotlin.math.round

@Composable
fun DiningHallPortalScreen(
    viewModel: DiningHallViewModel,
    onPickCsvFile: (((String) -> Unit) -> Unit)? = null,
    onLogout: () -> Unit
) {
    val activeTab by viewModel.activeTab.collectAsState()
    val shoppingItems by viewModel.shoppingItems.collectAsState()
    val masterItems by viewModel.masterItems.collectAsState()
    val products by viewModel.products.collectAsState()
    val productsById by viewModel.productsById.collectAsState()
    val searchQuery by viewModel.searchQuery.collectAsState()
    val selectedCategoryFilter by viewModel.selectedCategoryFilter.collectAsState()
    val selectedMasterIds by viewModel.selectedMasterIds.collectAsState()
    val isLoading by viewModel.isLoading.collectAsState()
    val statusMessage by viewModel.statusMessage.collectAsState()
    val errorMessage by viewModel.errorMessage.collectAsState()

    val strings = I18n.current
    var showClearConfirm by remember { mutableStateOf(false) }
    var showCsvPasteDialog by remember { mutableStateOf(false) }
    var csvPasteText by remember { mutableStateOf("") }
    var newCategoryInput by remember { mutableStateOf("") }
    val masterQtyOverrides = remember { mutableStateMapOf<String, String>() }

    val existingCategories = remember(masterItems, shoppingItems) {
        (masterItems.mapNotNull { it.category?.trim()?.ifBlank { null } } +
            shoppingItems.mapNotNull { it.category?.trim()?.ifBlank { null } })
            .distinct()
    }

    val matchingProducts = remember(searchQuery, products) {
        viewModel.getMatchingProducts(searchQuery)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(SurfaceContainerLight)
    ) {
        // Top Header (Lojinha UI style)
        Surface(
            color = SurfaceWhite,
            shadowElevation = 2.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 14.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Restaurant,
                            contentDescription = null,
                            tint = PrimaryNavy,
                            modifier = Modifier.size(24.dp)
                        )
                        Text(
                            text = strings.diningHallPortalTitle,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            color = PrimaryNavy
                        )
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = viewModel::refresh) {
                            Icon(
                                imageVector = Icons.Default.Refresh,
                                contentDescription = null,
                                tint = PrimaryNavy
                            )
                        }
                        OutlinedButton(
                            onClick = onLogout,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, DividerBorder)
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Logout,
                                contentDescription = null,
                                tint = PrimaryNavy,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(strings.logout, fontSize = 13.sp, color = PrimaryNavy)
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Tab Switcher: Shopping List | Master List
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    val tabs = listOf(
                        Triple(DiningHallPortalTab.SHOPPING_LIST, "${strings.diningHallTabShoppingList} (${shoppingItems.size})", Icons.Default.ShoppingCart),
                        Triple(DiningHallPortalTab.MASTER_LIST, "${strings.diningHallTabMasterList} (${masterItems.size})", Icons.Default.ListAlt)
                    )
                    tabs.forEach { (tab, label, icon) ->
                        val selected = activeTab == tab
                        Surface(
                            color = if (selected) AccentNavy else SurfaceContainerLight,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, if (selected) AccentNavy else DividerBorder),
                            modifier = Modifier.clickable { viewModel.setActiveTab(tab) }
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
                // Search & Add Bar + Optional Category Input
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SearchInputField(
                        query = searchQuery,
                        onQueryChange = viewModel::updateSearchQuery,
                        placeholder = strings.shoppingListSearchOrAddPlaceholder,
                        modifier = Modifier.weight(1f).height(48.dp)
                    )
                    OutlinedTextField(
                        value = newCategoryInput,
                        onValueChange = { newCategoryInput = it },
                        placeholder = { Text(strings.shoppingListCategoryPlaceholder, fontSize = 12.sp) },
                        singleLine = true,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.width(180.dp)
                    )
                    Button(
                        onClick = {
                            val clean = searchQuery.trim()
                            if (clean.isNotBlank()) {
                                val cat = newCategoryInput.trim().ifBlank { null }
                                if (activeTab == DiningHallPortalTab.SHOPPING_LIST) {
                                    viewModel.addShoppingItem(clean, "1", null, cat)
                                } else {
                                    viewModel.addMasterItem(clean, "1", null, cat)
                                }
                            }
                        },
                        enabled = searchQuery.isNotBlank(),
                        colors = ButtonDefaults.buttonColors(containerColor = AccentNavy),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.height(48.dp)
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(strings.shoppingListAddBtn, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    }
                }

                // Quick-pick existing category chips when typing or adding
                if (existingCategories.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 6.dp)
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        existingCategories.forEach { cat ->
                            val isSelected = newCategoryInput.equals(cat, ignoreCase = true)
                            Surface(
                                color = if (isSelected) AccentNavy.copy(alpha = 0.14f) else SurfaceWhite,
                                shape = RoundedCornerShape(6.dp),
                                border = BorderStroke(1.dp, if (isSelected) AccentNavy else DividerBorder),
                                modifier = Modifier.clickable {
                                    newCategoryInput = if (isSelected) "" else cat
                                }
                            ) {
                                Text(
                                    text = cat,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = if (isSelected) AccentNavy else TextSecondarySubtle,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                }

                // Inline Lojinha Product Search Suggestions Dropdown
                if (searchQuery.isNotBlank() && matchingProducts.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Surface(
                        color = SurfaceWhite,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, DividerBorder),
                        shadowElevation = 2.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            matchingProducts.forEachIndexed { idx, product ->
                                if (idx > 0) HorizontalDivider(color = DividerBorder)
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            val cat = newCategoryInput.trim().ifBlank { null }
                                            if (activeTab == DiningHallPortalTab.SHOPPING_LIST) {
                                                viewModel.addShoppingItem(product.name, "1", product, cat)
                                            } else {
                                                viewModel.addMasterItem(product.name, "1", product, cat)
                                            }
                                        }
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
                                    Text(
                                        text = Formatting.formatBrl(product.basePrice),
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = TextSecondarySubtle
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                when (activeTab) {
                    DiningHallPortalTab.SHOPPING_LIST -> {
                        val estTotalCents = remember(shoppingItems, productsById) {
                            ShoppingListPriceEstimator.estimateTotalCents(shoppingItems, productsById)
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = strings.shoppingListCountText(shoppingItems.size),
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = TextSecondarySubtle
                                )
                                if (estTotalCents > 0L) {
                                    Surface(
                                        color = SurfaceWhite,
                                        shape = RoundedCornerShape(8.dp),
                                        border = BorderStroke(1.dp, DividerBorder)
                                    ) {
                                        Text(
                                            text = "${strings.shoppingListEstimatedTotalLabel}: ${Formatting.formatBrl(estTotalCents)}",
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = PrimaryNavy,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                        )
                                    }
                                }
                            }
                            if (shoppingItems.isNotEmpty()) {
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

                        Spacer(modifier = Modifier.height(8.dp))

                        if (shoppingItems.isEmpty()) {
                            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                Text(
                                    text = strings.shoppingListEmptyTitle,
                                    fontSize = 15.sp,
                                    color = TextSecondaryMuted
                                )
                            }
                        } else {
                            LazyColumn(
                                modifier = Modifier.fillMaxSize(),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                                contentPadding = PaddingValues(bottom = 16.dp)
                            ) {
                                itemsIndexed(shoppingItems, key = { _, it -> it.id }) { idx, item ->
                                    DiningHallShoppingRow(
                                        item = item,
                                        linkedProduct = item.productId?.let { productsById[it] },
                                        canMoveUp = idx > 0,
                                        canMoveDown = idx < shoppingItems.lastIndex,
                                        onMoveUp = { viewModel.moveShoppingItem(item.id, -1) },
                                        onMoveDown = { viewModel.moveShoppingItem(item.id, 1) },
                                        onUpdate = { name, qty, cat, estCents ->
                                            viewModel.updateShoppingItemInPlace(item.id, name, qty, cat, estCents)
                                        },
                                        onDelete = { viewModel.deleteShoppingItem(item.id) }
                                    )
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
                        val visibleIds = remember(filteredMaster) { filteredMaster.map { it.id } }
                        val allVisibleSelected = visibleIds.isNotEmpty() && visibleIds.all { it in selectedMasterIds }

                        // Master List Toolbar: Category filter + Batch Add + CSV Import
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                modifier = Modifier.weight(1f).horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                val catOptions = buildList {
                                    add(null to "${strings.shoppingListFilterAll} (${masterItems.size})")
                                    existingCategories.forEach { cat ->
                                        val count = masterItems.count { it.category.equals(cat, ignoreCase = true) }
                                        if (count > 0) add(cat to "$cat ($count)")
                                    }
                                    val uncatCount = masterItems.count { it.category.isNullOrBlank() }
                                    if (uncatCount > 0) add(UNCATEGORIZED_KEY to "${strings.shoppingListUncategorizedLabel} ($uncatCount)")
                                }
                                catOptions.forEach { (key, label) ->
                                    val selected = selectedCategoryFilter == key
                                    Surface(
                                        color = if (selected) PrimaryNavy else SurfaceWhite,
                                        shape = RoundedCornerShape(8.dp),
                                        border = BorderStroke(1.dp, if (selected) PrimaryNavy else DividerBorder),
                                        modifier = Modifier.clickable { viewModel.setCategoryFilter(key) }
                                    ) {
                                        Text(
                                            text = label,
                                            fontSize = 12.sp,
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                            color = if (selected) SurfaceWhite else PrimaryNavy,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                        )
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.width(8.dp))

                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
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

                                if (filteredMaster.isNotEmpty()) {
                                    OutlinedButton(
                                        onClick = { viewModel.selectAllVisibleMaster(visibleIds) },
                                        shape = RoundedCornerShape(8.dp)
                                    ) {
                                        Text(
                                            text = if (allVisibleSelected) strings.diningHallMasterDeselectAll else strings.diningHallMasterSelectAll,
                                            fontSize = 12.sp
                                        )
                                    }
                                }

                                if (selectedMasterIds.isNotEmpty()) {
                                    Button(
                                        onClick = { viewModel.addSelectedMasterToShoppingList(masterQtyOverrides) },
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
                                itemsIndexed(filteredMaster, key = { _, it -> it.id }) { _, item ->
                                    DiningHallMasterRow(
                                        item = item,
                                        linkedProduct = item.productId?.let { productsById[it] },
                                        isSelected = item.id in selectedMasterIds,
                                        orderQuantity = masterQtyOverrides[item.id] ?: item.defaultQuantity,
                                        onOrderQuantityChange = { masterQtyOverrides[item.id] = it },
                                        onToggleSelect = { viewModel.toggleMasterSelection(item.id) },
                                        onAddSingle = {
                                            viewModel.addSingleMasterToShoppingList(item, masterQtyOverrides[item.id])
                                        },
                                        onUpdate = { name, defaultQty, cat, estCents ->
                                            viewModel.updateMasterItemInPlace(item.id, name, defaultQty, cat, estCents)
                                        },
                                        onDelete = { viewModel.deleteMasterItem(item.id) }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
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

@Composable
private fun DiningHallShoppingRow(
    item: ShoppingListItem,
    linkedProduct: Product?,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onUpdate: (name: String, quantity: String, category: String?, estimatedPriceCents: Long?) -> Unit,
    onDelete: () -> Unit
) {
    val strings = I18n.current
    var nameText by remember(item.id, item.name) { mutableStateOf(item.name) }
    var qtyText by remember(item.id, item.quantity) { mutableStateOf(item.quantity) }
    var categoryText by remember(item.id, item.category) { mutableStateOf(item.category ?: "") }
    var priceText by remember(item.id, item.estimatedPriceCents) {
        mutableStateOf(item.estimatedPriceCents?.let { formatCentsPlain(it) } ?: "")
    }

    val autoEstCents = remember(item, linkedProduct, qtyText) {
        if (linkedProduct != null) {
            ShoppingListPriceEstimator.estimateItemPriceCents(item.copy(quantity = qtyText), linkedProduct)
        } else {
            parseCentsInput(priceText) ?: item.estimatedPriceCents
        }
    }

    val commit = {
        val parsedPrice = if (linkedProduct == null) parseCentsInput(priceText) else item.estimatedPriceCents
        onUpdate(nameText, qtyText, categoryText.ifBlank { null }, parsedPrice)
    }

    Surface(
        color = SurfaceWhite,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, DividerBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Column {
                IconButton(onClick = onMoveUp, enabled = canMoveUp, modifier = Modifier.size(22.dp)) {
                    Icon(Icons.Default.KeyboardArrowUp, contentDescription = null, modifier = Modifier.size(16.dp))
                }
                IconButton(onClick = onMoveDown, enabled = canMoveDown, modifier = Modifier.size(22.dp)) {
                    Icon(Icons.Default.KeyboardArrowDown, contentDescription = null, modifier = Modifier.size(16.dp))
                }
            }
            OutlinedTextField(
                value = nameText,
                onValueChange = { nameText = it },
                singleLine = true,
                modifier = Modifier.weight(1f),
                trailingIcon = {
                    if (linkedProduct != null) {
                        Surface(
                            color = AccentNavy.copy(alpha = 0.1f),
                            shape = RoundedCornerShape(4.dp),
                            modifier = Modifier.padding(end = 6.dp)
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
            )
            OutlinedTextField(
                value = categoryText,
                onValueChange = { categoryText = it },
                placeholder = { Text(strings.shoppingListCategoryPlaceholder, fontSize = 11.sp) },
                singleLine = true,
                modifier = Modifier.width(130.dp)
            )
            OutlinedTextField(
                value = qtyText,
                onValueChange = { qtyText = it },
                singleLine = true,
                modifier = Modifier.width(110.dp)
            )
            if (linkedProduct != null) {
                Box(modifier = Modifier.width(84.dp), contentAlignment = Alignment.CenterEnd) {
                    Text(
                        text = if (autoEstCents != null && autoEstCents > 0L) Formatting.formatBrl(autoEstCents) else "-",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = PrimaryNavy
                    )
                }
            } else {
                OutlinedTextField(
                    value = priceText,
                    onValueChange = { priceText = it },
                    placeholder = { Text(strings.shoppingListEstimatedPricePlaceholder, fontSize = 11.sp) },
                    singleLine = true,
                    modifier = Modifier.width(96.dp)
                )
            }
            IconButton(onClick = commit, modifier = Modifier.size(32.dp)) {
                Icon(Icons.Default.Check, contentDescription = null, tint = ColorSuccessEmerald, modifier = Modifier.size(18.dp))
            }
            IconButton(onClick = onDelete, modifier = Modifier.size(32.dp)) {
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
    orderQuantity: String,
    onOrderQuantityChange: (String) -> Unit,
    onToggleSelect: () -> Unit,
    onAddSingle: () -> Unit,
    onUpdate: (name: String, defaultQty: String, category: String?, estimatedPriceCents: Long?) -> Unit,
    onDelete: () -> Unit
) {
    val strings = I18n.current
    var nameText by remember(item.id, item.name) { mutableStateOf(item.name) }
    var categoryText by remember(item.id, item.category) { mutableStateOf(item.category ?: "") }
    var priceText by remember(item.id, item.estimatedPriceCents) {
        mutableStateOf(item.estimatedPriceCents?.let { formatCentsPlain(it) } ?: "")
    }

    val autoEstCents = remember(item, linkedProduct, orderQuantity) {
        if (linkedProduct != null) {
            ShoppingListPriceEstimator.estimateMasterItemPriceCents(item.copy(defaultQuantity = orderQuantity), linkedProduct)
        } else {
            parseCentsInput(priceText) ?: item.estimatedPriceCents
        }
    }

    val commit = {
        val parsedPrice = if (linkedProduct == null) parseCentsInput(priceText) else item.estimatedPriceCents
        onUpdate(nameText, orderQuantity, categoryText.ifBlank { null }, parsedPrice)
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
            Checkbox(checked = isSelected, onCheckedChange = { onToggleSelect() })
            OutlinedTextField(
                value = nameText,
                onValueChange = { nameText = it },
                singleLine = true,
                modifier = Modifier.weight(1f),
                trailingIcon = {
                    if (linkedProduct != null) {
                        Surface(
                            color = AccentNavy.copy(alpha = 0.1f),
                            shape = RoundedCornerShape(4.dp),
                            modifier = Modifier.padding(end = 6.dp)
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
            )
            OutlinedTextField(
                value = categoryText,
                onValueChange = { categoryText = it },
                placeholder = { Text(strings.shoppingListCategoryPlaceholder, fontSize = 11.sp) },
                singleLine = true,
                modifier = Modifier.width(130.dp)
            )
            OutlinedTextField(
                value = orderQuantity,
                onValueChange = onOrderQuantityChange,
                placeholder = { Text(strings.diningHallMasterDefaultQtyPlaceholder, fontSize = 11.sp) },
                singleLine = true,
                modifier = Modifier.width(100.dp)
            )
            if (linkedProduct != null) {
                Box(modifier = Modifier.width(80.dp), contentAlignment = Alignment.CenterEnd) {
                    Text(
                        text = if (autoEstCents != null && autoEstCents > 0L) Formatting.formatBrl(autoEstCents) else "-",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = PrimaryNavy
                    )
                }
            } else {
                OutlinedTextField(
                    value = priceText,
                    onValueChange = { priceText = it },
                    placeholder = { Text(strings.shoppingListEstimatedPricePlaceholder, fontSize = 11.sp) },
                    singleLine = true,
                    modifier = Modifier.width(92.dp)
                )
            }
            IconButton(onClick = commit, modifier = Modifier.size(32.dp)) {
                Icon(Icons.Default.Check, contentDescription = null, tint = PrimaryNavy, modifier = Modifier.size(18.dp))
            }
            Button(
                onClick = onAddSingle,
                colors = ButtonDefaults.buttonColors(containerColor = AccentNavy),
                shape = RoundedCornerShape(8.dp),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                modifier = Modifier.height(34.dp)
            ) {
                Text(strings.diningHallMasterAddSingleBtn, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = SurfaceWhite)
            }
            IconButton(onClick = onDelete, modifier = Modifier.size(32.dp)) {
                Icon(Icons.Default.Delete, contentDescription = null, tint = ColorDangerCrimson, modifier = Modifier.size(18.dp))
            }
        }
    }
}

private const val UNCATEGORIZED_KEY = "__UNCATEGORIZED__"

private fun parseCentsInput(raw: String): Long? {
    val clean = raw.trim().replace("R$", "", ignoreCase = true).replace(" ", "").replace(',', '.')
    if (clean.isBlank()) return null
    val value = clean.toDoubleOrNull() ?: return null
    if (!value.isFinite() || value < 0.0) return null
    return round(value * 100.0).toLong()
}

private fun formatCentsPlain(cents: Long): String {
    val whole = cents / 100L
    val rem = (cents % 100L).toString().padStart(2, '0')
    return "$whole,$rem"
}
