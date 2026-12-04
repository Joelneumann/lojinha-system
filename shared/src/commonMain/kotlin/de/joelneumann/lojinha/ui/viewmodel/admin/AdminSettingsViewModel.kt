package de.joelneumann.lojinha.ui.viewmodel.admin

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import de.joelneumann.lojinha.data.service.CurrencyRateService
import de.joelneumann.lojinha.data.service.OneDriveBackupService
import de.joelneumann.lojinha.domain.model.DeviceCodeResponse
import de.joelneumann.lojinha.domain.model.BackupRoutine
import de.joelneumann.lojinha.domain.model.BackupFileType
import de.joelneumann.lojinha.domain.model.BackupWriteMode
import de.joelneumann.lojinha.domain.model.CsvImportResult
import de.joelneumann.lojinha.domain.model.SystemSettings
import de.joelneumann.lojinha.domain.model.User
import de.joelneumann.lojinha.domain.repository.BackupRepository
import de.joelneumann.lojinha.domain.repository.SettingsRepository
import de.joelneumann.lojinha.domain.repository.UserRepository
import de.joelneumann.lojinha.ui.i18n.I18n
import de.joelneumann.lojinha.ui.utils.PlatformFile
import de.joelneumann.lojinha.ui.utils.findUserIdentifierConflict
import de.joelneumann.lojinha.ui.utils.isReservedAdminOnlyName
import de.joelneumann.lojinha.ui.utils.normalizeUserName
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class AdminSettingsViewModel(
    private val settingsRepository: SettingsRepository,
    private val backupRepository: BackupRepository? = null,
    private val onRunRoutineNow: (suspend (BackupRoutine) -> Unit)? = null,
    private val onExecuteBackupNowLocal: (suspend (destinationPath: String, fileType: BackupFileType, writeMode: BackupWriteMode) -> List<String>)? = null,
    private val oneDriveBackupService: OneDriveBackupService? = null,
    private val currencyRateService: CurrencyRateService? = null,
    private val onPreviewCsvImport: (suspend (PlatformFile, String) -> CsvImportResult)? = null,
    private val onExecuteCsvImport: (suspend (PlatformFile, String) -> CsvImportResult)? = null,
    private val onExecuteDbRestore: (suspend (file: PlatformFile, preserveExistingRoutines: Boolean, preserveCurrentAdminPassword: Boolean) -> Unit)? = null,
    private val onExecuteWipeData: (suspend (preserveBackupRoutines: Boolean, preserveAdminPassword: Boolean) -> Unit)? = null,
    private val onExportSupportBundle: (suspend (prepareEmail: Boolean, recipientEmail: String) -> Unit)? = null,
    private val onOpenLogFolder: (() -> Unit)? = null,
    val logDirectoryPath: String = "",
    private val getLogFolderSizeFormatted: (() -> String)? = null,
    private val onOpenVeggieImagesFolder: (() -> Unit)? = null,
    val veggieImagesDirectoryPath: String = "",
    val serverUrls: List<String> = emptyList(),
    private val onExitApplication: (() -> Unit)? = null,
    private val userRepository: UserRepository? = null
) : ViewModel() {

    private val _settings = MutableStateFlow(SystemSettings())
    val settings: StateFlow<SystemSettings> = _settings.asStateFlow()

    private val _users = MutableStateFlow<List<User>>(emptyList())
    val users: StateFlow<List<User>> = _users.asStateFlow()

    private val _isFetchingRates = MutableStateFlow(false)
    val isFetchingRates: StateFlow<Boolean> = _isFetchingRates.asStateFlow()

    private val _showOneDriveAuthDialog = MutableStateFlow(false)
    val showOneDriveAuthDialog: StateFlow<Boolean> = _showOneDriveAuthDialog.asStateFlow()

    private val _oneDriveAuthStatus = MutableStateFlow("Waiting for authorization...")
    val oneDriveAuthStatus: StateFlow<String> = _oneDriveAuthStatus.asStateFlow()

    private var oneDriveAuthJob: Job? = null

    private val _routines = MutableStateFlow<List<BackupRoutine>>(emptyList())
    val routines: StateFlow<List<BackupRoutine>> = _routines.asStateFlow()

    private val _editingRoutine = MutableStateFlow<BackupRoutine?>(null)
    val editingRoutine: StateFlow<BackupRoutine?> = _editingRoutine.asStateFlow()

    private val _showRoutineDialog = MutableStateFlow(false)
    val showRoutineDialog: StateFlow<Boolean> = _showRoutineDialog.asStateFlow()

    private val _showBackupNowLocalDialog = MutableStateFlow(false)
    val showBackupNowLocalDialog: StateFlow<Boolean> = _showBackupNowLocalDialog.asStateFlow()

    private val _isExecutingBackupNow = MutableStateFlow(false)
    val isExecutingBackupNow: StateFlow<Boolean> = _isExecutingBackupNow.asStateFlow()

    private val _lastLocalBackupPath = MutableStateFlow("")
    val lastLocalBackupPath: StateFlow<String> = _lastLocalBackupPath.asStateFlow()

    private val _routineToDelete = MutableStateFlow<BackupRoutine?>(null)
    val routineToDelete: StateFlow<BackupRoutine?> = _routineToDelete.asStateFlow()

    private val _routineToToggle = MutableStateFlow<Pair<BackupRoutine, Boolean>?>(null)
    val routineToToggle: StateFlow<Pair<BackupRoutine, Boolean>?> = _routineToToggle.asStateFlow()

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()

    private val _activeRestoreDbFile = MutableStateFlow<PlatformFile?>(null)
    val activeRestoreDbFile: StateFlow<PlatformFile?> = _activeRestoreDbFile.asStateFlow()

    private val _showWipeDataDialog = MutableStateFlow(false)
    val showWipeDataDialog: StateFlow<Boolean> = _showWipeDataDialog.asStateFlow()

    private val _csvImportPreview = MutableStateFlow<Pair<PlatformFile, CsvImportResult>?>(null)
    val csvImportPreview: StateFlow<Pair<PlatformFile, CsvImportResult>?> = _csvImportPreview.asStateFlow()

    private val _csvImportType = MutableStateFlow("Products") // "Products" or "Users"
    val csvImportType: StateFlow<String> = _csvImportType.asStateFlow()

    private val _isRestoringDb = MutableStateFlow(false)
    val isRestoringDb: StateFlow<Boolean> = _isRestoringDb.asStateFlow()

    private val _isWipingData = MutableStateFlow(false)
    val isWipingData: StateFlow<Boolean> = _isWipingData.asStateFlow()

    private val _isImportingCsv = MutableStateFlow(false)
    val isImportingCsv: StateFlow<Boolean> = _isImportingCsv.asStateFlow()

    private val _showOneDriveDisconnectDialog = MutableStateFlow(false)
    val showOneDriveDisconnectDialog: StateFlow<Boolean> = _showOneDriveDisconnectDialog.asStateFlow()

    private val _showOneDriveSuccessDialog = MutableStateFlow<String?>(null)
    val showOneDriveSuccessDialog: StateFlow<String?> = _showOneDriveSuccessDialog.asStateFlow()

    private val _logFolderSize = MutableStateFlow("")
    val logFolderSize: StateFlow<String> = _logFolderSize.asStateFlow()

    init {
        loadSettings()
        loadRoutines()
        loadUsers()
        refreshLogSize()
    }

    fun refreshLogSize() {
        getLogFolderSizeFormatted?.let {
            _logFolderSize.value = it()
        }
    }

    fun exportSupportBundle(prepareEmail: Boolean, recipientEmail: String) {
        viewModelScope.launch {
            try {
                _statusMessage.value = null
                _errorMessage.value = null
                onExportSupportBundle?.invoke(prepareEmail, recipientEmail)
                _statusMessage.value = if (prepareEmail) I18n.get().statusDiagnosticBundleExportedWithEmail else I18n.get().statusDiagnosticBundleExported
                refreshLogSize()
            } catch (e: Exception) {
                _errorMessage.value = "Failed to export diagnostic bundle: ${e.message}"
            }
        }
    }

    fun openLogFolder() {
        try {
            onOpenLogFolder?.invoke()
        } catch (e: Exception) {
            _errorMessage.value = "Could not open log folder: ${e.message}"
        }
    }

    fun openVeggieImagesFolder() {
        try {
            onOpenVeggieImagesFolder?.invoke()
        } catch (e: Exception) {
            _errorMessage.value = "Could not open veggie images folder: ${e.message}"
        }
    }

    private val _showExitConfirmationDialog = MutableStateFlow(false)
    val showExitConfirmationDialog: StateFlow<Boolean> = _showExitConfirmationDialog.asStateFlow()

    fun openExitConfirmationDialog() {
        _showExitConfirmationDialog.value = true
    }

    fun dismissExitConfirmationDialog() {
        _showExitConfirmationDialog.value = false
    }

    fun confirmExitApplication() {
        _showExitConfirmationDialog.value = false
        onExitApplication?.invoke()
    }

    private var settingsJob: Job? = null
    private var routinesJob: Job? = null
    private var usersJob: Job? = null

    fun loadSettings() {
        settingsJob?.cancel()
        settingsJob = viewModelScope.launch {
            settingsRepository.getSettingsFlow().collect {
                _settings.value = it
            }
        }
    }

    fun loadRoutines() {
        val repo = backupRepository ?: return
        routinesJob?.cancel()
        routinesJob = viewModelScope.launch {
            repo.getBackupsFlow().collect {
                _routines.value = it
            }
        }
    }

    fun loadUsers() {
        val repo = userRepository ?: return
        usersJob?.cancel()
        usersJob = viewModelScope.launch {
            repo.getUsersFlow().collect {
                _users.value = it
            }
        }
    }

    fun updateSystemSettings(newSettings: SystemSettings) {
        viewModelScope.launch {
            _statusMessage.value = null
            _errorMessage.value = null
            val cleanBuyerName = newSettings.buyerLoginName.trim()
            if (cleanBuyerName.isBlank()) {
                _errorMessage.value = I18n.get().buyerLoginNameEmptyError
                return@launch
            }
            if (cleanBuyerName.length > SystemSettings.MAX_BUYER_LOGIN_NAME_LENGTH) {
                _errorMessage.value = I18n.get().buyerLoginNameTooLongError
                return@launch
            }
            if (cleanBuyerName.isReservedAdminOnlyName()) {
                _errorMessage.value = I18n.get().buyerLoginNameReservedAdminError
                return@launch
            }
            val cleanDiningHallName = newSettings.diningHallLoginName.trim()
            if (cleanDiningHallName.isBlank()) {
                _errorMessage.value = I18n.get().diningHallLoginNameEmptyError
                return@launch
            }
            if (cleanDiningHallName.length > SystemSettings.MAX_DINING_HALL_LOGIN_NAME_LENGTH) {
                _errorMessage.value = I18n.get().diningHallLoginNameTooLongError
                return@launch
            }
            if (cleanDiningHallName.isReservedAdminOnlyName()) {
                _errorMessage.value = I18n.get().diningHallLoginNameReservedAdminError
                return@launch
            }
            if (cleanBuyerName.normalizeUserName() == cleanDiningHallName.normalizeUserName()) {
                _errorMessage.value = I18n.get().diningHallLoginNameConflictBuyerError
                return@launch
            }
            val currentUsers = userRepository?.getAllUsers() ?: _users.value
            val conflictUser = findUserIdentifierConflict(
                candidateIdentifier = cleanBuyerName,
                excludeUserId = "",
                allUsers = currentUsers
            )
            if (conflictUser != null) {
                _errorMessage.value = I18n.get().buyerLoginNameDuplicateUserError(conflictUser.name)
                return@launch
            }
            val diningHallConflictUser = findUserIdentifierConflict(
                candidateIdentifier = cleanDiningHallName,
                excludeUserId = "",
                allUsers = currentUsers
            )
            if (diningHallConflictUser != null) {
                _errorMessage.value = I18n.get().diningHallLoginNameDuplicateUserError(diningHallConflictUser.name)
                return@launch
            }
            settingsRepository.updateSettings(
                newSettings.copy(
                    buyerLoginName = cleanBuyerName,
                    diningHallLoginName = cleanDiningHallName
                )
            )
            _statusMessage.value = I18n.get().statusSystemSettingsUpdated
        }
    }

    fun fetchExchangeRates(onSuccess: ((Double, Double) -> Unit)? = null) {
        if (_isFetchingRates.value) return
        val service = currencyRateService ?: run {
            _errorMessage.value = "${I18n.get().errorFailedToFetchRates}: Service not available"
            return
        }
        viewModelScope.launch {
            _isFetchingRates.value = true
            _statusMessage.value = null
            _errorMessage.value = null
            try {
                val result = service.fetchRates()
                result.fold(
                    onSuccess = { rates ->
                        val current = _settings.value
                        val updated = current.copy(
                            usdExchangeRate = rates.usdRate,
                            eurExchangeRate = rates.eurRate,
                            lastExchangeRateUpdateTimestamp = rates.timestamp
                        )
                        settingsRepository.updateSettings(updated)
                        _statusMessage.value = I18n.get().statusRatesUpdatedSuccess(rates.usdRate, rates.eurRate, rates.provider)
                        onSuccess?.invoke(rates.usdRate, rates.eurRate)
                    },
                    onFailure = { error ->
                        _errorMessage.value = "${I18n.get().errorFailedToFetchRates}: ${error.message}"
                    }
                )
            } catch (e: Exception) {
                _errorMessage.value = "${I18n.get().errorFailedToFetchRates}: ${e.message}"
            } finally {
                _isFetchingRates.value = false
            }
        }
    }

    fun clearStatusMessages() {
        _statusMessage.value = null
        _errorMessage.value = null
    }

    fun openCreateRoutineDialog() {
        _editingRoutine.value = null
        _showRoutineDialog.value = true
    }

    fun openEditRoutineDialog(routine: BackupRoutine) {
        _editingRoutine.value = routine
        _showRoutineDialog.value = true
    }

    fun closeRoutineDialog() {
        _editingRoutine.value = null
        _showRoutineDialog.value = false
    }

    fun saveBackupRoutine(routine: BackupRoutine) {
        viewModelScope.launch {
            if (backupRepository != null) {
                backupRepository.saveBackupRoutine(routine)
            } else {
                val currentList = _routines.value.toMutableList()
                val index = currentList.indexOfFirst { it.id == routine.id }
                if (index >= 0) {
                    currentList[index] = routine
                } else {
                    currentList.add(routine)
                }
                _routines.value = currentList
            }
            closeRoutineDialog()
            _statusMessage.value = "Backup routine saved: '${routine.name}'"
        }
    }

    fun requestDeleteRoutine(routine: BackupRoutine) {
        _routineToDelete.value = routine
    }

    fun confirmDeleteRoutine() {
        val target = _routineToDelete.value ?: return
        viewModelScope.launch {
            if (backupRepository != null) {
                backupRepository.deleteBackupRoutine(target.id)
            } else {
                _routines.value = _routines.value.filter { it.id != target.id }
            }
            _routineToDelete.value = null
            _statusMessage.value = "Backup routine '${target.name}' removed."
        }
    }

    fun cancelDeleteRoutine() {
        _routineToDelete.value = null
    }

    fun requestToggleRoutine(routine: BackupRoutine, enabled: Boolean) {
        _routineToToggle.value = routine to enabled
    }

    fun confirmToggleRoutine() {
        val pair = _routineToToggle.value ?: return
        val routine = pair.first
        val targetState = pair.second
        viewModelScope.launch {
            val updated = routine.copy(isEnabled = targetState)
            if (backupRepository != null) {
                backupRepository.saveBackupRoutine(updated)
            } else {
                _routines.value = _routines.value.map {
                    if (it.id == routine.id) updated else it
                }
            }
            _routineToToggle.value = null
            _statusMessage.value = "Backup routine '${routine.name}' ${if (targetState) "enabled" else "disabled"}."
        }
    }

    fun cancelToggleRoutine() {
        _routineToToggle.value = null
    }

    fun runRoutineNow(routine: BackupRoutine) {
        viewModelScope.launch {
            try {
                onRunRoutineNow?.invoke(routine)
                _statusMessage.value = "Triggered routine '${routine.name}'."
            } catch (e: Exception) {
                _errorMessage.value = "Failed to run routine '${routine.name}': ${e.message}"
            }
        }
    }

    fun openBackupNowLocalDialog() {
        _showBackupNowLocalDialog.value = true
    }

    fun closeBackupNowLocalDialog() {
        _showBackupNowLocalDialog.value = false
    }

    fun executeBackupNowLocal(
        destinationPath: String,
        fileType: BackupFileType,
        writeMode: BackupWriteMode = BackupWriteMode.CREATE_NEW_FILE
    ) {
        val trimmedPath = destinationPath.trim()
        if (trimmedPath.isBlank()) {
            _errorMessage.value = I18n.get().pleaseSelectDestinationFolder
            return
        }

        viewModelScope.launch {
            _isExecutingBackupNow.value = true
            _statusMessage.value = null
            _errorMessage.value = null
            try {
                val generated = onExecuteBackupNowLocal?.invoke(trimmedPath, fileType, writeMode) ?: listOf("backup")
                _lastLocalBackupPath.value = trimmedPath
                _showBackupNowLocalDialog.value = false
                _statusMessage.value = I18n.get().statusBackupNowSuccess(generated.size, trimmedPath)
            } catch (e: Exception) {
                _errorMessage.value = "Failed to create local backup: ${e.message}"
            } finally {
                _isExecutingBackupNow.value = false
            }
        }
    }

    fun setRestoreDbFile(file: PlatformFile?) {
        _activeRestoreDbFile.value = file
    }

    fun setShowWipeDataDialog(show: Boolean) {
        _showWipeDataDialog.value = show
    }

    private var csvPreviewJob: Job? = null

    fun prepareCsvImport(file: PlatformFile, type: String) {
        _csvImportType.value = type
        csvPreviewJob?.cancel()
        csvPreviewJob = viewModelScope.launch {
            try {
                val previewResult = if (onPreviewCsvImport != null) {
                    onPreviewCsvImport.invoke(file, type)
                } else {
                    CsvImportResult(
                        totalProcessed = 0,
                        addedCount = 0,
                        updatedCount = 0,
                        strippedBarcodesCount = 0,
                        errors = listOf("CSV import preview not supported."),
                        warnings = emptyList()
                    )
                }
                _csvImportPreview.value = file to previewResult
            } catch (e: Exception) {
                _errorMessage.value = "Failed to preview CSV: ${e.message}"
            }
        }
    }

    fun executeCsvImport() {
        val preview = _csvImportPreview.value ?: return
        if (_isImportingCsv.value) return
        _isImportingCsv.value = true
        val file = preview.first
        val type = _csvImportType.value
        viewModelScope.launch {
            try {
                if (onExecuteCsvImport != null) {
                    val result = onExecuteCsvImport.invoke(file, type)
                    if (result.errors.isNotEmpty()) {
                        _errorMessage.value = "Import finished with errors: ${result.errors.joinToString(", ")}"
                    } else {
                        val localizedType = when (type.lowercase()) {
                            "products" -> I18n.get().csvTypeProducts
                            "veggieproducts" -> I18n.get().csvTypeVeggieProducts
                            "users" -> I18n.get().csvTypeUsers
                            else -> type
                        }
                        _statusMessage.value = I18n.get().statusCsvImportSuccess(result.totalProcessed, localizedType, result.addedCount, result.updatedCount)
                    }
                } else {
                    _statusMessage.value = "Import executed for ${file.name}."
                }
                _csvImportPreview.value = null
            } catch (e: Exception) {
                _errorMessage.value = "Import failed: ${e.message}"
                _csvImportPreview.value = null
            } finally {
                _isImportingCsv.value = false
            }
        }
    }

    fun executeDbRestore(file: PlatformFile, preserveExistingRoutines: Boolean = false, preserveCurrentAdminPassword: Boolean = true) {
        if (_isRestoringDb.value) return
        _isRestoringDb.value = true
        viewModelScope.launch {
            try {
                if (onExecuteDbRestore != null) {
                    onExecuteDbRestore.invoke(file, preserveExistingRoutines, preserveCurrentAdminPassword)
                    _statusMessage.value = "Database restored successfully from ${file.name}."
                } else {
                    _statusMessage.value = "Database restore requested for ${file.name}."
                }
                _activeRestoreDbFile.value = null
            } catch (e: Exception) {
                _errorMessage.value = "Restore failed: ${e.message}"
                _activeRestoreDbFile.value = null
            } finally {
                _isRestoringDb.value = false
            }
        }
    }

    fun executeWipeData(preserveBackupRoutines: Boolean = true, preserveAdminPassword: Boolean = true) {
        if (_isWipingData.value) return
        _isWipingData.value = true
        viewModelScope.launch {
            try {
                if (onExecuteWipeData != null) {
                    onExecuteWipeData.invoke(preserveBackupRoutines, preserveAdminPassword)
                    _statusMessage.value = "Factory Reset completed."
                } else {
                    _statusMessage.value = "Factory Reset completed."
                }
                _showWipeDataDialog.value = false
            } catch (e: Exception) {
                _errorMessage.value = "Factory Reset failed: ${e.message}"
                _showWipeDataDialog.value = false
            } finally {
                _isWipingData.value = false
            }
        }
    }

    fun clearCsvImportPreview() {
        _csvImportPreview.value = null
    }

    fun startOneDriveAuth() {
        val service = oneDriveBackupService ?: run {
            _errorMessage.value = "OneDrive backup service is unavailable."
            return
        }
        val clientId = _settings.value.oneDriveClientId.ifBlank { "202e1c94-b152-4751-b0e6-a2a4b8eb4901" }

        val tenant = _settings.value.oneDriveTenant.ifBlank { "common" }

        _showOneDriveAuthDialog.value = true
        _oneDriveAuthStatus.value = "Initializing browser login..."

        oneDriveAuthJob?.cancel()
        oneDriveAuthJob = viewModelScope.launch {
            val tokenRes = service.startPkceAuth(
                clientId = clientId,
                tenant = tenant,
                onStatusUpdate = { status -> _oneDriveAuthStatus.value = status }
            )

            val tokenData = tokenRes.getOrNull()
            if (tokenData?.refreshToken != null && tokenData.accessToken != null) {
                val profileRes = service.fetchUserProfile(tokenData.accessToken)
                val profile = profileRes.getOrNull()
                val email = profile?.mail ?: profile?.userPrincipalName
                val name = profile?.displayName

                val updatedSettings = _settings.value.copy(
                    oneDriveRefreshToken = tokenData.refreshToken,
                    oneDriveAccountEmail = email,
                    oneDriveAccountName = name
                )
                settingsRepository.updateSettings(updatedSettings)
                _settings.value = updatedSettings
                _showOneDriveAuthDialog.value = false
                _showOneDriveSuccessDialog.value = email ?: "User"
                _statusMessage.value = "✓ Connected to OneDrive as ${email ?: "User"}."
            } else {
                val err = tokenRes.exceptionOrNull()?.message ?: "Authorization failed."
                _oneDriveAuthStatus.value = err
                _errorMessage.value = err
            }
        }
    }

    fun cancelOneDriveAuth() {
        oneDriveAuthJob?.cancel()
        oneDriveAuthJob = null
        _showOneDriveAuthDialog.value = false
    }

    fun requestDisconnectOneDrive() {
        _showOneDriveDisconnectDialog.value = true
    }

    fun cancelDisconnectOneDrive() {
        _showOneDriveDisconnectDialog.value = false
    }

    fun confirmDisconnectOneDrive() {
        _showOneDriveDisconnectDialog.value = false
        disconnectOneDrive()
    }

    fun dismissOneDriveSuccessDialog() {
        _showOneDriveSuccessDialog.value = null
    }

    fun disconnectOneDrive() {
        viewModelScope.launch {
            val updatedSettings = _settings.value.copy(
                oneDriveRefreshToken = null,
                oneDriveAccountEmail = null,
                oneDriveAccountName = null
            )
            settingsRepository.updateSettings(updatedSettings)
            _settings.value = updatedSettings
            _statusMessage.value = "Disconnected OneDrive account."
        }
    }

    fun updateOneDriveClientId(clientId: String) {
        viewModelScope.launch {
            val updatedSettings = _settings.value.copy(oneDriveClientId = clientId)
            settingsRepository.updateSettings(updatedSettings)
            _settings.value = updatedSettings
        }
    }

    fun updateOneDriveTenant(tenant: String) {
        viewModelScope.launch {
            val updatedSettings = _settings.value.copy(oneDriveTenant = tenant)
            settingsRepository.updateSettings(updatedSettings)
            _settings.value = updatedSettings
        }
    }

    override fun onCleared() {
        super.onCleared()
        _statusMessage.value = null
        _showRoutineDialog.value = false
    }
}
