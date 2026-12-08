package de.joelneumann.lojinha.ui.components.admin.veggie

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.key.*
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import de.joelneumann.lojinha.domain.model.*
import de.joelneumann.lojinha.domain.scale.Prix3ProtocolParser
import de.joelneumann.lojinha.domain.scale.ScaleConnectionStatus
import de.joelneumann.lojinha.domain.scale.ScaleReadingStatus
import de.joelneumann.lojinha.domain.scale.ScaleUiState
import de.joelneumann.lojinha.domain.service.VeggieRoundSettlementResult
import de.joelneumann.lojinha.domain.service.VeggieSettlementCalculator
import de.joelneumann.lojinha.ui.components.admin.AdminBadgeType
import de.joelneumann.lojinha.ui.components.admin.AdminLabeledField
import de.joelneumann.lojinha.ui.utils.SelectAllOnFocusEffect
import de.joelneumann.lojinha.ui.utils.rememberSelectAllOnFocusState
import de.joelneumann.lojinha.ui.components.admin.AdminStatusBadge
import de.joelneumann.lojinha.ui.components.admin.DualUnitBadge
import de.joelneumann.lojinha.ui.components.general.AppHorizontalScrollbar
import de.joelneumann.lojinha.ui.components.general.AppVerticalScrollbar
import de.joelneumann.lojinha.ui.components.general.ConfirmationDialog
import de.joelneumann.lojinha.ui.components.general.HorizontalScrollableRow
import de.joelneumann.lojinha.ui.components.general.ScaleStatusBar
import de.joelneumann.lojinha.ui.components.veggie.filterVeggieAmountInput
import de.joelneumann.lojinha.ui.i18n.I18n
import de.joelneumann.lojinha.ui.i18n.LanguageManager
import de.joelneumann.lojinha.ui.theme.*
import de.joelneumann.lojinha.ui.utils.Formatting
import de.joelneumann.lojinha.ui.utils.IsoWeekUtils
import de.joelneumann.lojinha.ui.utils.currentTimeMillis
import de.joelneumann.lojinha.ui.utils.draggableHorizontalScroll
import de.joelneumann.lojinha.ui.utils.filterAndRankUsers
import de.joelneumann.lojinha.ui.utils.filterAndRankVeggieProducts
import de.joelneumann.lojinha.ui.utils.sortedByAccentInsensitive
import de.joelneumann.lojinha.ui.viewmodel.admin.AddOrderEntryMode
import kotlinx.coroutines.delay

private val COL_PRODUCT_WIDTH = 170.dp
private val COL_CUSTOMER_WIDTH = 80.dp
private val COL_TOTAL_QTY_WIDTH = 90.dp
private val COL_MARKET_PRICE_WIDTH = 115.dp
private val COL_TOTAL_SPENT_WIDTH = 115.dp
private val COL_EFFECTIVE_PRICE_WIDTH = 130.dp
private val COL_DIVIDER_WIDTH = 26.dp
private val COL_SCROLLBAR_GUTTER = 14.dp
private val OVERVIEW_TOTAL_WIDTH = COL_TOTAL_QTY_WIDTH + COL_MARKET_PRICE_WIDTH + COL_TOTAL_SPENT_WIDTH + COL_EFFECTIVE_PRICE_WIDTH + COL_SCROLLBAR_GUTTER

internal data class MatrixLayoutMetrics(
    val headerHeight: Dp,
    val rowVerticalPadding: Dp,
    val cellVerticalSpacing: Dp,
    val inputHeight: Dp,
    val rowDividerHeight: Dp,
    val inputFontSize: TextUnit,
    val microLabelFontSize: TextUnit,
    val productNameFontSize: TextUnit,
    val productNameMaxLines: Int,
    val footerFeeVerticalPadding: Dp,
    val footerTotalVerticalPadding: Dp,
    val footerDividerHeight: Dp
)

internal fun matrixLayoutMetrics(isCompactHeight: Boolean): MatrixLayoutMetrics =
    if (isCompactHeight) {
        MatrixLayoutMetrics(
            headerHeight = 64.dp,
            rowVerticalPadding = 2.dp,
            cellVerticalSpacing = 1.dp,
            inputHeight = 28.dp,
            rowDividerHeight = 40.dp,
            inputFontSize = 11.5.sp,
            microLabelFontSize = 9.5.sp,
            productNameFontSize = 12.sp,
            productNameMaxLines = 1,
            footerFeeVerticalPadding = 4.dp,
            footerTotalVerticalPadding = 5.dp,
            footerDividerHeight = 22.dp
        )
    } else {
        MatrixLayoutMetrics(
            headerHeight = 76.dp,
            rowVerticalPadding = 3.dp,
            cellVerticalSpacing = 2.dp,
            inputHeight = 32.dp,
            rowDividerHeight = 46.dp,
            inputFontSize = 12.5.sp,
            microLabelFontSize = 10.sp,
            productNameFontSize = 13.sp,
            productNameMaxLines = 2,
            footerFeeVerticalPadding = 5.dp,
            footerTotalVerticalPadding = 6.dp,
            footerDividerHeight = 26.dp
        )
    }

private data class FocusedMatrixCell(
    val entryId: String,
    val unitName: String,
    val allowDecimals: Boolean,
    val nextFocusRequester: FocusRequester?
)

