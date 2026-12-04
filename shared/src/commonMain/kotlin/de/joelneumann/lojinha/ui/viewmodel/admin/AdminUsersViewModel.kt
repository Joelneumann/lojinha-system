package de.joelneumann.lojinha.ui.viewmodel.admin

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import de.joelneumann.lojinha.domain.model.Language
import de.joelneumann.lojinha.domain.model.SystemSettings
import de.joelneumann.lojinha.domain.model.Transaction
import de.joelneumann.lojinha.domain.model.TransactionItem
import de.joelneumann.lojinha.domain.model.TransactionType
import de.joelneumann.lojinha.domain.model.UnitType
import de.joelneumann.lojinha.domain.model.User
import de.joelneumann.lojinha.domain.repository.SettingsRepository
import de.joelneumann.lojinha.domain.repository.TransactionRepository
import de.joelneumann.lojinha.domain.repository.UserRepository
import de.joelneumann.lojinha.ui.i18n.I18n
import de.joelneumann.lojinha.ui.i18n.LanguageManager
import de.joelneumann.lojinha.util.AppLogger
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import de.joelneumann.lojinha.ui.utils.findUserIdentifierConflict
import de.joelneumann.lojinha.ui.utils.generateUuid
import de.joelneumann.lojinha.ui.utils.isReservedAdminName
import de.joelneumann.lojinha.ui.utils.sortedByAccentInsensitive
import kotlin.random.Random

