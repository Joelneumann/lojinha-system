package de.joelneumann.lojinha.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.joelneumann.lojinha.domain.model.AvatarType
import de.joelneumann.lojinha.domain.model.Language
import de.joelneumann.lojinha.domain.model.SecondaryCurrency
import de.joelneumann.lojinha.domain.model.SystemSettings
import de.joelneumann.lojinha.domain.model.Transaction
import de.joelneumann.lojinha.domain.model.BalanceWarningLevel
import de.joelneumann.lojinha.domain.model.TransactionType
import de.joelneumann.lojinha.domain.model.User
import de.joelneumann.lojinha.domain.model.UserAvatarConfig
import de.joelneumann.lojinha.domain.model.balanceWarningLevel
import de.joelneumann.lojinha.ui.components.general.HeaderBar
import de.joelneumann.lojinha.ui.components.general.LocalHeaderCompact
import de.joelneumann.lojinha.ui.components.general.LogoutButton
import de.joelneumann.lojinha.ui.components.history.TransactionFilterBar
import de.joelneumann.lojinha.ui.components.history.TransactionItemCard
import de.joelneumann.lojinha.ui.components.history.UserBalanceWarningBanner
import de.joelneumann.lojinha.ui.components.history.UserSettingsModalDialog
import de.joelneumann.lojinha.ui.components.shopping.UserBalanceHeader
import de.joelneumann.lojinha.ui.i18n.I18n
import de.joelneumann.lojinha.ui.i18n.LanguageManager
import de.joelneumann.lojinha.ui.theme.*
import de.joelneumann.lojinha.ui.utils.Formatting
import de.joelneumann.lojinha.ui.utils.currentTimeMillis
import de.joelneumann.lojinha.ui.utils.safeRequestFocus
import de.joelneumann.lojinha.ui.utils.trackUserInteractions
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.*
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import de.joelneumann.lojinha.ui.viewmodel.TransactionHistoryViewModel
import kotlinx.coroutines.launch