@Composable
fun AdminVeggieSettlementMatrix(
    round: VeggieOrderRound,
    entries: List<VeggieOrderEntry>,
    products: List<VeggieProduct>,
    users: List<User>,
    allUsersById: Map<String, User> = emptyMap(),
    draftActualQuantities: Map<String, String>,
    draftMarketPrices: Map<String, String>,
    draftTotalSpent: Map<String, String>,
    draftBuyerFeeInput: String,
    draftTransportFeeInput: String,
    draftTransporterUserId: String?,
    livePreview: VeggieRoundSettlementResult?,
    isSaving: Boolean,
    onUpdateActualQuantity: (entryId: String, input: String) -> Unit,
    onUpdateMarketUnitPrice: (productId: String, input: String) -> Unit,
    onUpdateTotalSpent: (productId: String, input: String) -> Unit,
    onUpdateBuyerFee: (String) -> Unit,
    onUpdateTransportFee: (String) -> Unit,
    onUpdateTransporterUser: (String?) -> Unit,
    onCloseRound: () -> Unit,
    onReopenRound: () -> Unit,
    canReopenRound: Boolean = true,
    onSaveDraft: ((onSuccess: (() -> Unit)?) -> Unit),
    onExecuteSettlement: () -> Unit,
    onDeleteRound: (() -> Unit)? = null,
    onAddAdminEntry: (user: User, product: VeggieProduct, quantityInput: String, mode: AddOrderEntryMode) -> Unit,
    onRemoveAdminEntry: ((user: User, product: VeggieProduct) -> Unit)? = null,
    onExportBuyerPdf: ((roundId: String, language: Language) -> Unit)? = null,
    onExportWorkerPdf: ((roundId: String, language: Language) -> Unit)? = null,
    hasUnsavedChanges: Boolean = false,
    onResetChanges: (() -> Unit)? = null,
    unitTypes: List<VeggieUnitType> = emptyList(),
    allowCollapseSettingsCard: Boolean = false,
    scaleState: ScaleUiState? = null,
    isMaximized: Boolean = false,
    onToggleMaximize: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val strings = I18n.current
    val currentLanguage = LanguageManager.currentLanguage
    val isoWeek = remember(round.openedAt) { IsoWeekUtils.fromEpochMillis(round.openedAt) }

    var showConfirmCloseRound by remember(round.id, round.status) { mutableStateOf(false) }
    var showConfirmResetChanges by remember(round.id, round.status) { mutableStateOf(false) }
    var showConfirmSettle by remember(round.id, round.status) { mutableStateOf(false) }
    var showConfirmDeleteRound by remember(round.id, round.status) { mutableStateOf(false) }
    var showAddEntryDialog by remember(round.id, round.status) { mutableStateOf(false) }
    var transporterDropdownExpanded by remember { mutableStateOf(false) }
    var showRoundSettings by remember { mutableStateOf(true) }
    var settingsWasOpenBeforeMaximize by remember { mutableStateOf(true) }
    var showBuyerOverview by remember { mutableStateOf(true) }

    LaunchedEffect(isMaximized) {
        if (!isMaximized && !showRoundSettings && settingsWasOpenBeforeMaximize) {
            showRoundSettings = true
        }
    }

    val handleToggleMaximize: (() -> Unit)? = onToggleMaximize?.let { toggle ->
        {
            if (!isMaximized) {
                settingsWasOpenBeforeMaximize = showRoundSettings
                showRoundSettings = false
            }
            toggle()
        }
    }

    val animatedOverviewWidth by animateDpAsState(
        targetValue = if (showBuyerOverview) OVERVIEW_TOTAL_WIDTH else 0.dp,
        animationSpec = tween(durationMillis = 260, easing = FastOutSlowInEasing),
        label = "overviewWidthAnim"
    )

    // Distinct customers and products in this round
    val roundCustomers = remember(entries, users) {
        val usersById = users.associateBy { it.id }
        entries
            .map { it.userId to (usersById[it.userId]?.veggieDisplayName ?: it.userNameSnapshot) }
            .distinctBy { it.first }
            .sortedByAccentInsensitive { it.second }
    }

    val roundProductRows = remember(entries, products, unitTypes) {
        val productsById = products.associateBy { it.id }
        val unitTypesById = unitTypes.associateBy { it.id }
        entries
            .groupBy { it.veggieProductId }
            .map { (productId, prodEntries) ->
                val sample = prodEntries.first()
                val currentProduct = productsById[productId]
                val currentUnit = currentProduct?.unitTypeId?.let { unitTypesById[it] }
                val currentDeliveryUnit = currentProduct?.deliveryUnitTypeId?.let { unitTypesById[it] }

                val resolvedUnitName = currentUnit?.name?.takeIf { it.isNotBlank() }
                    ?: sample.unitNameSnapshot.takeIf { it.isNotBlank() }
                    ?: ""
                val resolvedAllowDecimals = currentUnit?.allowDecimals
                    ?: sample.allowDecimalsSnapshot

                val resolvedDeliveryUnitName = currentDeliveryUnit?.name?.takeIf { it.isNotBlank() }
                    ?: sample.deliveryUnitNameSnapshot?.takeIf { it.isNotBlank() }
                    ?: resolvedUnitName
                val resolvedDeliveryAllowDecimals = currentDeliveryUnit?.allowDecimals
                    ?: sample.deliveryAllowDecimalsSnapshot
                    ?: resolvedAllowDecimals

                val resolvedProductName = currentProduct?.name?.takeIf { it.isNotBlank() }
                    ?: sample.veggieNameSnapshot.takeIf { it.isNotBlank() }
                    ?: productId

                VeggieMatrixProductRowInfo(
                    productId = productId,
                    productName = resolvedProductName,
                    unitName = resolvedUnitName,
                    allowDecimals = resolvedAllowDecimals,
                    deliveryUnitName = resolvedDeliveryUnitName,
                    deliveryAllowDecimals = resolvedDeliveryAllowDecimals,
                    entriesByUserId = prodEntries.associateBy { it.userId }
                )
            }
            .sortedByAccentInsensitive { it.productName }
    }

    val previewEntryMap = remember(livePreview) {
        livePreview?.updatedEntries?.associateBy { it.id } ?: emptyMap()
    }
    val previewProductSettlementMap = remember(livePreview) {
        livePreview?.updatedProductSettlements?.associateBy { it.veggieProductId } ?: emptyMap()
    }
    val previewCustomerSummaryMap = remember(livePreview) {
        livePreview?.customerSummaries?.associateBy { it.userId } ?: emptyMap()
    }

    // Focus Requester Maps for custom Tab order
    val matrixFocusRequesters = remember(entries) {
        entries.associate { it.id to FocusRequester() }
    }
    val priceFocusRequesters = remember(roundProductRows) {
        roundProductRows.associate { it.productId to FocusRequester() }
    }
    val spentFocusRequesters = remember(roundProductRows) {
        roundProductRows.associate { it.productId to FocusRequester() }
    }
    val orderedMatrixEntryIds = remember(roundProductRows, roundCustomers) {
        buildList {
            for (row in roundProductRows) {
                for ((userId, _) in roundCustomers) {
                    val entry = row.entriesByUserId[userId]
                    if (entry != null) {
                        add(entry.id)
                    }
                }
            }
        }
    }
    val priceProductIds = remember(roundProductRows) {
        roundProductRows.map { it.productId }
    }

    val horizontalScrollState = rememberScrollState()
    val verticalScrollState = rememberScrollState()
    var showReopenExportedConfirmDialog by remember(round.id, round.status) { mutableStateOf(false) }

    if (showReopenExportedConfirmDialog) {
        ConfirmationDialog(
            title = strings.reopenRoundBtn,
            message = strings.buyerReopenExportedWarning,
            confirmText = strings.reopenRoundBtn,
            onConfirm = {
                showReopenExportedConfirmDialog = false
                onReopenRound()
            },
            onDismiss = { showReopenExportedConfirmDialog = false }
        )
    }

    var focusedCell by remember(round.id, round.status) { mutableStateOf<FocusedMatrixCell?>(null) }

    fun isWeightCell(cell: FocusedMatrixCell): Boolean {
        val unit = cell.unitName.trim().lowercase()
        return cell.allowDecimals || unit in setOf("kg", "g", "gr", "gram", "grams", "gramas", "grama")
    }

    fun canApplyScaleToFocusedCell(): Boolean {
        val cell = focusedCell ?: return false
        val reading = scaleState?.reading ?: return false
        return scaleState.config.enabled &&
            scaleState.connectionStatus == ScaleConnectionStatus.CONNECTED &&
            entries.any { it.id == cell.entryId } &&
            isWeightCell(cell) &&
            reading.grams > 0L &&
            (reading.status == ScaleReadingStatus.OK || reading.status == ScaleReadingStatus.UNSTABLE)
    }

    fun applyScaleToFocusedCell() {
        val cell = focusedCell ?: return
        val reading = scaleState?.reading ?: return
        if (!canApplyScaleToFocusedCell()) return
        val formatted = Prix3ProtocolParser.formatGramsForVeggieUnit(
            grams = reading.grams,
            unitName = cell.unitName,
            allowDecimals = cell.allowDecimals,
            decimalSeparator = Formatting.decimalSeparator(currentLanguage)
        )
        onUpdateActualQuantity(cell.entryId, formatted)
        try {
            cell.nextFocusRequester?.requestFocus()
        } catch (_: Exception) {
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .onPreviewKeyEvent { keyEvent ->
                if (keyEvent.type == KeyEventType.KeyDown &&
                    keyEvent.key == Key.F10 &&
                    scaleState?.config?.enabled == true
                ) {
                    applyScaleToFocusedCell()
                    true
                } else {
                    false
                }
            }
    ) {
        val isCompactHeight = isMaximized || maxHeight < 560.dp
        val metrics = matrixLayoutMetrics(isCompactHeight)
        val matrixSectionSpacing = if (isCompactHeight) 6.dp else 10.dp

        val renderScaleStatusBar: @Composable () -> Unit = {
            val activeCell = focusedCell
            val isCellWeightReady = activeCell != null &&
                entries.any { it.id == activeCell.entryId } &&
                isWeightCell(activeCell)
            val matrixHintText = when {
                activeCell == null || entries.none { it.id == activeCell.entryId } -> strings.scaleSelectCellHint
                !isWeightCell(activeCell) -> strings.scaleNonWeightCellHint
                else -> null
            }
            ScaleStatusBar(
                scaleState = scaleState,
                actionLabel = strings.scaleUseMatrixBtn,
                actionEnabled = canApplyScaleToFocusedCell(),
                onActionClick = { applyScaleToFocusedCell() },
                hintText = matrixHintText,
                isInputActive = isCellWeightReady,
                compact = true
            )
        }

        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(matrixSectionSpacing)
        ) {
        // 1. Round Lifecycle & PDF Export Header Card
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(if (allowCollapseSettingsCard && showRoundSettings) 6.dp else 0.dp)
        ) {
            AnimatedVisibility(
                visible = !allowCollapseSettingsCard || showRoundSettings,
                enter = expandVertically(animationSpec = tween(durationMillis = 260, easing = FastOutSlowInEasing)) +
                    fadeIn(animationSpec = tween(durationMillis = 200)),
                exit = shrinkVertically(animationSpec = tween(durationMillis = 260, easing = FastOutSlowInEasing)) +
                    fadeOut(animationSpec = tween(durationMillis = 160))
            ) {
                Surface(
            shape = RoundedCornerShape(12.dp),
            color = SurfaceWhite,
            border = CardDefaults.outlinedCardBorder().copy(brush = androidx.compose.ui.graphics.SolidColor(DividerBorder)),
            shadowElevation = 1.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(if (isCompactHeight) 12.dp else 16.dp),
                verticalArrangement = Arrangement.spacedBy(if (isCompactHeight) 8.dp else 12.dp)
            ) {
                val roundTitleBlock: @Composable (Modifier) -> Unit = { titleModifier ->
                    Row(
                        modifier = titleModifier,
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Eco,
                            contentDescription = null,
                            tint = ColorSuccessEmerald,
                            modifier = Modifier.size(22.dp)
                        )
                        Column {
                            @OptIn(ExperimentalLayoutApi::class)
                            FlowRow(
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                itemVerticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = strings.weekOfYearLabel(isoWeek.weekOfYear, isoWeek.isoYear),
                                    fontSize = 17.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = PrimaryNavy
                                )
                                AdminStatusBadge(
                                    text = when (round.status) {
                                        VeggieRoundStatus.OPEN -> strings.roundStatusOpen
                                        VeggieRoundStatus.CLOSED -> strings.roundStatusClosed
                                        VeggieRoundStatus.SETTLED -> strings.roundStatusSettled
                                    },
                                    type = when (round.status) {
                                        VeggieRoundStatus.OPEN -> AdminBadgeType.SUCCESS
                                        VeggieRoundStatus.CLOSED -> AdminBadgeType.WARNING
                                        VeggieRoundStatus.SETTLED -> AdminBadgeType.NAVY
                                    }
                                )
                                if (hasUnsavedChanges) {
                                    AdminStatusBadge(
                                        text = strings.unsavedChangesBadge,
                                        type = AdminBadgeType.WARNING
                                    )
                                }
                            }
                            Text(
                                text = Formatting.formatTimestamp(round.openedAt),
                                fontSize = 12.sp,
                                color = TextSecondaryMuted
                            )
                        }
                    }
                }

                val roundActionsRow: @Composable (Modifier) -> Unit = { actionsModifier ->
                    HorizontalScrollableRow(
                        modifier = actionsModifier,
                        fillAvailableWidth = true,
                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedButton(
                            onClick = { showAddEntryDialog = true },
                            shape = RoundedCornerShape(8.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                        ) {
                            Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(16.dp), tint = PrimaryNavy)
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(strings.addOrEditOrderBtn, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = PrimaryNavy, maxLines = 1, softWrap = false)
                        }

                        when (round.status) {
                            VeggieRoundStatus.OPEN -> {
                                if (entries.isEmpty()) {
                                    if (onDeleteRound != null) {
                                        OutlinedButton(
                                            onClick = { showConfirmDeleteRound = true },
                                            enabled = !isSaving,
                                            colors = ButtonDefaults.outlinedButtonColors(contentColor = ColorDangerCrimson),
                                            border = BorderStroke(1.dp, ColorDangerCrimson.copy(alpha = 0.5f)),
                                            shape = RoundedCornerShape(8.dp)
                                        ) {
                                            Icon(Icons.Default.DeleteOutline, contentDescription = null, modifier = Modifier.size(16.dp), tint = ColorDangerCrimson)
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text(strings.deleteRoundBtn, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = ColorDangerCrimson, maxLines = 1, softWrap = false)
                                        }
                                    }
                                } else {
                                    if (onResetChanges != null) {
                                        MatrixDraftActionButton(
                                            label = strings.resetChangesBtn,
                                            icon = Icons.Default.Restore,
                                            enabled = hasUnsavedChanges && !isSaving,
                                            activeColor = ColorDangerCrimson,
                                            onClick = { showConfirmResetChanges = true }
                                        )
                                    }

                                    MatrixDraftActionButton(
                                        label = strings.saveChangesBtn,
                                        icon = Icons.Default.Save,
                                        enabled = hasUnsavedChanges && !isSaving,
                                        activeColor = AccentNavy,
                                        onClick = { onSaveDraft(null) }
                                    )

                                    Button(
                                        onClick = { showConfirmCloseRound = true },
                                        enabled = !isSaving,
                                        colors = ButtonDefaults.buttonColors(containerColor = ColorWarningAmber),
                                        shape = RoundedCornerShape(8.dp)
                                    ) {
                                        Icon(Icons.Default.Lock, contentDescription = null, modifier = Modifier.size(16.dp), tint = SurfaceWhite)
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(strings.closeRoundBtn, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = SurfaceWhite, maxLines = 1, softWrap = false)
                                    }
                                }
                            }

                            VeggieRoundStatus.CLOSED -> {
                                if (entries.isNotEmpty()) {
                                    if (onResetChanges != null) {
                                        MatrixDraftActionButton(
                                            label = strings.resetChangesBtn,
                                            icon = Icons.Default.Restore,
                                            enabled = hasUnsavedChanges && !isSaving,
                                            activeColor = ColorDangerCrimson,
                                            onClick = { showConfirmResetChanges = true }
                                        )
                                    }

                                    MatrixDraftActionButton(
                                        label = strings.saveDraftBtn,
                                        icon = Icons.Default.Save,
                                        enabled = hasUnsavedChanges && !isSaving,
                                        activeColor = AccentNavy,
                                        onClick = { onSaveDraft(null) }
                                    )
                                }

                                OutlinedButton(
                                    onClick = {
                                        if (round.buyerPortalPdfExportedAt != null || round.buyerPdfExportedAt != null) {
                                            showReopenExportedConfirmDialog = true
                                        } else {
                                            onReopenRound()
                                        }
                                    },
                                    enabled = !isSaving && canReopenRound,
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    val reopenTint = if (canReopenRound) PrimaryNavy else TextSecondaryMuted
                                    Icon(Icons.Default.LockOpen, contentDescription = null, modifier = Modifier.size(16.dp), tint = reopenTint)
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(strings.reopenRoundBtn, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = reopenTint, maxLines = 1, softWrap = false)
                                }

                                if (entries.isEmpty()) {
                                    if (onDeleteRound != null) {
                                        OutlinedButton(
                                            onClick = { showConfirmDeleteRound = true },
                                            enabled = !isSaving,
                                            colors = ButtonDefaults.outlinedButtonColors(contentColor = ColorDangerCrimson),
                                            border = BorderStroke(1.dp, ColorDangerCrimson.copy(alpha = 0.5f)),
                                            shape = RoundedCornerShape(8.dp)
                                        ) {
                                            Icon(Icons.Default.DeleteOutline, contentDescription = null, modifier = Modifier.size(16.dp), tint = ColorDangerCrimson)
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text(strings.deleteRoundBtn, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = ColorDangerCrimson, maxLines = 1, softWrap = false)
                                        }
                                    }
                                } else {
                                    Button(
                                        onClick = { showConfirmSettle = true },
                                        enabled = !isSaving,
                                        colors = ButtonDefaults.buttonColors(containerColor = ColorSuccessEmerald),
                                        shape = RoundedCornerShape(8.dp)
                                    ) {
                                        Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp), tint = SurfaceWhite)
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(strings.settleAndChargeBtn, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = SurfaceWhite, maxLines = 1, softWrap = false)
                                    }
                                }
                            }

                            VeggieRoundStatus.SETTLED -> {
                                if (onResetChanges != null) {
                                    MatrixDraftActionButton(
                                        label = strings.resetChangesBtn,
                                        icon = Icons.Default.Restore,
                                        enabled = hasUnsavedChanges && !isSaving,
                                        activeColor = ColorDangerCrimson,
                                        onClick = { showConfirmResetChanges = true }
                                    )
                                }

                                Button(
                                    onClick = { showConfirmSettle = true },
                                    enabled = !isSaving && entries.isNotEmpty(),
                                    colors = ButtonDefaults.buttonColors(containerColor = AccentNavy),
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(16.dp), tint = SurfaceWhite)
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(strings.updateSettledRoundBtn, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = SurfaceWhite, maxLines = 1, softWrap = false)
                                }
                            }
                        }
                    }
                }

                if (this@BoxWithConstraints.maxWidth < 680.dp) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        roundTitleBlock(Modifier.fillMaxWidth())
                        roundActionsRow(Modifier.fillMaxWidth())
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        roundTitleBlock(Modifier)
                        roundActionsRow(Modifier.weight(1f))
                    }
                }

                HorizontalDivider(color = DividerBorder)

                // Fees & Transporter Row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.Bottom
                ) {
                    AdminLabeledField(
                        label = strings.buyerOperationFeeLabel,
                        value = draftBuyerFeeInput,
                        onValueChange = onUpdateBuyerFee,
                        placeholder = "0",
                        modifier = Modifier.weight(1f)
                    )

                    AdminLabeledField(
                        label = strings.transportFeeLabel,
                        value = draftTransportFeeInput,
                        onValueChange = onUpdateTransportFee,
                        placeholder = "0",
                        modifier = Modifier.weight(1f)
                    )

                    // Transporter Selector
                    Column(modifier = Modifier.weight(1.4f)) {
                        Text(
                            text = strings.transporterLabel,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = PrimaryNavy
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Box {
                            val selectedTransporterName = (allUsersById[draftTransporterUserId]
                                ?: users.find { it.id == draftTransporterUserId })?.name
                                ?: strings.transporterExternal
                            OutlinedButton(
                                onClick = { transporterDropdownExpanded = true },
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.fillMaxWidth().height(56.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(
                                            imageVector = if (draftTransporterUserId == null) Icons.Default.LocalShipping else Icons.Default.Person,
                                            contentDescription = null,
                                            tint = PrimaryNavy,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Text(
                                            text = selectedTransporterName,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = PrimaryNavy,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Icon(Icons.Default.ArrowDropDown, contentDescription = null, tint = PrimaryNavy)
                                }
                            }

                            DropdownMenu(
                                expanded = transporterDropdownExpanded,
                                onDismissRequest = { transporterDropdownExpanded = false },
                                modifier = Modifier.heightIn(max = 320.dp)
                            ) {
                                DropdownMenuItem(
                                    text = { Text(strings.transporterExternal, fontWeight = FontWeight.Bold) },
                                    onClick = {
                                        onUpdateTransporterUser(null)
                                        transporterDropdownExpanded = false
                                    }
                                )
                                HorizontalDivider(color = DividerBorder)
                                users.forEach { user ->
                                    DropdownMenuItem(
                                        text = { Text(user.name) },
                                        onClick = {
                                            onUpdateTransporterUser(user.id)
                                            transporterDropdownExpanded = false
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

            if (allowCollapseSettingsCard) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier.weight(1f),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        val showScale = scaleState != null && scaleState.config.enabled && entries.isNotEmpty()
                        val showRoundPill = isMaximized && !showRoundSettings
                        if (showScale || showRoundPill) {
                            HorizontalScrollableRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (showRoundPill) {
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = SurfaceWhite,
                                        border = BorderStroke(1.dp, DividerBorder)
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Text(
                                                text = "W${isoWeek.weekOfYear} · ${isoWeek.isoYear}",
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = PrimaryNavy,
                                                maxLines = 1,
                                                softWrap = false
                                            )
                                            AdminStatusBadge(
                                                text = when (round.status) {
                                                    VeggieRoundStatus.OPEN -> strings.roundStatusOpen
                                                    VeggieRoundStatus.CLOSED -> strings.roundStatusClosed
                                                    VeggieRoundStatus.SETTLED -> strings.roundStatusSettled
                                                },
                                                type = when (round.status) {
                                                    VeggieRoundStatus.OPEN -> AdminBadgeType.SUCCESS
                                                    VeggieRoundStatus.CLOSED -> AdminBadgeType.WARNING
                                                    VeggieRoundStatus.SETTLED -> AdminBadgeType.NAVY
                                                }
                                            )
                                            if (hasUnsavedChanges) {
                                                AdminStatusBadge(
                                                    text = strings.unsavedChangesBadge,
                                                    type = AdminBadgeType.WARNING
                                                )
                                            }
                                        }
                                    }
                                }

                                if (showScale) {
                                    renderScaleStatusBar()
                                }
                            }
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Surface(
                            onClick = { showRoundSettings = !showRoundSettings },
                            shape = RoundedCornerShape(6.dp),
                            color = SurfaceWhite,
                            border = BorderStroke(1.dp, DividerBorder),
                            shadowElevation = 1.dp,
                            modifier = Modifier.size(width = 48.dp, height = 22.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = if (showRoundSettings) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                                    contentDescription = if (showRoundSettings) strings.hideRoundSettingsBtn else strings.showRoundSettingsBtn,
                                    tint = PrimaryNavy,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }

                        if (handleToggleMaximize != null) {
                            Surface(
                                onClick = handleToggleMaximize,
                                shape = RoundedCornerShape(6.dp),
                                color = if (isMaximized) AccentNavy else SurfaceWhite,
                                border = BorderStroke(1.dp, if (isMaximized) AccentNavy else DividerBorder),
                                shadowElevation = 1.dp,
                                modifier = Modifier.size(width = 34.dp, height = 22.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = if (isMaximized) Icons.Default.CloseFullscreen else Icons.Default.OpenInFull,
                                        contentDescription = if (isMaximized) strings.restoreMatrixBtn else strings.maximizeMatrixBtn,
                                        tint = if (isMaximized) SurfaceWhite else PrimaryNavy,
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                            }
                        }
                    }

                    Box(
                        modifier = Modifier.weight(1f),
                        contentAlignment = Alignment.CenterEnd
                    ) {
                        androidx.compose.animation.AnimatedVisibility(
                            visible = !showRoundSettings && entries.isNotEmpty(),
                            enter = fadeIn(animationSpec = tween(durationMillis = 180)),
                            exit = fadeOut(animationSpec = tween(durationMillis = 120))
                        ) {
                            HorizontalScrollableRow(
                                fillAvailableWidth = true,
                                horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.End),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (onResetChanges != null) {
                                    MatrixCompactDraftActionButton(
                                        label = strings.resetChangesBtn,
                                        icon = Icons.Default.Restore,
                                        enabled = hasUnsavedChanges && !isSaving,
                                        activeColor = ColorDangerCrimson,
                                        onClick = { showConfirmResetChanges = true }
                                    )
                                }

                                when (round.status) {
                                    VeggieRoundStatus.OPEN -> {
                                        MatrixCompactDraftActionButton(
                                            label = strings.saveChangesBtn,
                                            icon = Icons.Default.Save,
                                            enabled = hasUnsavedChanges && !isSaving,
                                            activeColor = AccentNavy,
                                            onClick = { onSaveDraft(null) }
                                        )
                                    }
                                    VeggieRoundStatus.CLOSED -> {
                                        MatrixCompactDraftActionButton(
                                            label = strings.saveDraftBtn,
                                            icon = Icons.Default.Save,
                                            enabled = hasUnsavedChanges && !isSaving,
                                            activeColor = AccentNavy,
                                            onClick = { onSaveDraft(null) }
                                        )
                                    }
                                    VeggieRoundStatus.SETTLED -> {
                                        MatrixCompactDraftActionButton(
                                            label = strings.updateSettledRoundBtn,
                                            icon = Icons.Default.Edit,
                                            enabled = !isSaving,
                                            activeColor = AccentNavy,
                                            onClick = { showConfirmSettle = true }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        if (!allowCollapseSettingsCard && scaleState != null && scaleState.config.enabled && entries.isNotEmpty()) {
            renderScaleStatusBar()
        }

        // 2. 2D Settlement Matrix Table
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = SurfaceWhite,
            border = CardDefaults.outlinedCardBorder().copy(brush = androidx.compose.ui.graphics.SolidColor(DividerBorder)),
            shadowElevation = 1.dp,
            modifier = Modifier.weight(1f).fillMaxWidth()
        ) {
            if (roundProductRows.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(strings.noMatchingProducts, color = TextSecondaryMuted, fontSize = 14.sp)
                }
            } else {
                Column(modifier = Modifier.fillMaxSize()) {
                    // Matrix Table Header
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp))
                            .background(PrimaryNavy)
                            .padding(vertical = 4.dp, horizontal = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // 1. Fixed Product Name Header
                        Box(
                            modifier = Modifier.width(COL_PRODUCT_WIDTH).height(metrics.headerHeight),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            Text(
                                text = strings.veggieProductNameLabel,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = SurfaceWhite
                            )
                        }

                        // 2. Middle Scrollable Customer Headers (90° Rotated Names)
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .draggableHorizontalScroll(horizontalScrollState)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                roundCustomers.forEach { (_, customerName) ->
                                    Box(
                                        modifier = Modifier
                                            .width(COL_CUSTOMER_WIDTH)
                                            .height(metrics.headerHeight)
                                            .padding(horizontal = 2.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = Formatting.formatShortName(
                                                customerName,
                                                maxChars = if (isCompactHeight) 10 else 14
                                            ),
                                            fontSize = if (isCompactHeight) 10.sp else 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = SurfaceWhite,
                                            maxLines = 1,
                                            softWrap = false,
                                            modifier = Modifier
                                                .wrapContentSize(unbounded = true)
                                                .graphicsLayer { rotationZ = -90f }
                                        )
                                    }
                                }
                            }
                        }

                        // 3. Separator Button between the two lists
                        Box(
                            modifier = Modifier
                                .width(COL_DIVIDER_WIDTH)
                                .height(metrics.headerHeight),
                            contentAlignment = Alignment.Center
                        ) {
                            Surface(
                                onClick = { showBuyerOverview = !showBuyerOverview },
                                shape = RoundedCornerShape(6.dp),
                                color = SurfaceWhite.copy(alpha = 0.2f),
                                border = BorderStroke(1.dp, SurfaceWhite.copy(alpha = 0.45f)),
                                modifier = Modifier.size(width = 22.dp, height = 36.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = if (showBuyerOverview) Icons.Default.ChevronRight else Icons.Default.ChevronLeft,
                                        contentDescription = if (showBuyerOverview) strings.hideBuyerOverviewBtn else strings.showBuyerOverviewBtn,
                                        tint = SurfaceWhite,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }

                        // 4. Animated Buyer Overview Headers
                        if (animatedOverviewWidth > 0.dp) {
                            Box(
                                modifier = Modifier
                                    .width(animatedOverviewWidth)
                                    .clipToBounds()
                            ) {
                                Row(
                                    modifier = Modifier.width(OVERVIEW_TOTAL_WIDTH),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    MatrixHeaderCell("${strings.colOrderedQty} /\n${strings.colActualQty}", COL_TOTAL_QTY_WIDTH, TextAlign.Center)
                                    MatrixHeaderCell(strings.colMarketUnitPrice, COL_MARKET_PRICE_WIDTH, TextAlign.Center)
                                    MatrixHeaderCell(strings.colTotalSpent, COL_TOTAL_SPENT_WIDTH, TextAlign.Center)
                                    MatrixHeaderCell(strings.colEffectivePrice, COL_EFFECTIVE_PRICE_WIDTH, TextAlign.End)
                                    Spacer(modifier = Modifier.width(COL_SCROLLBAR_GUTTER))
                                }
                            }
                        }
                    }

                    // Scrollable Product Rows
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalScroll(verticalScrollState)
                        ) {
                            roundProductRows.forEach { rowInfo ->
                                key(rowInfo.productId) {
                            val productSettlement = previewProductSettlementMap[rowInfo.productId]
                            val totalOrderedScaled = rowInfo.entriesByUserId.values.sumOf { it.orderedQuantityScaled }
                            val formattedTotalOrdered = VeggieQuantityScaling.formatScaledQuantity(
                                totalOrderedScaled,
                                rowInfo.allowDecimals
                            )
                            val totalDeliveredScaled = rowInfo.entriesByUserId.values.sumOf { entry ->
                                previewEntryMap[entry.id]?.deliveredQuantityScaled ?: entry.deliveredQuantityScaled
                            }
                            val formattedTotalDelivered = VeggieQuantityScaling.formatScaledQuantity(
                                totalDeliveredScaled,
                                rowInfo.deliveryAllowDecimals
                            )
                            val effectiveUnitPrice = VeggieSettlementCalculator.calculateEffectiveUnitPrice(
                                totalSpentCents = productSettlement?.totalSpentCents ?: 0L,
                                totalDeliveredQtyScaled = totalDeliveredScaled
                            )

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .border(0.5.dp, DividerBorder)
                                    .background(SurfaceWhite)
                                    .padding(vertical = metrics.rowVerticalPadding, horizontal = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                // 1. Product Name & Unit (Fixed Left)
                                Column(
                                    modifier = Modifier.width(COL_PRODUCT_WIDTH).padding(end = 8.dp),
                                    verticalArrangement = Arrangement.spacedBy(metrics.cellVerticalSpacing)
                                ) {
                                    Text(
                                        text = rowInfo.productName,
                                        fontSize = metrics.productNameFontSize,
                                        fontWeight = FontWeight.Bold,
                                        color = PrimaryNavy,
                                        maxLines = metrics.productNameMaxLines,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (rowInfo.deliveryUnitName != rowInfo.unitName) {
                                        DualUnitBadge(
                                            orderUnitName = rowInfo.unitName,
                                            deliveryUnitName = rowInfo.deliveryUnitName
                                        )
                                    } else {
                                        AdminStatusBadge(
                                            text = rowInfo.unitName,
                                            type = if (rowInfo.deliveryAllowDecimals) AdminBadgeType.SUCCESS else AdminBadgeType.NAVY
                                        )
                                    }
                                }

                                // 2. Customer Cells (Middle Horizontally Scrolled)
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .draggableHorizontalScroll(horizontalScrollState)
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        roundCustomers.forEach { (userId, _) ->
                                            val entry = rowInfo.entriesByUserId[userId]
                                            Box(
                                                modifier = Modifier
                                                    .width(COL_CUSTOMER_WIDTH)
                                                    .padding(horizontal = 3.dp),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                if (entry == null) {
                                                    Text("—", color = TextSecondaryMuted, fontSize = 13.sp)
                                                } else {
                                                    val orderedFormatted = VeggieQuantityScaling.formatScaledQuantity(
                                                        entry.orderedQuantityScaled,
                                                        entry.allowDecimalsSnapshot
                                                    )
                                                    val draftQtyStr = draftActualQuantities[entry.id] ?: run {
                                                        if (entry.actualQuantityScaled != null) {
                                                            VeggieQuantityScaling.formatScaledQuantity(
                                                                entry.actualQuantityScaled,
                                                                rowInfo.deliveryAllowDecimals
                                                            )
                                                        } else {
                                                            orderedFormatted
                                                        }
                                                    }
                                                    val previewEntry = previewEntryMap[entry.id]
                                                    val shareCents = previewEntry?.finalItemTotalCents ?: 0L

                                                    val entryIdx = orderedMatrixEntryIds.indexOf(entry.id)
                                                    val prevReq = if (entryIdx > 0) matrixFocusRequesters[orderedMatrixEntryIds[entryIdx - 1]] else null
                                                    val nextReq = if (entryIdx in 0 until orderedMatrixEntryIds.size - 1) matrixFocusRequesters[orderedMatrixEntryIds[entryIdx + 1]] else null

                                                    Column(
                                                        horizontalAlignment = Alignment.CenterHorizontally,
                                                        verticalArrangement = Arrangement.spacedBy(metrics.cellVerticalSpacing)
                                                    ) {
                                                        Text(
                                                            text = "$orderedFormatted ${rowInfo.unitName}",
                                                            fontSize = metrics.microLabelFontSize,
                                                            fontWeight = FontWeight.SemiBold,
                                                            color = TextSecondaryMuted,
                                                            maxLines = 1
                                                        )
                                                        val isDifferentFromOrdered = isDeliveredDifferentFromOrdered(
                                                            draftQtyStr = draftQtyStr,
                                                            orderedQuantityScaled = entry.orderedQuantityScaled,
                                                            deliveryAllowDecimals = rowInfo.deliveryAllowDecimals
                                                        )
                                                        MatrixNumberInputField(
                                                            value = draftQtyStr,
                                                            onValueChange = { onUpdateActualQuantity(entry.id, it) },
                                                            allowDecimals = rowInfo.deliveryAllowDecimals,
                                                            isBold = true,
                                                            isHighlighted = isDifferentFromOrdered,
                                                            fontSize = metrics.inputFontSize,
                                                            focusRequester = matrixFocusRequesters[entry.id],
                                                            prevFocusRequester = prevReq,
                                                            nextFocusRequester = nextReq,
                                                            onFocused = {
                                                                focusedCell = FocusedMatrixCell(
                                                                    entryId = entry.id,
                                                                    unitName = rowInfo.deliveryUnitName,
                                                                    allowDecimals = rowInfo.deliveryAllowDecimals,
                                                                    nextFocusRequester = nextReq
                                                                )
                                                            },
                                                            modifier = Modifier.fillMaxWidth().height(metrics.inputHeight)
                                                        )
                                                        Text(
                                                            text = Formatting.formatBrl(shareCents),
                                                            fontSize = metrics.microLabelFontSize,
                                                            fontWeight = FontWeight.Bold,
                                                            color = if (shareCents > 0L) AccentNavy else TextSecondaryMuted,
                                                            maxLines = 1
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }

                                // 3. Vertical Divider Line between lists
                                Box(
                                    modifier = Modifier
                                        .width(COL_DIVIDER_WIDTH)
                                        .height(metrics.rowDividerHeight),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (showBuyerOverview || animatedOverviewWidth > 0.dp) {
                                        Box(
                                            modifier = Modifier
                                                .width(1.5.dp)
                                                .fillMaxHeight()
                                                .background(PrimaryNavy.copy(alpha = 0.15f))
                                        )
                                    }
                                }

                                // 4. Animated Overview Cells
                                if (animatedOverviewWidth > 0.dp) {
                                    Box(
                                        modifier = Modifier
                                            .width(animatedOverviewWidth)
                                            .clipToBounds()
                                    ) {
                                        Column(
                                            modifier = Modifier.width(OVERVIEW_TOTAL_WIDTH),
                                            verticalArrangement = Arrangement.spacedBy(metrics.cellVerticalSpacing)
                                        ) {
                                            // Top row: Total Ordered Qty directly over Column 1
                                            Row(
                                                modifier = Modifier.width(OVERVIEW_TOTAL_WIDTH),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Box(
                                                    modifier = Modifier.width(COL_TOTAL_QTY_WIDTH).padding(horizontal = 4.dp),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Text(
                                                        text = "$formattedTotalOrdered ${rowInfo.unitName}",
                                                        fontSize = metrics.microLabelFontSize,
                                                        fontWeight = FontWeight.SemiBold,
                                                        color = TextSecondaryMuted,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                                val savedCatalogPrice = products.firstOrNull { it.id == rowInfo.productId }?.estimatedPriceCents
                                                Box(
                                                    modifier = Modifier.width(COL_MARKET_PRICE_WIDTH).padding(horizontal = 4.dp),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    if (savedCatalogPrice != null && savedCatalogPrice > 0L) {
                                                        Text(
                                                            text = Formatting.formatBrl(savedCatalogPrice),
                                                            fontSize = metrics.microLabelFontSize,
                                                            fontWeight = FontWeight.SemiBold,
                                                            color = TextSecondaryMuted,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                    }
                                                }
                                                Spacer(modifier = Modifier.width(COL_TOTAL_SPENT_WIDTH + COL_EFFECTIVE_PRICE_WIDTH + COL_SCROLLBAR_GUTTER))
                                            }

                                            val draftPriceCents = draftMarketPrices[rowInfo.productId]
                                                ?.takeIf { it.isNotBlank() }
                                                ?.let { de.joelneumann.lojinha.ui.viewmodel.admin.AdminVeggieViewModel.parseBrlInputToCents(it) }
                                            val draftSpentCents = draftTotalSpent[rowInfo.productId]
                                                ?.takeIf { it.isNotBlank() }
                                                ?.let { de.joelneumann.lojinha.ui.viewmodel.admin.AdminVeggieViewModel.parseBrlInputToCents(it) }
                                            val priceMismatch = VeggieSettlementCalculator.detectPriceTotalMismatch(
                                                unitPriceCents = draftPriceCents,
                                                totalSpentCents = draftSpentCents,
                                                totalQtyScaled = totalDeliveredScaled
                                            )

                                            // Middle row: Delivered, Market Price input, Total Spent input, Effective Price
                                            Row(
                                                modifier = Modifier.width(OVERVIEW_TOTAL_WIDTH).height(metrics.inputHeight),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                // Delivered Qty
                                                Box(
                                                    modifier = Modifier.width(COL_TOTAL_QTY_WIDTH).padding(horizontal = 4.dp),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Text(
                                                        text = "$formattedTotalDelivered ${rowInfo.deliveryUnitName}",
                                                        fontSize = metrics.inputFontSize,
                                                        fontWeight = FontWeight.Bold,
                                                        color = PrimaryNavy,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }

                                                val highlightZeroPrice = shouldHighlightMissingPrice(
                                                    roundStatus = round.status,
                                                    marketPriceInput = draftMarketPrices[rowInfo.productId],
                                                    totalSpentInput = draftTotalSpent[rowInfo.productId]
                                                )

                                                // Market Unit Price Input
                                                Box(
                                                    modifier = Modifier.width(COL_MARKET_PRICE_WIDTH).padding(horizontal = 4.dp),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    val pIdx = priceProductIds.indexOf(rowInfo.productId)
                                                    val prevPriceReq = if (pIdx > 0) priceFocusRequesters[priceProductIds[pIdx - 1]] else null
                                                    val nextPriceReq = if (pIdx in 0 until priceProductIds.size - 1) {
                                                        priceFocusRequesters[priceProductIds[pIdx + 1]]
                                                    } else {
                                                        spentFocusRequesters[priceProductIds.firstOrNull()]
                                                    }

                                                    MatrixNumberInputField(
                                                        value = draftMarketPrices[rowInfo.productId] ?: "",
                                                        onValueChange = { onUpdateMarketUnitPrice(rowInfo.productId, it) },
                                                        placeholder = "0,00",
                                                        isHighlighted = highlightZeroPrice,
                                                        highlightColor = ColorWarningAmber,
                                                        fontSize = metrics.inputFontSize,
                                                        focusRequester = priceFocusRequesters[rowInfo.productId],
                                                        prevFocusRequester = prevPriceReq,
                                                        nextFocusRequester = nextPriceReq,
                                                        modifier = Modifier.fillMaxWidth().height(metrics.inputHeight)
                                                    )
                                                }

                                                // Total Spent Input (Authoritative)
                                                Box(
                                                    modifier = Modifier.width(COL_TOTAL_SPENT_WIDTH).padding(horizontal = 4.dp),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    val pIdx = priceProductIds.indexOf(rowInfo.productId)
                                                    val prevSpentReq = if (pIdx > 0) {
                                                        spentFocusRequesters[priceProductIds[pIdx - 1]]
                                                    } else {
                                                        priceFocusRequesters[priceProductIds.lastOrNull()]
                                                    }
                                                    val nextSpentReq = if (pIdx in 0 until priceProductIds.size - 1) {
                                                        spentFocusRequesters[priceProductIds[pIdx + 1]]
                                                    } else {
                                                        null
                                                    }

                                                    MatrixNumberInputField(
                                                        value = draftTotalSpent[rowInfo.productId] ?: "",
                                                        onValueChange = { onUpdateTotalSpent(rowInfo.productId, it) },
                                                        placeholder = "0,00",
                                                        isBold = true,
                                                        isHighlighted = highlightZeroPrice,
                                                        highlightColor = ColorWarningAmber,
                                                        fontSize = metrics.inputFontSize,
                                                        focusRequester = spentFocusRequesters[rowInfo.productId],
                                                        prevFocusRequester = prevSpentReq,
                                                        nextFocusRequester = nextSpentReq,
                                                        modifier = Modifier.fillMaxWidth().height(metrics.inputHeight)
                                                    )
                                                }

                                                // Effective Unit Price (Read-Only)
                                                Box(
                                                    modifier = Modifier.width(COL_EFFECTIVE_PRICE_WIDTH).padding(horizontal = 4.dp),
                                                    contentAlignment = Alignment.CenterEnd
                                                ) {
                                                    Row(
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                                    ) {
                                                        if (priceMismatch != null) {
                                                            Icon(
                                                                imageVector = Icons.Default.Warning,
                                                                contentDescription = strings.adminPriceMismatchEffectiveFromTotal,
                                                                tint = ColorWarningAmber,
                                                                modifier = Modifier.size(14.dp)
                                                            )
                                                        }
                                                        Text(
                                                            text = if (effectiveUnitPrice > 0L) {
                                                                "${Formatting.formatBrl(effectiveUnitPrice)}/${rowInfo.deliveryUnitName}"
                                                            } else "—",
                                                            fontSize = 12.sp,
                                                            fontWeight = FontWeight.Bold,
                                                            color = when {
                                                                priceMismatch != null -> ColorWarningAmber
                                                                effectiveUnitPrice > 0L -> ColorSuccessEmerald
                                                                else -> TextSecondaryMuted
                                                            },
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                    }
                                                }

                                                Spacer(modifier = Modifier.width(COL_SCROLLBAR_GUTTER))
                                            }

                                            // Bottom row: mismatch warning label only when Total Spent overrides Unit Price
                                            if (priceMismatch != null) {
                                                Row(
                                                    modifier = Modifier.width(OVERVIEW_TOTAL_WIDTH).padding(end = COL_SCROLLBAR_GUTTER + 4.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.End
                                                ) {
                                                    Text(
                                                        text = strings.adminPriceMismatchEffectiveFromTotal,
                                                        fontSize = metrics.microLabelFontSize,
                                                        fontWeight = FontWeight.SemiBold,
                                                        color = ColorWarningAmber,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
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
                AppVerticalScrollbar(
                    scrollState = verticalScrollState,
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .fillMaxHeight()
                        .padding(end = 2.dp, top = 4.dp, bottom = 4.dp)
                )
            }

                    HorizontalDivider(thickness = 1.5.dp, color = PrimaryNavy.copy(alpha = 0.25f))

                    // Footer Row 1: Combined Fee Share per Customer
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(SurfaceContainerLight)
                            .padding(vertical = metrics.footerFeeVerticalPadding, horizontal = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = strings.veggieCombinedFeeLabel,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = PrimaryNavy,
                            modifier = Modifier.width(COL_PRODUCT_WIDTH)
                        )
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .draggableHorizontalScroll(horizontalScrollState)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                roundCustomers.forEach { (userId, _) ->
                                    val feeShare = previewCustomerSummaryMap[userId]?.combinedFeeShareCents ?: 0L
                                    Text(
                                        text = Formatting.formatBrl(feeShare),
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = TextSecondaryMuted,
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier.width(COL_CUSTOMER_WIDTH)
                                    )
                                }
                            }
                        }
                        // 3. Vertical Divider Line
                        Box(
                            modifier = Modifier
                                .width(COL_DIVIDER_WIDTH)
                                .height(metrics.footerDividerHeight),
                            contentAlignment = Alignment.Center
                        ) {
                            if (showBuyerOverview || animatedOverviewWidth > 0.dp) {
                                Box(
                                    modifier = Modifier
                                        .width(1.5.dp)
                                        .fillMaxHeight()
                                        .background(PrimaryNavy.copy(alpha = 0.15f))
                                )
                            }
                        }

                        // 4. Animated Overview Fee Share
                        if (animatedOverviewWidth > 0.dp) {
                            Box(
                                modifier = Modifier
                                    .width(animatedOverviewWidth)
                                    .clipToBounds()
                            ) {
                                Row(
                                    modifier = Modifier.width(OVERVIEW_TOTAL_WIDTH),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Spacer(modifier = Modifier.width(COL_TOTAL_QTY_WIDTH + COL_MARKET_PRICE_WIDTH))
                                    Text(
                                        text = Formatting.formatBrl(livePreview?.combinedFeeCents ?: 0L),
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = PrimaryNavy,
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier.width(COL_TOTAL_SPENT_WIDTH)
                                    )
                                    Spacer(modifier = Modifier.width(COL_EFFECTIVE_PRICE_WIDTH + COL_SCROLLBAR_GUTTER))
                                }
                            }
                        }
                    }

                    // Footer Row 2: Grand Total per Customer
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(SurfaceContainerHighLight)
                            .padding(vertical = metrics.footerTotalVerticalPadding, horizontal = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = strings.veggieFinalTotalLabel,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = PrimaryNavy,
                            modifier = Modifier.width(COL_PRODUCT_WIDTH)
                        )
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .draggableHorizontalScroll(horizontalScrollState)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                roundCustomers.forEach { (userId, _) ->
                                    val grandTotal = previewCustomerSummaryMap[userId]?.grandTotalCents ?: 0L
                                    Text(
                                        text = Formatting.formatBrl(grandTotal),
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = AccentNavy,
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier.width(COL_CUSTOMER_WIDTH)
                                    )
                                }
                            }
                        }
                        // 3. Vertical Divider Line
                        Box(
                            modifier = Modifier
                                .width(COL_DIVIDER_WIDTH)
                                .height(metrics.footerDividerHeight),
                            contentAlignment = Alignment.Center
                        ) {
                            if (showBuyerOverview || animatedOverviewWidth > 0.dp) {
                                Box(
                                    modifier = Modifier
                                        .width(1.5.dp)
                                        .fillMaxHeight()
                                        .background(PrimaryNavy.copy(alpha = 0.15f))
                                )
                            }
                        }

                        // 4. Animated Overview Grand Total
                        if (animatedOverviewWidth > 0.dp) {
                            Box(
                                modifier = Modifier
                                    .width(animatedOverviewWidth)
                                    .clipToBounds()
                            ) {
                                Row(
                                    modifier = Modifier.width(OVERVIEW_TOTAL_WIDTH),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Spacer(modifier = Modifier.width(COL_TOTAL_QTY_WIDTH + COL_MARKET_PRICE_WIDTH))
                                    val totalAllCharged = (livePreview?.totalMarketProductsSpentCents ?: 0L) + (livePreview?.combinedFeeCents ?: 0L)
                                    Text(
                                        text = Formatting.formatBrl(totalAllCharged),
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = ColorSuccessEmerald,
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier.width(COL_TOTAL_SPENT_WIDTH)
                                    )
                                    Spacer(modifier = Modifier.width(COL_EFFECTIVE_PRICE_WIDTH + COL_SCROLLBAR_GUTTER))
                                }
                            }
                        }
                    }

                    // Horizontal Scrollbar at bottom of matrix table (visible only when overflowing)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Spacer(modifier = Modifier.width(COL_PRODUCT_WIDTH))
                        Box(modifier = Modifier.weight(1f)) {
                            AppHorizontalScrollbar(
                                scrollState = horizontalScrollState,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        Spacer(modifier = Modifier.width(COL_DIVIDER_WIDTH + animatedOverviewWidth))
                    }
                }
            }
        }
        }
    }

    if (showConfirmCloseRound) {
        ConfirmationDialog(
            title = strings.confirmCloseRoundTitle,
            message = strings.confirmCloseRoundMsg,
            confirmText = strings.closeRoundBtn,
            cancelText = strings.cancel,
            confirmButtonColor = ColorWarningAmber,
            onConfirm = {
                showConfirmCloseRound = false
                onCloseRound()
            },
            onDismiss = { showConfirmCloseRound = false }
        )
    }

    if (showConfirmResetChanges) {
        ConfirmationDialog(
            title = strings.confirmResetChangesTitle,
            message = strings.confirmResetChangesMsg,
            confirmText = strings.resetChangesBtn,
            cancelText = strings.cancel,
            confirmButtonColor = ColorDangerCrimson,
            onConfirm = {
                showConfirmResetChanges = false
                onResetChanges?.invoke()
            },
            onDismiss = { showConfirmResetChanges = false }
        )
    }

    if (showConfirmSettle) {
        val totalAllCharged = (livePreview?.totalMarketProductsSpentCents ?: 0L) + (livePreview?.combinedFeeCents ?: 0L)
        val participantCount = livePreview?.customerSummaries?.size ?: 0
        val isSettledCorrection = round.status == VeggieRoundStatus.SETTLED
        val missingPriceCount = roundProductRows.count { rowInfo ->
            isProductPriceMissingOrZero(
                marketPriceInput = draftMarketPrices[rowInfo.productId],
                totalSpentInput = draftTotalSpent[rowInfo.productId]
            )
        }
        val baseMessage = if (isSettledCorrection) {
            strings.confirmUpdateSettledRoundMsg(Formatting.formatBrl(totalAllCharged))
        } else {
            strings.confirmExecuteChargesMsg(participantCount, Formatting.formatBrl(totalAllCharged))
        }
        val fullMessage = if (missingPriceCount > 0) {
            "${strings.settleMissingPricesWarning(missingPriceCount)}\n\n$baseMessage"
        } else {
            baseMessage
        }
        ConfirmationDialog(
            title = if (isSettledCorrection) strings.updateSettledRoundBtn else strings.settleAndChargeBtn,
            message = fullMessage,
            confirmText = strings.confirm,
            cancelText = strings.cancel,
            confirmButtonColor = when {
                missingPriceCount > 0 -> ColorWarningAmber
                isSettledCorrection -> AccentNavy
                else -> ColorSuccessEmerald
            },
            onConfirm = {
                showConfirmSettle = false
                onExecuteSettlement()
            },
            onDismiss = { showConfirmSettle = false }
        )
    }

    if (showConfirmDeleteRound) {
        ConfirmationDialog(
            title = strings.confirmDeleteRoundTitle,
            message = strings.confirmDeleteRoundMsg,
            confirmText = strings.delete,
            cancelText = strings.cancel,
            confirmButtonColor = ColorDangerCrimson,
            onConfirm = {
                showConfirmDeleteRound = false
                onDeleteRound?.invoke()
            },
            onDismiss = { showConfirmDeleteRound = false }
        )
    }

    if (showAddEntryDialog) {
        AddOrEditVeggieOrderDialog(
            roundStatus = round.status,
            users = users,
            products = products.filter { !it.isDeleted && it.isActive },
            unitTypes = unitTypes,
            existingEntries = entries,
            onConfirm = { user, product, qtyInput, mode ->
                onAddAdminEntry(user, product, qtyInput, mode)
                showAddEntryDialog = false
            },
            onRemove = { user, product ->
                onRemoveAdminEntry?.invoke(user, product)
                showAddEntryDialog = false
            },
            onDismiss = { showAddEntryDialog = false }
        )
    }
}

private data class VeggieMatrixProductRowInfo(
    val productId: String,
    val productName: String,
    val unitName: String,
    val allowDecimals: Boolean,
    val deliveryUnitName: String,
    val deliveryAllowDecimals: Boolean,
    val entriesByUserId: Map<String, VeggieOrderEntry>
)

@Composable
private fun MatrixDraftActionButton(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    enabled: Boolean,
    activeColor: androidx.compose.ui.graphics.Color,
    onClick: () -> Unit
) {
    val contentColor = if (enabled) activeColor else TextSecondaryMuted.copy(alpha = 0.4f)
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(8.dp),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
        colors = ButtonDefaults.outlinedButtonColors(
            contentColor = if (enabled) activeColor else TextSecondaryMuted,
            disabledContentColor = TextSecondaryMuted.copy(alpha = 0.4f)
        ),
        border = BorderStroke(
            1.dp,
            if (enabled) activeColor.copy(alpha = 0.5f) else DividerBorder.copy(alpha = 0.6f)
        )
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            modifier = Modifier.size(16.dp),
            tint = contentColor
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = label,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            color = contentColor,
            maxLines = 1,
            softWrap = false
        )
    }
}

@Composable
private fun MatrixCompactDraftActionButton(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    enabled: Boolean,
    activeColor: androidx.compose.ui.graphics.Color,
    onClick: () -> Unit
) {
    val contentColor = if (enabled) activeColor else TextSecondaryMuted.copy(alpha = 0.45f)
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(6.dp),
        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
        modifier = Modifier.height(28.dp),
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = SurfaceWhite,
            contentColor = if (enabled) activeColor else TextSecondaryMuted,
            disabledContainerColor = SurfaceWhite,
            disabledContentColor = TextSecondaryMuted.copy(alpha = 0.45f)
        ),
        border = BorderStroke(
            1.dp,
            if (enabled) activeColor.copy(alpha = 0.55f) else DividerBorder.copy(alpha = 0.7f)
        )
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            modifier = Modifier.size(14.dp),
            tint = contentColor
        )
        Spacer(modifier = Modifier.width(4.dp))
        Text(
            text = label,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            color = contentColor,
            maxLines = 1,
            softWrap = false
        )
    }
}

@Composable
private fun MatrixHeaderCell(
    text: String,
    width: androidx.compose.ui.unit.Dp,
    textAlign: TextAlign
) {
    Text(
        text = text,
        fontSize = 12.sp,
        fontWeight = FontWeight.Bold,
        color = SurfaceWhite,
        textAlign = textAlign,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.width(width).padding(horizontal = 4.dp)
    )
}

private enum class OrderPickerType {
    USER,
    PRODUCT
}

@Composable
private fun <T> SearchableOrderPickerSection(
    label: String,
    selectedText: String,
    isExpanded: Boolean,
    onToggleExpand: () -> Unit,
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    searchPlaceholder: String,
    items: List<T>,
    itemKey: (T) -> String,
    emptyMessage: String,
    onSelectItem: (T) -> Unit,
    itemContent: @Composable RowScope.(T) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(label, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = PrimaryNavy)
        OutlinedButton(
            onClick = onToggleExpand,
            shape = RoundedCornerShape(8.dp),
            border = BorderStroke(
                width = if (isExpanded) 1.5.dp else 1.dp,
                color = if (isExpanded) AccentNavy else DividerBorder
            ),
            modifier = Modifier.fillMaxWidth().height(48.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = selectedText,
                    color = PrimaryNavy,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Icon(
                    imageVector = if (isExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                    contentDescription = null,
                    tint = PrimaryNavy
                )
            }
        }

        AnimatedVisibility(visible = isExpanded) {
            val searchFocusRequester = remember { FocusRequester() }
            val listState = rememberLazyListState()
            var highlightedIndex by remember(items, isExpanded) { mutableStateOf(0) }

            LaunchedEffect(isExpanded) {
                if (isExpanded) {
                    delay(50)
                    searchFocusRequester.requestFocus()
                }
            }
            LaunchedEffect(highlightedIndex, items.size) {
                if (items.isNotEmpty()) {
                    listState.animateScrollToItem(highlightedIndex.coerceIn(0, items.lastIndex))
                }
            }
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = SurfaceContainerLight,
                border = BorderStroke(1.dp, DividerBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = onSearchQueryChange,
                        placeholder = { Text(searchPlaceholder, fontSize = 13.sp, color = TextSecondaryMuted) },
                        leadingIcon = {
                            Icon(
                                Icons.Default.Search,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                                tint = TextSecondaryMuted
                            )
                        },
                        trailingIcon = {
                            if (searchQuery.isNotEmpty()) {
                                IconButton(
                                    onClick = { onSearchQueryChange("") },
                                    modifier = Modifier.size(28.dp)
                                ) {
                                    Icon(
                                        Icons.Default.Close,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp),
                                        tint = TextSecondaryMuted
                                    )
                                }
                            }
                        },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(
                            onDone = {
                                if (items.isNotEmpty()) {
                                    onSelectItem(items[highlightedIndex.coerceIn(0, items.lastIndex)])
                                }
                            }
                        ),
                        textStyle = LocalTextStyle.current.copy(fontSize = 13.sp, color = PrimaryNavy),
                        shape = RoundedCornerShape(8.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = SurfaceWhite,
                            unfocusedContainerColor = SurfaceWhite
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .focusRequester(searchFocusRequester)
                            .onPreviewKeyEvent { keyEvent ->
                                if (keyEvent.type != KeyEventType.KeyDown || items.isEmpty()) {
                                    return@onPreviewKeyEvent false
                                }
                                when (keyEvent.key) {
                                    Key.Enter, Key.NumPadEnter -> {
                                        onSelectItem(items[highlightedIndex.coerceIn(0, items.lastIndex)])
                                        true
                                    }
                                    Key.Tab -> {
                                        highlightedIndex = if (keyEvent.isShiftPressed) {
                                            (highlightedIndex - 1 + items.size) % items.size
                                        } else {
                                            (highlightedIndex + 1) % items.size
                                        }
                                        true
                                    }
                                    Key.DirectionDown -> {
                                        highlightedIndex = (highlightedIndex + 1) % items.size
                                        true
                                    }
                                    Key.DirectionUp -> {
                                        highlightedIndex = (highlightedIndex - 1 + items.size) % items.size
                                        true
                                    }
                                    else -> false
                                }
                            }
                    )

                    if (items.isEmpty()) {
                        Box(
                            modifier = Modifier.fillMaxWidth().height(220.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(emptyMessage, fontSize = 12.sp, color = TextSecondaryMuted)
                        }
                    } else {
                        LazyColumn(
                            state = listState,
                            modifier = Modifier.fillMaxWidth().height(220.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            itemsIndexed(items, key = { _, item -> itemKey(item) }) { index, item ->
                                val isHighlighted = index == highlightedIndex.coerceIn(0, items.lastIndex)
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(if (isHighlighted) AccentNavy.copy(alpha = 0.08f) else SurfaceWhite.copy(alpha = 0f))
                                        .then(
                                            if (isHighlighted) {
                                                Modifier.border(1.dp, AccentNavy.copy(alpha = 0.25f), RoundedCornerShape(6.dp))
                                            } else {
                                                Modifier
                                            }
                                        )
                                        .clickable { onSelectItem(item) }
                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    content = { itemContent(item) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AddOrEditVeggieOrderDialog(
    roundStatus: VeggieRoundStatus,
    users: List<User>,
    products: List<VeggieProduct>,
    unitTypes: List<VeggieUnitType>,
    existingEntries: List<VeggieOrderEntry>,
    onConfirm: (User, VeggieProduct, String, AddOrderEntryMode) -> Unit,
    onRemove: (User, VeggieProduct) -> Unit,
    onDismiss: () -> Unit
) {
    val strings = I18n.current
    val sortedUsers = remember(users) { users.sortedByAccentInsensitive { it.name } }
    val sortedProducts = remember(products) { products.sortedByAccentInsensitive { it.name } }

    var selectedUser by remember { mutableStateOf(sortedUsers.firstOrNull()) }
    var selectedProduct by remember { mutableStateOf(sortedProducts.firstOrNull()) }
    var activePicker by remember { mutableStateOf<OrderPickerType?>(null) }
    var userSearchQuery by remember { mutableStateOf("") }
    var productSearchQuery by remember { mutableStateOf("") }

    val unitTypesById = remember(unitTypes) { unitTypes.associateBy { it.id } }
    val unitType = if (roundStatus != VeggieRoundStatus.OPEN) {
        selectedProduct?.deliveryUnitTypeId?.let { unitTypesById[it] } ?: selectedProduct?.let { unitTypesById[it.unitTypeId] }
    } else {
        selectedProduct?.let { unitTypesById[it.unitTypeId] }
    }
    val allowDecimals = unitType?.allowDecimals ?: false
    val unitName = unitType?.name ?: "Unit"

    val filteredUsers = remember(sortedUsers, userSearchQuery) {
        sortedUsers.filterAndRankUsers(userSearchQuery)
    }
    val filteredProducts = remember(sortedProducts, productSearchQuery, unitTypesById) {
        if (productSearchQuery.isBlank()) sortedProducts
        else sortedProducts.filterAndRankVeggieProducts(
            query = productSearchQuery,
            unitTypesById = unitTypesById
        )
    }

    val existingEntriesByProductId = remember(selectedUser?.id, existingEntries) {
        val uid = selectedUser?.id ?: return@remember emptyMap()
        existingEntries.filter { it.userId == uid }.associateBy { it.veggieProductId }
    }
    val existingEntry = selectedProduct?.let { existingEntriesByProductId[it.id] }

    var mode by remember(selectedUser?.id, selectedProduct?.id) {
        mutableStateOf(AddOrderEntryMode.OVERWRITE)
    }

    val existingScaled = if (roundStatus == VeggieRoundStatus.OPEN) {
        existingEntry?.orderedQuantityScaled ?: 0L
    } else {
        existingEntry?.actualQuantityScaled ?: existingEntry?.orderedQuantityScaled ?: 0L
    }

    val initialText = remember(selectedUser?.id, selectedProduct?.id) {
        if (existingEntry != null) {
            VeggieQuantityScaling.formatScaledQuantity(existingScaled, allowDecimals)
        } else {
            "1"
        }
    }

    var textFieldValue by remember(selectedUser?.id, selectedProduct?.id) {
        mutableStateOf(TextFieldValue(initialText, selection = TextRange(0, initialText.length)))
    }
    var hadFocus by remember { mutableStateOf(false) }
    var justFocused by remember { mutableStateOf(false) }
    var showConfirmRemove by remember { mutableStateOf(false) }
    val quantityFocusRequester = remember { FocusRequester() }
    var focusQuantityTrigger by remember { mutableStateOf(0) }

    LaunchedEffect(focusQuantityTrigger) {
        if (focusQuantityTrigger > 0) {
            delay(50)
            quantityFocusRequester.requestFocus()
        }
    }

    val parsedQtyScaled = remember(textFieldValue.text, allowDecimals) {
        VeggieQuantityScaling.parseQuantityScaled(textFieldValue.text, allowDecimals)
    }

    val canSubmit = selectedUser != null && selectedProduct != null && parsedQtyScaled != null && (
        parsedQtyScaled > 0L || (existingEntry != null && mode == AddOrderEntryMode.OVERWRITE && parsedQtyScaled == 0L)
    )

    val submitOrderChange: () -> Unit = {
        if (canSubmit) {
            if (existingEntry != null && mode == AddOrderEntryMode.OVERWRITE && parsedQtyScaled == 0L) {
                showConfirmRemove = true
            } else {
                onConfirm(selectedUser!!, selectedProduct!!, textFieldValue.text, mode)
            }
        }
    }

    val newTotalScaled = when (mode) {
        AddOrderEntryMode.OVERWRITE -> parsedQtyScaled ?: 0L
        AddOrderEntryMode.ADD -> existingScaled + (parsedQtyScaled ?: 0L)
    }
    val newTotalFormatted = remember(newTotalScaled, allowDecimals) {
        VeggieQuantityScaling.formatScaledQuantity(newTotalScaled, allowDecimals)
    }
    val existingFormatted = remember(existingScaled, allowDecimals) {
        VeggieQuantityScaling.formatScaledQuantity(existingScaled, allowDecimals)
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(dismissOnClickOutside = true, dismissOnBackPress = true)
    ) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = SurfaceWhite,
            shadowElevation = 8.dp,
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .widthIn(max = 560.dp)
                .height(660.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxSize().padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text(
                    text = strings.addOrEditOrderBtn,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = PrimaryNavy
                )

                HorizontalDivider(color = DividerBorder)

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {

                // User Selector (Expandable Inline Search)
                SearchableOrderPickerSection(
                    label = strings.tabUsers,
                    selectedText = selectedUser?.name ?: "—",
                    isExpanded = activePicker == OrderPickerType.USER,
                    onToggleExpand = {
                        activePicker = if (activePicker == OrderPickerType.USER) null else OrderPickerType.USER
                    },
                    searchQuery = userSearchQuery,
                    onSearchQueryChange = { userSearchQuery = it },
                    searchPlaceholder = strings.searchUserPlaceholder,
                    items = filteredUsers,
                    itemKey = { it.id },
                    emptyMessage = strings.noMatchingUsersFound,
                    onSelectItem = { u ->
                        selectedUser = u
                        userSearchQuery = ""
                        activePicker = OrderPickerType.PRODUCT
                    }
                ) { u ->
                    val isSelected = selectedUser?.id == u.id
                    Text(
                        text = u.name,
                        fontSize = 13.sp,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                        color = if (isSelected) AccentNavy else PrimaryNavy,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    if (isSelected) {
                        Icon(
                            Icons.Default.Check,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                            tint = AccentNavy
                        )
                    }
                }

                // Product Selector (Expandable Inline Search)
                SearchableOrderPickerSection(
                    label = strings.veggieProductNameLabel,
                    selectedText = selectedProduct?.name ?: "—",
                    isExpanded = activePicker == OrderPickerType.PRODUCT,
                    onToggleExpand = {
                        activePicker = if (activePicker == OrderPickerType.PRODUCT) null else OrderPickerType.PRODUCT
                    },
                    searchQuery = productSearchQuery,
                    onSearchQueryChange = { productSearchQuery = it },
                    searchPlaceholder = strings.searchProductPlaceholder,
                    items = filteredProducts,
                    itemKey = { it.id },
                    emptyMessage = strings.noMatchingProductsFound,
                    onSelectItem = { p ->
                        selectedProduct = p
                        productSearchQuery = ""
                        activePicker = null
                        focusQuantityTrigger++
                    }
                ) { p ->
                    val isSelected = selectedProduct?.id == p.id
                    val entryForProduct = existingEntriesByProductId[p.id]
                    val prodUnit = if (roundStatus != VeggieRoundStatus.OPEN) {
                        p.deliveryUnitTypeId?.let { unitTypesById[it] } ?: unitTypesById[p.unitTypeId]
                    } else {
                        unitTypesById[p.unitTypeId]
                    }
                    val prodAllowDecimals = prodUnit?.allowDecimals ?: false
                    val prodUnitName = prodUnit?.name ?: ""

                    Text(
                        text = p.name,
                        fontSize = 13.sp,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                        color = if (isSelected) AccentNavy else PrimaryNavy,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )

                    if (entryForProduct != null) {
                        val qtyScaled = if (roundStatus == VeggieRoundStatus.OPEN) {
                            entryForProduct.orderedQuantityScaled
                        } else {
                            entryForProduct.actualQuantityScaled ?: entryForProduct.orderedQuantityScaled
                        }
                        val qtyText = VeggieQuantityScaling.formatScaledQuantity(qtyScaled, prodAllowDecimals)
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = AccentNavy.copy(alpha = 0.1f),
                            border = BorderStroke(1.dp, AccentNavy.copy(alpha = 0.25f)),
                            modifier = Modifier.padding(start = 8.dp)
                        ) {
                            Text(
                                text = if (prodUnitName.isNotBlank()) "$qtyText $prodUnitName" else qtyText,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = AccentNavy,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                    }
                }

                // Quantity Field with Unit Badge
                Column {
                    Text(strings.quantity, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = PrimaryNavy)
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = textFieldValue,
                            onValueChange = { newVal ->
                                if (justFocused && newVal.text == textFieldValue.text) {
                                    textFieldValue = newVal.copy(selection = TextRange(0, newVal.text.length))
                                    justFocused = false
                                } else {
                                    justFocused = false
                                    val filteredText = filterVeggieAmountInput(newVal.text, allowDecimals)
                                    if (filteredText == newVal.text) {
                                        textFieldValue = newVal
                                    } else {
                                        textFieldValue = TextFieldValue(
                                            text = filteredText,
                                            selection = TextRange(filteredText.length)
                                        )
                                    }
                                }
                            },
                            placeholder = { Text("1", fontSize = 15.sp, color = TextSecondaryMuted) },
                            textStyle = LocalTextStyle.current.copy(
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = PrimaryNavy
                            ),
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(
                                keyboardType = if (allowDecimals) KeyboardType.Decimal else KeyboardType.Number,
                                imeAction = ImeAction.Done
                            ),
                            keyboardActions = KeyboardActions(
                                onDone = { submitOrderChange() }
                            ),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(56.dp)
                                .focusRequester(quantityFocusRequester)
                                .onPreviewKeyEvent { keyEvent ->
                                    if (keyEvent.type == KeyEventType.KeyDown &&
                                        (keyEvent.key == Key.Enter || keyEvent.key == Key.NumPadEnter)
                                    ) {
                                        submitOrderChange()
                                        true
                                    } else {
                                        false
                                    }
                                }
                                .onFocusChanged { focusState ->
                                    if (focusState.isFocused) {
                                        if (!hadFocus) {
                                            hadFocus = true
                                            justFocused = true
                                            textFieldValue = textFieldValue.copy(
                                                selection = TextRange(0, textFieldValue.text.length)
                                            )
                                        }
                                    } else {
                                        hadFocus = false
                                        justFocused = false
                                    }
                                }
                        )
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = AccentNavy.copy(alpha = 0.08f),
                            border = BorderStroke(1.dp, AccentNavy.copy(alpha = 0.25f)),
                            modifier = Modifier
                                .height(56.dp)
                                .widthIn(min = 64.dp)
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.padding(horizontal = 12.dp)
                            ) {
                                Text(
                                    text = unitName,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = PrimaryNavy,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }

                // Existing Order Detection & Mode Choice
                if (existingEntry != null) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = SurfaceContainerLight,
                        border = BorderStroke(1.dp, DividerBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = strings.addOrderCurrentQuantityLabel(existingFormatted, unitName),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = TextSecondaryMuted
                                )
                                Text(
                                    text = strings.addOrderNewTotalLabel(newTotalFormatted, unitName),
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (canSubmit) ColorSuccessEmerald else TextSecondaryMuted
                                )
                            }

                            HorizontalDivider(color = DividerBorder.copy(alpha = 0.5f))

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(6.dp))
                                    .clickable { mode = AddOrderEntryMode.OVERWRITE }
                                    .padding(vertical = 2.dp)
                            ) {
                                RadioButton(
                                    selected = (mode == AddOrderEntryMode.OVERWRITE),
                                    onClick = { mode = AddOrderEntryMode.OVERWRITE },
                                    colors = RadioButtonDefaults.colors(selectedColor = AccentNavy)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = strings.addOrderModeOverwrite,
                                    fontSize = 13.sp,
                                    fontWeight = if (mode == AddOrderEntryMode.OVERWRITE) FontWeight.Bold else FontWeight.Normal,
                                    color = PrimaryNavy
                                )
                            }

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(6.dp))
                                    .clickable { mode = AddOrderEntryMode.ADD }
                                    .padding(vertical = 2.dp)
                            ) {
                                RadioButton(
                                    selected = (mode == AddOrderEntryMode.ADD),
                                    onClick = { mode = AddOrderEntryMode.ADD },
                                    colors = RadioButtonDefaults.colors(selectedColor = AccentNavy)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = strings.addOrderModeAddToExisting,
                                    fontSize = 13.sp,
                                    fontWeight = if (mode == AddOrderEntryMode.ADD) FontWeight.Bold else FontWeight.Normal,
                                    color = PrimaryNavy
                                )
                            }
                        }
                    }
                }
                } // end scrollable content column

                HorizontalDivider(color = DividerBorder)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (existingEntry != null && selectedUser != null && selectedProduct != null) {
                        TextButton(
                            onClick = { showConfirmRemove = true },
                            colors = ButtonDefaults.textButtonColors(contentColor = ColorDangerCrimson),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Icon(
                                Icons.Default.DeleteOutline,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                                tint = ColorDangerCrimson
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(strings.removeOrderEntryAction, fontWeight = FontWeight.SemiBold)
                        }
                    }

                    OutlinedButton(
                        onClick = onDismiss,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(strings.cancel)
                    }
                    Button(
                        onClick = submitOrderChange,
                        enabled = canSubmit,
                        colors = ButtonDefaults.buttonColors(containerColor = AccentNavy),
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(
                            text = if (existingEntry != null) strings.updateOrderAction else strings.addOrderAction,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }

    if (showConfirmRemove && selectedUser != null && selectedProduct != null) {
        ConfirmationDialog(
            title = strings.confirmRemoveOrderEntryTitle,
            message = strings.confirmRemoveOrderEntryMsg(selectedUser!!.name, selectedProduct!!.name),
            confirmText = strings.removeOrderEntryAction,
            cancelText = strings.cancel,
            confirmButtonColor = ColorDangerCrimson,
            onConfirm = {
                showConfirmRemove = false
                onRemove(selectedUser!!, selectedProduct!!)
            },
            onDismiss = { showConfirmRemove = false }
        )
    }
}

/**
 * Returns true when the current delivered quantity input differs from [orderedQuantityScaled].
 * Empty or unparseable inputs are treated as 0 so cleared non-zero orders are highlighted.
 */
internal fun isDeliveredDifferentFromOrdered(
    draftQtyStr: String,
    orderedQuantityScaled: Long,
    deliveryAllowDecimals: Boolean
): Boolean {
    val parsedDelivered = VeggieQuantityScaling.parseQuantityScaled(draftQtyStr, deliveryAllowDecimals) ?: 0L
    return parsedDelivered != orderedQuantityScaled
}

/**
 * Returns true when both Market Unit Price and Total Spent are empty or parse to <= 0 cents.
 */
internal fun isProductPriceMissingOrZero(
    marketPriceInput: String?,
    totalSpentInput: String?
): Boolean {
    val marketCents = marketPriceInput
        ?.let { de.joelneumann.lojinha.ui.viewmodel.admin.AdminVeggieViewModel.parseBrlInputToCents(it) }
        ?: 0L
    val spentCents = totalSpentInput
        ?.let { de.joelneumann.lojinha.ui.viewmodel.admin.AdminVeggieViewModel.parseBrlInputToCents(it) }
        ?: 0L
    return marketCents <= 0L && spentCents <= 0L
}

/**
 * Highlights price fields only when the round is CLOSED or SETTLED and both price inputs are missing/0.
 */
internal fun shouldHighlightMissingPrice(
    roundStatus: VeggieRoundStatus?,
    marketPriceInput: String?,
    totalSpentInput: String?
): Boolean = roundStatus != null &&
    roundStatus != VeggieRoundStatus.OPEN &&
    isProductPriceMissingOrZero(marketPriceInput, totalSpentInput)

@Composable
private fun MatrixNumberInputField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String? = null,
    isBold: Boolean = false,
    isHighlighted: Boolean = false,
    highlightColor: androidx.compose.ui.graphics.Color = AccentBlue,
    fontSize: TextUnit = 13.sp,
    textAlign: TextAlign = TextAlign.Center,
    focusRequester: FocusRequester? = null,
    nextFocusRequester: FocusRequester? = null,
    prevFocusRequester: FocusRequester? = null,
    allowDecimals: Boolean = true,
    onFocused: (() -> Unit)? = null
) {
    val selectAllState = rememberSelectAllOnFocusState()
    val isFocused = selectAllState.isFocused

    var textFieldValue by remember {
        mutableStateOf(
            TextFieldValue(
                text = value,
                selection = TextRange(value.length)
            )
        )
    }

    LaunchedEffect(value) {
        if (value != textFieldValue.text) {
            textFieldValue = textFieldValue.copy(
                text = value,
                selection = TextRange(value.length)
            )
        }
    }

    SelectAllOnFocusEffect(
        state = selectAllState,
        currentValue = { textFieldValue },
        onUpdateValue = { textFieldValue = it }
    )

    // Use an opaque blend over SurfaceWhite so shadowElevation when focused doesn't bleed through
    val containerColor = if (isHighlighted) lerp(SurfaceWhite, highlightColor, 0.08f) else SurfaceWhite
    val borderColor = when {
        isFocused -> AccentNavy
        isHighlighted -> highlightColor
        else -> DividerBorder
    }

    Surface(
        shape = RoundedCornerShape(6.dp),
        color = containerColor,
        border = CardDefaults.outlinedCardBorder().copy(
            brush = SolidColor(borderColor)
        ),
        shadowElevation = if (isFocused) 1.dp else 0.dp,
        modifier = modifier
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 4.dp),
            contentAlignment = Alignment.Center
        ) {
            if (value.isEmpty() && placeholder != null) {
                Text(
                    text = placeholder,
                    fontSize = fontSize,
                    fontWeight = if (isBold) FontWeight.Bold else FontWeight.Normal,
                    color = TextSecondaryMuted,
                    textAlign = textAlign,
                    modifier = Modifier.fillMaxWidth()
                )
            }
            BasicTextField(
                value = textFieldValue,
                onValueChange = { newValue ->
                    if (selectAllState.shouldForceSelectAllOnChange(newValue.text, textFieldValue.text)) {
                        textFieldValue = newValue.copy(
                            selection = TextRange(0, newValue.text.length)
                        )
                    } else {
                        val filteredText = filterVeggieAmountInput(newValue.text, allowDecimals)
                        if (filteredText == newValue.text) {
                            textFieldValue = newValue
                        } else {
                            textFieldValue = TextFieldValue(
                                text = filteredText,
                                selection = TextRange(filteredText.length)
                            )
                        }
                        if (filteredText != value) {
                            onValueChange(filteredText)
                        }
                    }
                },
                singleLine = true,
                keyboardOptions = KeyboardOptions(
                    keyboardType = if (allowDecimals) KeyboardType.Decimal else KeyboardType.Number,
                    imeAction = ImeAction.Next
                ),
                textStyle = LocalTextStyle.current.copy(
                    fontSize = fontSize,
                    fontWeight = if (isBold) FontWeight.Bold else FontWeight.Medium,
                    color = PrimaryNavy,
                    textAlign = textAlign
                ),
                cursorBrush = SolidColor(AccentNavy),
                modifier = Modifier
                    .fillMaxWidth()
                    .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
                    .onFocusChanged { focusState ->
                        val wasFocused = selectAllState.isFocused
                        if (focusState.isFocused) {
                            onFocused?.invoke()
                            if (!wasFocused) {
                                selectAllState.onFocusGained(textFieldValue.text)
                                textFieldValue = textFieldValue.copy(
                                    selection = TextRange(0, textFieldValue.text.length)
                                )
                            }
                        } else if (wasFocused) {
                            selectAllState.onFocusLost()
                            textFieldValue = textFieldValue.copy(
                                selection = TextRange(textFieldValue.text.length)
                            )
                        }
                    }
                    .onPreviewKeyEvent { keyEvent ->
                        if (keyEvent.key == Key.Tab && keyEvent.type == KeyEventType.KeyDown) {
                            if (keyEvent.isShiftPressed) {
                                if (prevFocusRequester != null) {
                                    prevFocusRequester.requestFocus()
                                    true
                                } else {
                                    false
                                }
                            } else {
                                if (nextFocusRequester != null) {
                                    nextFocusRequester.requestFocus()
                                    true
                                } else {
                                    false
                                }
                            }
                        } else {
                            false
                        }
                    }
            )
        }
    }
}

@Composable
internal fun ExportedBadgePill() {
    Surface(
        color = ColorSuccessEmerald.copy(alpha = 0.15f),
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, ColorSuccessEmerald.copy(alpha = 0.4f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Default.Check,
                contentDescription = null,
                tint = ColorSuccessEmerald,
                modifier = Modifier.size(11.dp)
            )
        }
    }
}