class AdminUsersViewModel(
    private val userRepository: UserRepository,
    private val transactionRepository: TransactionRepository,
    private val settingsRepository: SettingsRepository? = null
) : ViewModel() {

    private val _users = MutableStateFlow<List<User>>(emptyList())
    val users: StateFlow<List<User>> = _users.asStateFlow()

    private val _buyerLoginName = MutableStateFlow(SystemSettings.DEFAULT_BUYER_LOGIN_NAME)
    val buyerLoginName: StateFlow<String> = _buyerLoginName.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _editUser = MutableStateFlow<User?>(null)
    val editUser: StateFlow<User?> = _editUser.asStateFlow()

    private val _showUserModal = MutableStateFlow(false)
    val showUserModal: StateFlow<Boolean> = _showUserModal.asStateFlow()

    private val _isSavingUser = MutableStateFlow(false)
    val isSavingUser: StateFlow<Boolean> = _isSavingUser.asStateFlow()

    private val _isMutatingBalance = MutableStateFlow(false)
    val isMutatingBalance: StateFlow<Boolean> = _isMutatingBalance.asStateFlow()

    private val _customExpenseUser = MutableStateFlow<User?>(null)
    val customExpenseUser: StateFlow<User?> = _customExpenseUser.asStateFlow()

    private val _customIncomeUser = MutableStateFlow<User?>(null)
    val customIncomeUser: StateFlow<User?> = _customIncomeUser.asStateFlow()

    private val _exportPdfUser = MutableStateFlow<User?>(null)
    val exportPdfUser: StateFlow<User?> = _exportPdfUser.asStateFlow()

    private val _exportPdfTransactions = MutableStateFlow<List<Transaction>>(emptyList())
    val exportPdfTransactions: StateFlow<List<Transaction>> = _exportPdfTransactions.asStateFlow()

    private val _isExportingPdf = MutableStateFlow(false)
    val isExportingPdf: StateFlow<Boolean> = _isExportingPdf.asStateFlow()

    private val _exportResultPath = MutableStateFlow<String?>(null)
    val exportResultPath: StateFlow<String?> = _exportResultPath.asStateFlow()

    private val _exportPdfError = MutableStateFlow<String?>(null)
    val exportPdfError: StateFlow<String?> = _exportPdfError.asStateFlow()

    private val _userErrorMessage = MutableStateFlow<String?>(null)
    val userErrorMessage: StateFlow<String?> = _userErrorMessage.asStateFlow()
    val userDeleteErrorMessage: StateFlow<String?> = _userErrorMessage.asStateFlow()

    private var usersJob: Job? = null
    private var settingsJob: Job? = null

    init {
        loadData()
    }

    fun loadData() {
        usersJob?.cancel()
        usersJob = viewModelScope.launch {
            userRepository.getUsersFlow().collect { _users.value = it.sortedByAccentInsensitive { u -> u.name } }
        }
        val repo = settingsRepository ?: return
        settingsJob?.cancel()
        settingsJob = viewModelScope.launch {
            repo.getSettingsFlow().collect { settings ->
                _buyerLoginName.value = settings.effectiveBuyerLoginName
            }
        }
    }

    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun openNewUserModal() {
        _editUser.value = User(
            id = generateUuid(),
            name = "",
            balance = 0L,
            language = LanguageManager.currentLanguage
        )
        _showUserModal.value = true
    }

    fun openEditUserModal(user: User) {
        _editUser.value = user
        _showUserModal.value = true
    }

    fun closeUserModal() {
        _showUserModal.value = false
        _editUser.value = null
    }

    fun openExportPdfModal(user: User) {
        _exportPdfUser.value = user
        _exportResultPath.value = null
        _exportPdfError.value = null
        viewModelScope.launch {
            try {
                _exportPdfTransactions.value = transactionRepository.getTransactionsByUserId(user.id)
            } catch (e: Exception) {
                AppLogger.warn("AdminUsersViewModel", "Failed to load transactions for PDF export: ${e.message}", e)
                _exportPdfTransactions.value = emptyList()
            }
        }
    }

    fun closeExportPdfModal() {
        _exportPdfUser.value = null
        _exportPdfTransactions.value = emptyList()
        _exportResultPath.value = null
        _isExportingPdf.value = false
        _exportPdfError.value = null
    }

    fun setExportResultPath(path: String?) {
        _exportResultPath.value = path
    }

    fun setExportPdfError(error: String?) {
        _exportPdfError.value = error
    }

    fun setIsExportingPdf(isExporting: Boolean) {
        _isExportingPdf.value = isExporting
    }

    private suspend fun refreshUsers() {
        _users.value = userRepository.getAllUsers().sortedByAccentInsensitive { it.name }
    }

    fun saveUser(user: User, onSuccess: () -> Unit = {}) {
        if (_isSavingUser.value) return
        _isSavingUser.value = true
        viewModelScope.launch {
            try {
                val trimmedUser = user.copy(
                    name = user.name.trim(),
                    nickname = user.nickname?.trim()?.ifBlank { null }
                )
                val latestSettings = settingsRepository?.getSettings()
                val currentBuyerLoginName = latestSettings?.effectiveBuyerLoginName
                    ?: _buyerLoginName.value
                val currentDiningHallLoginName = latestSettings?.effectiveDiningHallLoginName
                    ?: SystemSettings.DEFAULT_DINING_HALL_LOGIN_NAME
                _buyerLoginName.value = currentBuyerLoginName
                if (trimmedUser.name.isReservedAdminName(currentBuyerLoginName, currentDiningHallLoginName)) {
                    _userErrorMessage.value = I18n.get().userNameReservedAdmin(currentBuyerLoginName)
                    return@launch
                }
                if (trimmedUser.nickname?.isReservedAdminName(currentBuyerLoginName, currentDiningHallLoginName) == true) {
                    _userErrorMessage.value = I18n.get().userNicknameReservedError(currentBuyerLoginName)
                    return@launch
                }
                val allUsers = userRepository.getAllUsers()
                val nameConflict = findUserIdentifierConflict(trimmedUser.name, trimmedUser.id, allUsers)
                if (nameConflict != null) {
                    _userErrorMessage.value = I18n.get().userNameAlreadyExists(nameConflict.name)
                    return@launch
                }
                val nick = trimmedUser.nickname
                if (nick != null) {
                    val nickConflict = findUserIdentifierConflict(nick, trimmedUser.id, allUsers)
                    if (nickConflict != null) {
                        _userErrorMessage.value = I18n.get().userNicknameDuplicateError
                        return@launch
                    }
                }
                userRepository.saveUser(trimmedUser)
                refreshUsers()
                closeUserModal()
                onSuccess()
            } catch (e: Exception) {
                AppLogger.error("AdminUsersViewModel", "saveUser error: ${e.message}", e)
                _userErrorMessage.value = e.message ?: I18n.get().errFailedToSaveUser
            } finally {
                _isSavingUser.value = false
            }
        }
    }

    fun toggleUserActive(user: User) {
        viewModelScope.launch {
            try {
                userRepository.saveUser(user.copy(isActive = !user.isActive))
                refreshUsers()
            } catch (e: Exception) {
                AppLogger.error("AdminUsersViewModel", "toggleUserActive error: ${e.message}", e)
                _userErrorMessage.value = e.message ?: I18n.get().errFailedToUpdateUserStatus
            }
        }
    }

    fun softDeleteUser(userId: String) {
        viewModelScope.launch {
            try {
                userRepository.softDeleteUser(userId)
                refreshUsers()
            } catch (e: Exception) {
                AppLogger.error("AdminUsersViewModel", "softDeleteUser error: ${e.message}", e)
                _userErrorMessage.value = e.message ?: I18n.get().errFailedToDeleteUser
            }
        }
    }

    fun restoreUser(userId: String) {
        viewModelScope.launch {
            try {
                val allUsers = userRepository.getAllUsers()
                val target = allUsers.find { it.id == userId }
                if (target != null) {
                    val latestSettings = settingsRepository?.getSettings()
                    val currentBuyerLoginName = latestSettings?.effectiveBuyerLoginName
                        ?: _buyerLoginName.value
                    val currentDiningHallLoginName = latestSettings?.effectiveDiningHallLoginName
                        ?: SystemSettings.DEFAULT_DINING_HALL_LOGIN_NAME
                    _buyerLoginName.value = currentBuyerLoginName
                    if (target.name.isReservedAdminName(currentBuyerLoginName, currentDiningHallLoginName)) {
                        _userErrorMessage.value = I18n.get().userNameReservedAdmin(currentBuyerLoginName)
                        return@launch
                    }
                    if (target.nickname?.isReservedAdminName(currentBuyerLoginName, currentDiningHallLoginName) == true) {
                        _userErrorMessage.value = I18n.get().userNicknameReservedError(currentBuyerLoginName)
                        return@launch
                    }
                    val nameConflict = findUserIdentifierConflict(target.name, userId, allUsers)
                    if (nameConflict != null) {
                        _userErrorMessage.value = I18n.get().userNameAlreadyExists(nameConflict.name)
                        return@launch
                    }
                    val nick = target.nickname
                    if (nick != null) {
                        val nickConflict = findUserIdentifierConflict(nick, userId, allUsers)
                        if (nickConflict != null) {
                            _userErrorMessage.value = I18n.get().userNicknameDuplicateError
                            return@launch
                        }
                    }
                }
                userRepository.restoreUser(userId)
                refreshUsers()
            } catch (e: Exception) {
                AppLogger.error("AdminUsersViewModel", "restoreUser error: ${e.message}", e)
                _userErrorMessage.value = e.message ?: I18n.get().errFailedToRestoreUser
            }
        }
    }

    fun clearUserDeleteError() {
        _userErrorMessage.value = null
    }

    fun clearUserError() {
        _userErrorMessage.value = null
    }

    fun openCustomExpenseModal(user: User) {
        _customExpenseUser.value = user
    }

    fun closeCustomExpenseModal() {
        _customExpenseUser.value = null
    }

    fun submitCustomExpense(user: User, amountCents: Long, description: String, onSuccess: () -> Unit = {}) {
        if (_isMutatingBalance.value) return
        _isMutatingBalance.value = true
        val absCents = kotlin.math.abs(amountCents)
        val deltaCents = -absCents
        val txType = TransactionType.ADMIN_WITHDRAWAL
        val nowMillis = de.joelneumann.lojinha.ui.utils.currentTimeMillis()
        val txId = generateUuid()

        val items = listOf(
            TransactionItem(
                productId = "custom",
                productName = description,
                unitType = UnitType.PIECE,
                quantity = 1L,
                unitPriceAtPurchase = absCents
            )
        )

        val balBefore = user.balance
        val balAfter = user.balance + deltaCents

        val tx = Transaction(
            id = txId,
            userId = user.id,
            userNameSnapshot = user.name,
            timestamp = nowMillis,
            type = txType,
            note = description,
            totalAmount = deltaCents,
            items = items,
            userBalanceBefore = balBefore,
            userBalanceAfter = balAfter
        )

        viewModelScope.launch {
            try {
                transactionRepository.executeAtomicTransaction(tx, deltaCents, emptyMap())
                refreshUsers()
                closeCustomExpenseModal()
                onSuccess()
            } catch (e: Exception) {
                AppLogger.error("AdminUsersViewModel", "submitCustomExpense error: ${e.message}", e)
                _userErrorMessage.value = e.message ?: I18n.get().errFailedToSaveUser
            } finally {
                _isMutatingBalance.value = false
            }
        }
    }

    fun openCustomIncomeModal(user: User) {
        _customIncomeUser.value = user
    }

    fun closeCustomIncomeModal() {
        _customIncomeUser.value = null
    }

    fun submitCustomIncome(user: User, amountCents: Long, comment: String, onSuccess: () -> Unit = {}) {
        if (_isMutatingBalance.value) return
        _isMutatingBalance.value = true
        val absCents = kotlin.math.abs(amountCents)
        val deltaCents = absCents
        val txType = TransactionType.ADMIN_DEPOSIT
        val nowMillis = de.joelneumann.lojinha.ui.utils.currentTimeMillis()
        val txId = generateUuid()

        val items = listOf(
            TransactionItem(
                productId = "custom",
                productName = comment,
                unitType = UnitType.PIECE,
                quantity = 1L,
                unitPriceAtPurchase = absCents
            )
        )

        val balBefore = user.balance
        val balAfter = user.balance + deltaCents

        val tx = Transaction(
            id = txId,
            userId = user.id,
            userNameSnapshot = user.name,
            timestamp = nowMillis,
            type = txType,
            note = comment,
            totalAmount = deltaCents,
            items = items,
            userBalanceBefore = balBefore,
            userBalanceAfter = balAfter
        )

        viewModelScope.launch {
            try {
                transactionRepository.executeAtomicTransaction(tx, deltaCents, emptyMap())
                refreshUsers()
                closeCustomIncomeModal()
                onSuccess()
            } catch (e: Exception) {
                AppLogger.error("AdminUsersViewModel", "submitCustomIncome error: ${e.message}", e)
                _userErrorMessage.value = e.message ?: I18n.get().errFailedToSaveUser
            } finally {
                _isMutatingBalance.value = false
            }
        }
    }

    fun adjustUserBalance(userId: String, userName: String, centsDelta: Long, note: String) {
        if (_isMutatingBalance.value) return
        _isMutatingBalance.value = true
        val isDeposit = centsDelta > 0
        val txType = if (isDeposit) TransactionType.ADMIN_DEPOSIT else TransactionType.ADMIN_WITHDRAWAL
        val nowMillis = de.joelneumann.lojinha.ui.utils.currentTimeMillis()
        val txId = generateUuid()

        viewModelScope.launch {
            try {
                val user = userRepository.getUserById(userId)
                val balBefore = user?.balance ?: 0L
                val balAfter = balBefore + centsDelta

                val tx = Transaction(
                    id = txId,
                    userId = userId,
                    userNameSnapshot = userName,
                    timestamp = nowMillis,
                    type = txType,
                    note = note.ifBlank { if (isDeposit) "SYSNOTE|ADMIN_DEPOSIT" else "SYSNOTE|ADMIN_DEBIT" },
                    totalAmount = centsDelta,
                    items = emptyList(),
                    userBalanceBefore = balBefore,
                    userBalanceAfter = balAfter
                )

                transactionRepository.executeAtomicTransaction(tx, centsDelta, emptyMap())
                refreshUsers()
            } catch (e: Exception) {
                AppLogger.error("AdminUsersViewModel", "adjustUserBalance error: ${e.message}", e)
                _userErrorMessage.value = e.message ?: I18n.get().errFailedToSaveUser
            } finally {
                _isMutatingBalance.value = false
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        _users.value = emptyList()
        _searchQuery.value = ""
        closeCustomExpenseModal()
        closeCustomIncomeModal()
    }
}