@Composable
fun TransactionHistoryScreen(
    viewModel: TransactionHistoryViewModel,
    user: User,
    settings: SystemSettings,
    onContinueShopping: () -> Unit,
    onLogout: () -> Unit,
    onUserUpdated: (User) -> Unit,
    onUserInteracted: (force: Boolean) -> Unit = {},
    isNetworkPortal: Boolean = false,
    showHeaderAndBalance: Boolean = true
) {
    val transactions by viewModel.transactions.collectAsState()
    val searchFilter by viewModel.searchFilter.collectAsState()
    val selectedTypeFilter by viewModel.selectedTypeFilter.collectAsState()
    val showSettingsModal by viewModel.showSettingsModal.collectAsState()

    val currentPage by viewModel.currentPage.collectAsState()
    val totalPages by viewModel.totalPages.collectAsState()
    val pageSize by viewModel.pageSize.collectAsState()
    val totalCount by viewModel.totalCount.collectAsState()
    val pinInput by viewModel.pinInput.collectAsState()
    val selectedLanguage by viewModel.selectedLanguage.collectAsState()
    val selectedSecondaryCurrency by viewModel.selectedSecondaryCurrency.collectAsState()
    val selectedAvatar by viewModel.selectedAvatar.collectAsState()
    val selectedRequirePinOnKiosk by viewModel.selectedRequirePinOnKiosk.collectAsState()
    val selectedBarcodeBypassPin by viewModel.selectedBarcodeBypassPin.collectAsState()
    val relatedTransactionsMap by viewModel.relatedTransactionsMap.collectAsState()

    LaunchedEffect(user.id) {
        viewModel.loadUserTransactions(user.id, resetFilters = true)
    }

    TransactionHistoryContent(
        user = user,
        settings = settings,
        transactions = transactions,
        relatedTransactionsMap = relatedTransactionsMap,
        searchFilter = searchFilter,
        selectedTypeFilter = selectedTypeFilter,
        showSettingsModal = showSettingsModal,
        currentPage = currentPage,
        totalPages = totalPages,
        pageSize = pageSize,
        totalCount = totalCount,
        pinInput = pinInput,
        selectedLanguage = selectedLanguage,
        selectedSecondaryCurrency = selectedSecondaryCurrency,
        selectedAvatar = selectedAvatar,
        selectedRequirePinOnKiosk = selectedRequirePinOnKiosk,
        selectedBarcodeBypassPin = selectedBarcodeBypassPin,
        isNetworkPortal = isNetworkPortal,
        showHeaderAndBalance = showHeaderAndBalance,
        onContinueShopping = onContinueShopping,
        onLogout = onLogout,
        onUserUpdated = onUserUpdated,
        onSearchFilterChange = { query ->
            onUserInteracted(true)
            viewModel.updateSearchFilter(query)
        },
        onTypeFilterSelect = { type ->
            onUserInteracted(true)
            viewModel.selectTypeFilter(type)
        },
        onPageChange = { page ->
            onUserInteracted(true)
            viewModel.setPage(page)
        },
        onPageSizeChange = { size ->
            onUserInteracted(true)
            viewModel.setPageSize(size)
        },
        onOpenSettingsModal = {
            onUserInteracted(true)
            viewModel.openSettingsModal(user)
        },
        onCloseSettingsModal = {
            onUserInteracted(true)
            viewModel.closeSettingsModal()
        },
        onUpdatePinInput = { pin ->
            onUserInteracted(true)
            viewModel.updatePinInput(pin)
        },
        onUpdateLanguage = { lang ->
            onUserInteracted(true)
            viewModel.updateLanguage(lang)
        },
        onUpdateSecondaryCurrency = { cur ->
            onUserInteracted(true)
            viewModel.updateSecondaryCurrency(cur)
        },
        onUpdateAvatar = { av ->
            onUserInteracted(true)
            viewModel.updateAvatar(av)
        },
        onUpdateRequirePinOnKiosk = { req ->
            onUserInteracted(true)
            viewModel.updateRequirePinOnKiosk(req)
        },
        onUpdateBarcodeBypassPin = { bypass ->
            onUserInteracted(true)
            viewModel.updateBarcodeBypassPin(bypass)
        },
        onSaveUserSettings = { removePin ->
            onUserInteracted(true)
            viewModel.saveUserSettings(user, removePin = removePin, onSaved = onUserUpdated)
        },
        onExportPdf = if (isNetworkPortal) { { viewModel.openExportPdfModal(user.id) } } else null,
        onUserInteracted = onUserInteracted
    )
}

