package de.joelneumann.lojinha.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import de.joelneumann.lojinha.domain.model.AvatarType
import de.joelneumann.lojinha.domain.model.Language
import de.joelneumann.lojinha.domain.model.SecondaryCurrency
import de.joelneumann.lojinha.domain.model.Transaction
import de.joelneumann.lojinha.domain.model.TransactionType
import de.joelneumann.lojinha.domain.model.User
import de.joelneumann.lojinha.domain.model.UserAvatarConfig
import de.joelneumann.lojinha.domain.repository.TransactionRepository
import de.joelneumann.lojinha.domain.repository.UserRepository
import de.joelneumann.lojinha.util.AppLogger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class TransactionHistoryViewModel(
    private val transactionRepository: TransactionRepository,
    private val userRepository: UserRepository,
    coroutineScope: CoroutineScope? = null
) : ViewModel() {

    private val activeScope = coroutineScope ?: viewModelScope

    private val _transactions = MutableStateFlow<List<Transaction>>(emptyList())
    val transactions: StateFlow<List<Transaction>> = _transactions.asStateFlow()

    private val _searchFilter = MutableStateFlow("")
    val searchFilter: StateFlow<String> = _searchFilter.asStateFlow()

    private val _selectedTypeFilter = MutableStateFlow<TransactionType?>(null)
    val selectedTypeFilter: StateFlow<TransactionType?> = _selectedTypeFilter.asStateFlow()

    private val _showSettingsModal = MutableStateFlow(false)
    val showSettingsModal: StateFlow<Boolean> = _showSettingsModal.asStateFlow()

    private val _showExportPdfModal = MutableStateFlow(false)
    val showExportPdfModal: StateFlow<Boolean> = _showExportPdfModal.asStateFlow()

    private val _exportPdfTransactions = MutableStateFlow<List<Transaction>>(emptyList())
    val exportPdfTransactions: StateFlow<List<Transaction>> = _exportPdfTransactions.asStateFlow()

    private val _isExportingPdf = MutableStateFlow(false)
    val isExportingPdf: StateFlow<Boolean> = _isExportingPdf.asStateFlow()

    private val _exportPdfError = MutableStateFlow<String?>(null)
    val exportPdfError: StateFlow<String?> = _exportPdfError.asStateFlow()

    private val _pinInput = MutableStateFlow("")
    val pinInput: StateFlow<String> = _pinInput.asStateFlow()

    private val _selectedLanguage = MutableStateFlow(Language.DE)
    val selectedLanguage: StateFlow<Language> = _selectedLanguage.asStateFlow()

    private val _selectedSecondaryCurrency = MutableStateFlow(SecondaryCurrency.NONE)
    val selectedSecondaryCurrency: StateFlow<SecondaryCurrency> = _selectedSecondaryCurrency.asStateFlow()

    private val _selectedAvatar = MutableStateFlow(UserAvatarConfig())
    val selectedAvatar: StateFlow<UserAvatarConfig> = _selectedAvatar.asStateFlow()

    private val _selectedRequirePinOnKiosk = MutableStateFlow(true)
    val selectedRequirePinOnKiosk: StateFlow<Boolean> = _selectedRequirePinOnKiosk.asStateFlow()

    private val _selectedBarcodeBypassPin = MutableStateFlow(false)
    val selectedBarcodeBypassPin: StateFlow<Boolean> = _selectedBarcodeBypassPin.asStateFlow()

    private var currentUserId: String? = null

    private val _currentPage = MutableStateFlow(0)
    val currentPage: StateFlow<Int> = _currentPage.asStateFlow()

    private val _pageSize = MutableStateFlow(25)
    val pageSize: StateFlow<Int> = _pageSize.asStateFlow()

    private val _totalCount = MutableStateFlow(0)
    val totalCount: StateFlow<Int> = _totalCount.asStateFlow()

    private val _totalPages = MutableStateFlow(1)
    val totalPages: StateFlow<Int> = _totalPages.asStateFlow()

    private val _relatedTransactionsMap = MutableStateFlow<Map<String, Transaction>>(emptyMap())
    val relatedTransactionsMap: StateFlow<Map<String, Transaction>> = _relatedTransactionsMap.asStateFlow()

    fun loadUserTransactions(userId: String, resetFilters: Boolean = true) {
        val sameUser = currentUserId == userId
        currentUserId = userId
        if (resetFilters) {
            _searchFilter.value = ""
            _selectedTypeFilter.value = null
            _showSettingsModal.value = false
            _currentPage.value = 0
        } else if (!sameUser) {
            _currentPage.value = 0
        }
        if (sameUser && fetchJob?.isActive == true && resetFilters) {
            return
        }
        fetchPage()
    }

    fun updateSearchFilter(query: String) {
        _searchFilter.value = query
        _currentPage.value = 0
        fetchPage()
    }

    fun selectTypeFilter(type: TransactionType?) {
        _selectedTypeFilter.value = type
        _currentPage.value = 0
        fetchPage()
    }

    fun setPage(page: Int) {
        if (page in 0 until _totalPages.value) {
            _currentPage.value = page
            fetchPage()
        }
    }

    fun setPageSize(size: Int) {
        _pageSize.value = size
        _currentPage.value = 0
        fetchPage()
    }

    private var fetchJob: Job? = null

    private fun fetchPage() {
        val userId = currentUserId ?: return
        fetchJob?.cancel()
        fetchJob = activeScope.launch {
            try {
                val paged = transactionRepository.getTransactionsByUserIdPaged(
                    userId = userId,
                    page = _currentPage.value,
                    pageSize = _pageSize.value,
                    searchQuery = _searchFilter.value,
                    typeFilter = _selectedTypeFilter.value
                )
                val items = paged.items
                _transactions.value = items
                _totalCount.value = paged.totalCount
                _totalPages.value = paged.totalPages
                _currentPage.value = paged.page

                val refIds = items.mapNotNull { it.referenceTransactionId }.toSet()
                val parentTxs = if (refIds.isNotEmpty()) transactionRepository.getTransactionsByIds(refIds.toList()) else emptyList()

                val txIds = items.map { it.id }
                val childTxs = if (txIds.isNotEmpty()) transactionRepository.getTransactionsByReferenceIds(txIds) else emptyList()

                _relatedTransactionsMap.value = (parentTxs + childTxs).associateBy { it.id }
            } catch (e: kotlinx.coroutines.CancellationException) {
                // Normal cancellation when user updates filter/page rapidly
            } catch (e: Exception) {
                AppLogger.error("TransactionHistoryViewModel", "Failed to fetch transactions for user $userId: ${e.message}", e)
            }
        }
    }

    fun openSettingsModal(user: User) {
        _pinInput.value = ""
        _selectedLanguage.value = de.joelneumann.lojinha.ui.i18n.LanguageManager.currentLanguage
        _selectedSecondaryCurrency.value = user.secondaryCurrency
        _selectedAvatar.value = user.avatar
        _selectedRequirePinOnKiosk.value = user.requirePinOnKiosk
        _selectedBarcodeBypassPin.value = user.barcodeBypassPin
        _showSettingsModal.value = true
    }

    fun closeSettingsModal() {
        _showSettingsModal.value = false
    }

    fun openExportPdfModal(userId: String) {
        _showExportPdfModal.value = true
        _exportPdfError.value = null
        activeScope.launch {
            try {
                _exportPdfTransactions.value = transactionRepository.getTransactionsByUserId(userId)
            } catch (e: Exception) {
                AppLogger.warn("TransactionHistoryViewModel", "Failed to load transactions for PDF: ${e.message}", e)
                _exportPdfTransactions.value = emptyList()
            }
        }
    }

    fun closeExportPdfModal() {
        _showExportPdfModal.value = false
        _exportPdfTransactions.value = emptyList()
        _isExportingPdf.value = false
        _exportPdfError.value = null
    }

    fun setIsExportingPdf(loading: Boolean) {
        _isExportingPdf.value = loading
    }

    fun setExportPdfError(error: String?) {
        _exportPdfError.value = error
    }

    fun updatePinInput(pin: String) {
        _pinInput.value = pin
    }

    fun updateLanguage(language: Language) {
        _selectedLanguage.value = language
    }

    fun updateSecondaryCurrency(currency: SecondaryCurrency) {
        _selectedSecondaryCurrency.value = currency
    }

    fun updateAvatar(avatar: UserAvatarConfig) {
        _selectedAvatar.value = avatar
    }

    fun updateRequirePinOnKiosk(require: Boolean) {
        _selectedRequirePinOnKiosk.value = require
    }

    fun updateBarcodeBypassPin(bypass: Boolean) {
        _selectedBarcodeBypassPin.value = bypass
    }

    fun saveUserSettings(user: User, removePin: Boolean = false, onSaved: (User) -> Unit) {
        val updatedPin = when {
            removePin -> null
            _pinInput.value.isNotBlank() -> de.joelneumann.lojinha.security.PasswordHasher.hash(_pinInput.value.trim())
            else -> user.pin
        }
        val effectiveRequirePin = if (updatedPin == null) true else _selectedRequirePinOnKiosk.value
        val hasBarcode = !user.userBarcode.isNullOrBlank() || !user.userBarcodeNumber.isNullOrBlank()
        val effectiveBarcodeBypassPin = if (updatedPin == null || !effectiveRequirePin || !hasBarcode) {
            false
        } else {
            _selectedBarcodeBypassPin.value
        }
        val updated = user.copy(
            pin = updatedPin,
            requirePinOnKiosk = effectiveRequirePin,
            barcodeBypassPin = effectiveBarcodeBypassPin,
            language = _selectedLanguage.value,
            secondaryCurrency = _selectedSecondaryCurrency.value,
            avatar = _selectedAvatar.value
        )
        try {
            _showSettingsModal.value = false
            onSaved(updated)
        } catch (e: Exception) {
            AppLogger.error("TransactionHistoryViewModel", "Failed to save user settings: ${e.message}", e)
        }
    }

    fun resetFilters() {
        _searchFilter.value = ""
        _selectedTypeFilter.value = null
        _currentPage.value = 0
        _showSettingsModal.value = false
        fetchPage()
    }

    override fun onCleared() {
        super.onCleared()
        fetchJob?.cancel()
        _transactions.value = emptyList()
        _searchFilter.value = ""
        _selectedTypeFilter.value = null
        _currentPage.value = 0
        _showSettingsModal.value = false
    }
}