@Composable
fun TransactionHistoryContent(
    user: User,
    settings: SystemSettings,
    transactions: List<Transaction>,
    relatedTransactionsMap: Map<String, Transaction> = emptyMap(),
    searchFilter: String,
    selectedTypeFilter: TransactionType?,
    showSettingsModal: Boolean,
    currentPage: Int,
    totalPages: Int,
    pageSize: Int,
    totalCount: Int,
    pinInput: String,
    selectedLanguage: Language,
    selectedSecondaryCurrency: SecondaryCurrency,
    selectedAvatar: UserAvatarConfig,
    selectedRequirePinOnKiosk: Boolean = user.requirePinOnKiosk,
    selectedBarcodeBypassPin: Boolean = user.barcodeBypassPin,
    isNetworkPortal: Boolean = false,
    showHeaderAndBalance: Boolean = true,
    onContinueShopping: () -> Unit,
    onLogout: () -> Unit,
    onUserUpdated: (User) -> Unit,
    onSearchFilterChange: (String) -> Unit,
    onTypeFilterSelect: (TransactionType?) -> Unit,
    onPageChange: (Int) -> Unit,
    onPageSizeChange: (Int) -> Unit,
    onOpenSettingsModal: () -> Unit,
    onCloseSettingsModal: () -> Unit,
    onUpdatePinInput: (String) -> Unit,
    onUpdateLanguage: (Language) -> Unit,
    onUpdateSecondaryCurrency: (SecondaryCurrency) -> Unit,
    onUpdateAvatar: (UserAvatarConfig) -> Unit,
    onUpdateRequirePinOnKiosk: (Boolean) -> Unit = {},
    onUpdateBarcodeBypassPin: (Boolean) -> Unit = {},
    onSaveUserSettings: (removePin: Boolean) -> Unit,
    onExportPdf: (() -> Unit)? = null,
    onUserInteracted: (force: Boolean) -> Unit = {}
) {
    val strings = I18n.current

    val transactionsWithBalance = remember(transactions) {
        val sortedDesc = transactions.sortedByDescending { it.timestamp }
        sortedDesc.map { tx ->
            TransactionWithBalance(tx, tx.userBalanceBefore, tx.userBalanceAfter)
        }
    }

    val rate = settings.exchangeRateFor(user.secondaryCurrency)

    val allTransactionsMap = remember(transactions, relatedTransactionsMap) {
        (transactions + relatedTransactionsMap.values).associateBy { it.id }
    }

    val searchFocusRequester = remember { FocusRequester() }
    val coroutineScope = rememberCoroutineScope()
    val listState = rememberLazyListState()

    LaunchedEffect(currentPage, transactions.firstOrNull()?.id) {
        listState.scrollToItem(0)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .onPreviewKeyEvent { event ->
                if (event.type == KeyEventType.KeyDown && event.key == Key.Escape) {
                    if (showSettingsModal) {
                        false
                    } else if (searchFilter.isNotBlank()) {
                        onSearchFilterChange("")
                        coroutineScope.launch { searchFocusRequester.safeRequestFocus() }
                        true
                    } else {
                        onContinueShopping()
                        true
                    }
                } else false
            }
            .trackUserInteractions(onUserInteracted)
    ) {
        if (showHeaderAndBalance) {
            // Header Bar with "Continue Shopping" button on the left of Logout
            HeaderBar(
                title = strings.history,
                onLanguageSelected = { lang ->
                    onUserUpdated(user.copy(language = lang))
                },
                onLanguageClick = {
                    coroutineScope.launch { searchFocusRequester.safeRequestFocus() }
                },
                actions = {
                    val isCompact = LocalHeaderCompact.current
                    Button(
                        onClick = onContinueShopping,
                        modifier = Modifier.focusProperties { canFocus = false },
                        colors = ButtonDefaults.buttonColors(containerColor = AccentNavy),
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = if (isCompact) PaddingValues(horizontal = 10.dp, vertical = 6.dp) else PaddingValues(horizontal = 16.dp, vertical = 8.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.ShoppingCart,
                                contentDescription = strings.continueShopping,
                                tint = SurfaceWhite,
                                modifier = Modifier.size(16.dp)
                            )
                            if (!isCompact) {
                                Text(
                                    text = strings.continueShopping,
                                    color = SurfaceWhite,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp
                                )
                            }
                        }
                    }

                    LogoutButton(
                        onClick = onLogout,
                        modifier = Modifier.focusProperties { canFocus = false }
                    )
                }
            )
        }

        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val isMobile = maxWidth < MOBILE_BREAKPOINT

            LaunchedEffect(showSettingsModal, isMobile) {
                if (!isMobile && !showSettingsModal) {
                    searchFocusRequester.safeRequestFocus()
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(SurfaceContainerLight)
                    .padding(if (!showHeaderAndBalance) 0.dp else if (isMobile) 10.dp else ScreenPadding)
            ) {
                if (showHeaderAndBalance) {
                    // Top Row: Reused UserBalanceHeader (Left) & User Settings Button (Right)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(if (isMobile) 8.dp else 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        UserBalanceHeader(
                            user = user,
                            rate = rate,
                            modifier = Modifier.weight(1f)
                        )

                        Surface(
                            onClick = onOpenSettingsModal,
                            shape = RoundedCornerShape(12.dp),
                            color = SurfaceWhite,
                            shadowElevation = 2.dp
                        ) {
                            if (isMobile) {
                                Box(
                                    modifier = Modifier.size(52.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Settings,
                                        contentDescription = strings.userSettings,
                                        tint = PrimaryNavy,
                                        modifier = Modifier.size(24.dp)
                                    )
                                }
                            } else {
                                Row(
                                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 20.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Settings,
                                        contentDescription = null,
                                        tint = PrimaryNavy,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Text(
                                        text = strings.userSettings,
                                        fontWeight = FontWeight.Bold,
                                        color = PrimaryNavy,
                                        fontSize = 15.sp
                                    )
                                }
                            }
                        }
                    }

                    val warningLevel = user.balanceWarningLevel(
                        yellowThresholdCents = settings.yellowBalanceWarningThresholdCents,
                        redThresholdCents = settings.redBalanceWarningThresholdCents
                    )
                    if (warningLevel != BalanceWarningLevel.NORMAL) {
                        Spacer(modifier = Modifier.height(12.dp))
                        UserBalanceWarningBanner(user = user, settings = settings)
                    }

                    Spacer(modifier = Modifier.height(16.dp))
                }

                // Search & Filter Bar reusing SearchInputField
                TransactionFilterBar(
                    searchFilter = searchFilter,
                    selectedTypeFilter = selectedTypeFilter,
                    onSearchFilterChange = onSearchFilterChange,
                    onTypeFilterSelect = onTypeFilterSelect,
                    onEscape = onContinueShopping,
                    focusRequester = searchFocusRequester,
                    onExportPdf = onExportPdf
                )

            Spacer(modifier = Modifier.height(16.dp))

            // Transaction Ledger List & Pagination Bar
            if (transactionsWithBalance.isEmpty()) {
                Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Text(strings.noTransactionsFound, color = TextSecondaryMuted)
                }
            } else {
                LazyColumn(
                    state = listState,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    contentPadding = PaddingValues(bottom = 16.dp),
                    modifier = Modifier.weight(1f).fillMaxWidth()
                ) {
                    items(transactionsWithBalance, key = { it.transaction.id }) { txWithBalance ->
                        TransactionItemCard(
                            txWithBalance = txWithBalance,
                            allTransactionsMap = allTransactionsMap,
                            rate = rate,
                            secondaryCurrency = user.secondaryCurrency
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            de.joelneumann.lojinha.ui.components.general.PaginationBar(
                currentPage = currentPage,
                totalPages = totalPages,
                pageSize = pageSize,
                totalCount = totalCount,
                onPageChange = onPageChange,
                onPageSizeChange = onPageSizeChange
            )
        }
    }

        // User Settings Modal Dialog
        if (showHeaderAndBalance && showSettingsModal) {
            UserSettingsModalDialog(
                user = user,
                pinInput = pinInput,
                selectedLanguage = selectedLanguage,
                selectedSecondaryCurrency = selectedSecondaryCurrency,
                selectedAvatar = selectedAvatar,
                selectedRequirePinOnKiosk = selectedRequirePinOnKiosk,
                selectedBarcodeBypassPin = selectedBarcodeBypassPin,
                isNetworkPortal = isNetworkPortal,
                onPinInputChange = onUpdatePinInput,
                onLanguageSelect = onUpdateLanguage,
                onSecondaryCurrencySelect = onUpdateSecondaryCurrency,
                onAvatarSelect = onUpdateAvatar,
                onRequirePinOnKioskChange = onUpdateRequirePinOnKiosk,
                onBarcodeBypassPinChange = onUpdateBarcodeBypassPin,
                onDismiss = onCloseSettingsModal,
                onSave = onSaveUserSettings,
                onUserInteracted = onUserInteracted
            )
        }
    }
}

data class TransactionWithBalance(
    val transaction: Transaction,
    val balanceBefore: Long?,
    val balanceAfter: Long?
)
