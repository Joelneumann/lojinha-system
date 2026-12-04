package de.joelneumann.lojinha.ui.screens.admin

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import de.joelneumann.lojinha.AppVersion
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.*
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.ui.input.key.*
import de.joelneumann.lojinha.ui.components.general.AppVerticalScrollbar
import de.joelneumann.lojinha.ui.utils.pageDown
import de.joelneumann.lojinha.ui.utils.pageUp
import kotlinx.coroutines.launch
import de.joelneumann.lojinha.ui.components.admin.*
import de.joelneumann.lojinha.ui.theme.*
import de.joelneumann.lojinha.ui.utils.Formatting
import de.joelneumann.lojinha.ui.utils.PlatformFile
import de.joelneumann.lojinha.ui.utils.pickFile
import de.joelneumann.lojinha.ui.utils.pickFolder
import de.joelneumann.lojinha.domain.model.SystemSettings
import de.joelneumann.lojinha.domain.scale.ScaleService
import de.joelneumann.lojinha.ui.components.general.ScalePollingEffect
import de.joelneumann.lojinha.ui.components.general.ScaleStatusBar
import de.joelneumann.lojinha.ui.i18n.I18n
import de.joelneumann.lojinha.ui.utils.confirmationDialogKeys
import de.joelneumann.lojinha.ui.utils.findUserIdentifierConflict
import de.joelneumann.lojinha.ui.utils.isReservedAdminOnlyName
import de.joelneumann.lojinha.ui.utils.normalizeUserName
import androidx.compose.ui.window.DialogProperties
import de.joelneumann.lojinha.ui.viewmodel.admin.AdminSettingsViewModel

private fun formatCentsToInput(cents: Long): String {
    val isWhole = (cents % 100L) == 0L
    return if (isWhole) {
        (cents / 100L).toString()
    } else {
        val reais = cents / 100L
        val remainder = kotlin.math.abs(cents % 100L).toString().padStart(2, '0')
        "$reais,$remainder"
    }
}

private fun parseBrlInputToCents(input: String): Long? {
    val cleaned = input.trim().replace(',', '.')
    if (cleaned.isBlank()) return null
    val valueDouble = cleaned.toDoubleOrNull() ?: return null
    if (!valueDouble.isFinite()) return null
    return kotlin.math.round(valueDouble * 100.0).toLong()
}

@Composable
fun AdminSettingsTabScreen(
    viewModel: AdminSettingsViewModel,
    onUnsavedStateChanged: (Boolean) -> Unit,
    onRegisterPageScroller: (((Boolean) -> Boolean) -> Unit)? = null,
    scaleService: ScaleService? = null
) {
    val strings = I18n.current
    @Suppress("DEPRECATION")
    val clipboardManager = LocalClipboardManager.current
    var copiedUrl by remember { mutableStateOf<String?>(null) }
    val settings by viewModel.settings.collectAsState()
    val existingUsers by viewModel.users.collectAsState()
    val statusMessage by viewModel.statusMessage.collectAsState()
    val errorMessage by viewModel.errorMessage.collectAsState()
    val isFetchingRates by viewModel.isFetchingRates.collectAsState()
    val activeRestoreDbFile by viewModel.activeRestoreDbFile.collectAsState()
    val showWipeDataDialog by viewModel.showWipeDataDialog.collectAsState()
    val csvImportPreview by viewModel.csvImportPreview.collectAsState()
    val csvImportType by viewModel.csvImportType.collectAsState()
    val isRestoringDb by viewModel.isRestoringDb.collectAsState()
    val isWipingData by viewModel.isWipingData.collectAsState()
    val isImportingCsv by viewModel.isImportingCsv.collectAsState()
    val logFolderSize by viewModel.logFolderSize.collectAsState()

    val listState = rememberLazyListState()
    val coroutineScope = rememberCoroutineScope()

    LaunchedEffect(onRegisterPageScroller) {
        onRegisterPageScroller?.invoke { isDown ->
            coroutineScope.launch {
                if (isDown) listState.pageDown() else listState.pageUp()
            }
            true
        }
    }

    var newPassword by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    var buyerLoginName by remember { mutableStateOf(settings.effectiveBuyerLoginName) }
    var newBuyerPassword by remember { mutableStateOf("") }
    var clearBuyerPassword by remember { mutableStateOf(false) }
    var showBuyerPassword by remember { mutableStateOf(false) }
    var diningHallLoginName by remember { mutableStateOf(settings.effectiveDiningHallLoginName) }
    var newDiningHallPassword by remember { mutableStateOf("") }
    var clearDiningHallPassword by remember { mutableStateOf(false) }
    var showDiningHallPassword by remember { mutableStateOf(false) }

    var globalMarkup by remember { mutableStateOf(Formatting.formatDecimal(settings.globalMarkupPercent)) }
    var usdRate by remember { mutableStateOf(Formatting.formatDecimal(settings.usdExchangeRate)) }
    var eurRate by remember { mutableStateOf(Formatting.formatDecimal(settings.eurExchangeRate)) }
    var autoUpdateExchangeRates by remember { mutableStateOf(settings.autoUpdateExchangeRates) }
    var inactivityTimeout by remember { mutableStateOf(settings.inactivityTimeoutMinutes.toString()) }
    var yellowWarningThreshold by remember { mutableStateOf(formatCentsToInput(settings.yellowBalanceWarningThresholdCents)) }
    var redWarningThreshold by remember { mutableStateOf(formatCentsToInput(settings.redBalanceWarningThresholdCents)) }
    var supportEmail by remember { mutableStateOf(settings.supportEmail ?: "") }
    var isSupportEmailLocked by remember { mutableStateOf(supportEmail.isNotBlank()) }
    var showUnlockSupportEmailDialog by remember { mutableStateOf(false) }

    var veggieAutoOpenEnabled by remember { mutableStateOf(settings.veggieAutoOpenEnabled) }
    var veggieAutoOpenDayOfWeek by remember { mutableStateOf(settings.veggieAutoOpenDayOfWeek) }
    var veggieAutoOpenTime by remember { mutableStateOf(settings.veggieAutoOpenTime) }
    var veggieBuyerFeeInput by remember { mutableStateOf(formatCentsToInput(settings.defaultVeggieBuyerFeeCents)) }
    var veggieTransportFeeInput by remember { mutableStateOf(formatCentsToInput(settings.defaultVeggieTransportFeeCents)) }

    val inactivityTimeoutValue = inactivityTimeout.toIntOrNull()
    val isInactivityTimeoutValid = inactivityTimeoutValue != null && inactivityTimeoutValue in 2..1440

    val globalMarkupValue = remember(globalMarkup) { Formatting.parsePercentageInput(globalMarkup) }
    val isGlobalMarkupValid = globalMarkupValue != null && globalMarkupValue in 0.0..1000.0
    val parsedUsdRate = remember(usdRate) { usdRate.trim().replace(',', '.').toDoubleOrNull() }
    val isUsdRateValid = parsedUsdRate != null && parsedUsdRate.isFinite() && parsedUsdRate in 0.0001..100000.0
    val parsedEurRate = remember(eurRate) { eurRate.trim().replace(',', '.').toDoubleOrNull() }
    val isEurRateValid = parsedEurRate != null && parsedEurRate.isFinite() && parsedEurRate in 0.0001..100000.0

    val parsedYellow = remember(yellowWarningThreshold) { parseBrlInputToCents(yellowWarningThreshold) }
    val isYellowThresholdValid = parsedYellow != null && parsedYellow in -100_000_00L..100_000_00L
    val parsedRed = remember(redWarningThreshold) { parseBrlInputToCents(redWarningThreshold) }
    val isRedThresholdValid = parsedRed != null && parsedRed in -100_000_00L..100_000_00L
    val isThresholdOrderValid = isYellowThresholdValid && isRedThresholdValid && parsedYellow!! > parsedRed!!

    val normalizedVeggieTimeInput = remember(veggieAutoOpenTime) {
        de.joelneumann.lojinha.domain.service.VeggieAutoScheduleCalculator.normalizeTimeOfDay(veggieAutoOpenTime)
    }
    val isVeggieTimeValid = normalizedVeggieTimeInput != null
    val parsedVeggieBuyerFee = remember(veggieBuyerFeeInput) { parseBrlInputToCents(veggieBuyerFeeInput) }
    val isVeggieBuyerFeeValid = parsedVeggieBuyerFee != null && parsedVeggieBuyerFee in 0L..100_000_00L
    val parsedVeggieTransportFee = remember(veggieTransportFeeInput) { parseBrlInputToCents(veggieTransportFeeInput) }
    val isVeggieTransportFeeValid = parsedVeggieTransportFee != null && parsedVeggieTransportFee in 0L..100_000_00L

    val trimmedBuyerLoginName = remember(buyerLoginName) { buyerLoginName.trim() }
    val isBuyerLoginNameBlank = trimmedBuyerLoginName.isBlank()
    val isBuyerLoginNameTooLong = trimmedBuyerLoginName.length > SystemSettings.MAX_BUYER_LOGIN_NAME_LENGTH
    val isBuyerLoginNameReservedAdmin = remember(trimmedBuyerLoginName) { trimmedBuyerLoginName.isReservedAdminOnlyName() }
    val buyerLoginNameConflictUser = remember(trimmedBuyerLoginName, existingUsers) {
        if (trimmedBuyerLoginName.isBlank()) null
        else findUserIdentifierConflict(
            candidateIdentifier = trimmedBuyerLoginName,
            excludeUserId = "",
            allUsers = existingUsers
        )
    }
    val isBuyerLoginNameValid = !isBuyerLoginNameBlank &&
        !isBuyerLoginNameTooLong &&
        !isBuyerLoginNameReservedAdmin &&
        buyerLoginNameConflictUser == null

    val trimmedDiningHallLoginName = remember(diningHallLoginName) { diningHallLoginName.trim() }
    val isDiningHallLoginNameBlank = trimmedDiningHallLoginName.isBlank()
    val isDiningHallLoginNameTooLong = trimmedDiningHallLoginName.length > SystemSettings.MAX_DINING_HALL_LOGIN_NAME_LENGTH
    val isDiningHallLoginNameReservedAdmin = remember(trimmedDiningHallLoginName) { trimmedDiningHallLoginName.isReservedAdminOnlyName() }
    val isDiningHallConflictBuyer = remember(trimmedDiningHallLoginName, trimmedBuyerLoginName) {
        trimmedDiningHallLoginName.isNotBlank() &&
            trimmedDiningHallLoginName.normalizeUserName() == trimmedBuyerLoginName.normalizeUserName()
    }
    val diningHallLoginNameConflictUser = remember(trimmedDiningHallLoginName, existingUsers) {
        if (trimmedDiningHallLoginName.isBlank()) null
        else findUserIdentifierConflict(
            candidateIdentifier = trimmedDiningHallLoginName,
            excludeUserId = "",
            allUsers = existingUsers
        )
    }
    val isDiningHallLoginNameValid = !isDiningHallLoginNameBlank &&
        !isDiningHallLoginNameTooLong &&
        !isDiningHallLoginNameReservedAdmin &&
        !isDiningHallConflictBuyer &&
        diningHallLoginNameConflictUser == null

    val hasFieldChanges = remember(
        settings, newPassword, confirmPassword, buyerLoginName, newBuyerPassword, clearBuyerPassword,
        diningHallLoginName, newDiningHallPassword, clearDiningHallPassword,
        globalMarkup, globalMarkupValue,
        usdRate, parsedUsdRate, eurRate, parsedEurRate,
        autoUpdateExchangeRates, inactivityTimeout, supportEmail,
        yellowWarningThreshold, parsedYellow, redWarningThreshold, parsedRed,
        veggieAutoOpenEnabled, veggieAutoOpenDayOfWeek, veggieAutoOpenTime,
        veggieBuyerFeeInput, parsedVeggieBuyerFee, veggieTransportFeeInput, parsedVeggieTransportFee
    ) {
        (newPassword.isNotEmpty() || confirmPassword.isNotEmpty() || buyerLoginName.trim() != settings.effectiveBuyerLoginName || newBuyerPassword.isNotEmpty() || clearBuyerPassword || diningHallLoginName.trim() != settings.effectiveDiningHallLoginName || newDiningHallPassword.isNotEmpty() || clearDiningHallPassword) ||
                (if (globalMarkupValue != null) globalMarkupValue != settings.globalMarkupPercent else globalMarkup.trim() != Formatting.formatDecimal(settings.globalMarkupPercent)) ||
                (if (parsedUsdRate != null) parsedUsdRate != settings.usdExchangeRate else usdRate.trim() != Formatting.formatDecimal(settings.usdExchangeRate)) ||
                (if (parsedEurRate != null) parsedEurRate != settings.eurExchangeRate else eurRate.trim() != Formatting.formatDecimal(settings.eurExchangeRate)) ||
                autoUpdateExchangeRates != settings.autoUpdateExchangeRates ||
                inactivityTimeout.trim() != settings.inactivityTimeoutMinutes.toString() ||
                supportEmail.trim() != (settings.supportEmail ?: "") ||
                (if (parsedYellow != null) parsedYellow != settings.yellowBalanceWarningThresholdCents else yellowWarningThreshold.trim() != formatCentsToInput(settings.yellowBalanceWarningThresholdCents)) ||
                (if (parsedRed != null) parsedRed != settings.redBalanceWarningThresholdCents else redWarningThreshold.trim() != formatCentsToInput(settings.redBalanceWarningThresholdCents)) ||
                veggieAutoOpenEnabled != settings.veggieAutoOpenEnabled ||
                veggieAutoOpenDayOfWeek != settings.veggieAutoOpenDayOfWeek ||
                veggieAutoOpenTime.trim() != settings.veggieAutoOpenTime ||
                (if (parsedVeggieBuyerFee != null) parsedVeggieBuyerFee != settings.defaultVeggieBuyerFeeCents else veggieBuyerFeeInput.trim() != formatCentsToInput(settings.defaultVeggieBuyerFeeCents)) ||
                (if (parsedVeggieTransportFee != null) parsedVeggieTransportFee != settings.defaultVeggieTransportFeeCents else veggieTransportFeeInput.trim() != formatCentsToInput(settings.defaultVeggieTransportFeeCents))
    }

    // Only synchronize baseline fields when the user has NO uncommitted changes
    LaunchedEffect(settings) {
        if (!hasFieldChanges) {
            buyerLoginName = settings.effectiveBuyerLoginName
            diningHallLoginName = settings.effectiveDiningHallLoginName
            globalMarkup = Formatting.formatDecimal(settings.globalMarkupPercent)
            usdRate = Formatting.formatDecimal(settings.usdExchangeRate)
            eurRate = Formatting.formatDecimal(settings.eurExchangeRate)
            autoUpdateExchangeRates = settings.autoUpdateExchangeRates
            inactivityTimeout = settings.inactivityTimeoutMinutes.toString()
            yellowWarningThreshold = formatCentsToInput(settings.yellowBalanceWarningThresholdCents)
            redWarningThreshold = formatCentsToInput(settings.redBalanceWarningThresholdCents)
            supportEmail = settings.supportEmail ?: ""
            isSupportEmailLocked = (settings.supportEmail ?: "").isNotBlank()
            veggieAutoOpenEnabled = settings.veggieAutoOpenEnabled
            veggieAutoOpenDayOfWeek = settings.veggieAutoOpenDayOfWeek
            veggieAutoOpenTime = settings.veggieAutoOpenTime
            veggieBuyerFeeInput = formatCentsToInput(settings.defaultVeggieBuyerFeeCents)
            veggieTransportFeeInput = formatCentsToInput(settings.defaultVeggieTransportFeeCents)
        }
    }

    val isPasswordEntered = newPassword.isNotEmpty() || confirmPassword.isNotEmpty()
    val doPasswordsMatch = newPassword == confirmPassword
    val isPasswordValid = !isPasswordEntered || (newPassword.isNotBlank() && doPasswordsMatch)
    val isBuyerPasswordValid = newBuyerPassword.isEmpty() || newBuyerPassword.isNotBlank()
    val isDiningHallPasswordValid = newDiningHallPassword.isEmpty() || newDiningHallPassword.isNotBlank()

    LaunchedEffect(hasFieldChanges) {
        onUnsavedStateChanged(hasFieldChanges)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .onPreviewKeyEvent { event ->
                if (event.type == KeyEventType.KeyDown) {
                    when (event.key) {
                        Key.PageDown -> {
                            coroutineScope.launch { listState.pageDown() }
                            true
                        }
                        Key.PageUp -> {
                            coroutineScope.launch { listState.pageUp() }
                            true
                        }
                        else -> false
                    }
                } else false
            }
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().height(56.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Default.Settings,
                    contentDescription = null,
                    tint = PrimaryNavy,
                    modifier = Modifier.size(22.dp)
                )
                Text(
                    text = strings.systemAdminSettingsTitle,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                    color = PrimaryNavy
                )

                if (hasFieldChanges) {
                    AdminStatusBadge(
                        text = strings.unsavedEditsBadge,
                        type = AdminBadgeType.WARNING
                    )
                }
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxHeight()
            ) {
                if (hasFieldChanges) {
                    OutlinedButton(
                        onClick = {
                            newPassword = ""
                            confirmPassword = ""
                            buyerLoginName = settings.effectiveBuyerLoginName
                            newBuyerPassword = ""
                            clearBuyerPassword = false
                            diningHallLoginName = settings.effectiveDiningHallLoginName
                            newDiningHallPassword = ""
                            clearDiningHallPassword = false
                            globalMarkup = Formatting.formatDecimal(settings.globalMarkupPercent)
                            usdRate = Formatting.formatDecimal(settings.usdExchangeRate)
                            eurRate = Formatting.formatDecimal(settings.eurExchangeRate)
                            autoUpdateExchangeRates = settings.autoUpdateExchangeRates
                            inactivityTimeout = settings.inactivityTimeoutMinutes.toString()
                            yellowWarningThreshold = formatCentsToInput(settings.yellowBalanceWarningThresholdCents)
                            redWarningThreshold = formatCentsToInput(settings.redBalanceWarningThresholdCents)
                            supportEmail = settings.supportEmail ?: ""
                            isSupportEmailLocked = (settings.supportEmail ?: "").isNotBlank()
                            veggieAutoOpenEnabled = settings.veggieAutoOpenEnabled
                            veggieAutoOpenDayOfWeek = settings.veggieAutoOpenDayOfWeek
                            veggieAutoOpenTime = settings.veggieAutoOpenTime
                            veggieBuyerFeeInput = formatCentsToInput(settings.defaultVeggieBuyerFeeCents)
                            veggieTransportFeeInput = formatCentsToInput(settings.defaultVeggieTransportFeeCents)
                            onUnsavedStateChanged(false)
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxHeight()
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Undo,
                                contentDescription = null,
                                tint = PrimaryNavy,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(strings.revertChanges, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = PrimaryNavy)
                        }
                    }
                }

                val isAllSettingsValid = hasFieldChanges && isPasswordValid && isBuyerLoginNameValid && isBuyerPasswordValid && isDiningHallLoginNameValid && isDiningHallPasswordValid && isInactivityTimeoutValid && isGlobalMarkupValid && isUsdRateValid && isEurRateValid && isYellowThresholdValid && isRedThresholdValid && isThresholdOrderValid && isVeggieTimeValid && isVeggieBuyerFeeValid && isVeggieTransportFeeValid

                Button(
                    onClick = {
                        if (isAllSettingsValid) {
                            val newUsd = parsedUsdRate ?: settings.usdExchangeRate
                            val newEur = parsedEurRate ?: settings.eurExchangeRate
                            val ratesManuallyChanged = newUsd != settings.usdExchangeRate || newEur != settings.eurExchangeRate
                            val newYellow = parsedYellow ?: settings.yellowBalanceWarningThresholdCents
                            val newRed = parsedRed ?: settings.redBalanceWarningThresholdCents
                            val newBuyerFee = parsedVeggieBuyerFee ?: settings.defaultVeggieBuyerFeeCents
                            val newTransportFee = parsedVeggieTransportFee ?: settings.defaultVeggieTransportFeeCents
                            val normalizedVeggieTime = normalizedVeggieTimeInput ?: settings.veggieAutoOpenTime
                            val updatedSettings = settings.copy(
                                adminPasswordHash = if (newPassword.isNotBlank()) de.joelneumann.lojinha.security.PasswordHasher.hash(newPassword) else settings.adminPasswordHash,
                                globalMarkupPercent = globalMarkupValue ?: settings.globalMarkupPercent,
                                usdExchangeRate = newUsd,
                                eurExchangeRate = newEur,
                                inactivityTimeoutMinutes = (inactivityTimeout.toIntOrNull() ?: settings.inactivityTimeoutMinutes).coerceIn(2, 1440),
                                supportEmail = supportEmail.trim().takeIf { it.isNotBlank() },
                                autoUpdateExchangeRates = autoUpdateExchangeRates,
                                lastExchangeRateUpdateTimestamp = if (ratesManuallyChanged) null else settings.lastExchangeRateUpdateTimestamp,
                                yellowBalanceWarningThresholdCents = newYellow,
                                redBalanceWarningThresholdCents = newRed,
                                veggieAutoOpenEnabled = veggieAutoOpenEnabled,
                                veggieAutoOpenDayOfWeek = veggieAutoOpenDayOfWeek.coerceIn(1, 7),
                                veggieAutoOpenTime = normalizedVeggieTime,
                                defaultVeggieBuyerFeeCents = newBuyerFee,
                                defaultVeggieTransportFeeCents = newTransportFee,
                                buyerPasswordHash = when {
                                    clearBuyerPassword -> ""
                                    newBuyerPassword.isNotBlank() -> de.joelneumann.lojinha.security.PasswordHasher.hash(newBuyerPassword.trim())
                                    else -> settings.buyerPasswordHash
                                },
                                buyerLoginName = trimmedBuyerLoginName,
                                diningHallPasswordHash = when {
                                    clearDiningHallPassword -> ""
                                    newDiningHallPassword.isNotBlank() -> de.joelneumann.lojinha.security.PasswordHasher.hash(newDiningHallPassword.trim())
                                    else -> settings.diningHallPasswordHash
                                },
                                diningHallLoginName = trimmedDiningHallLoginName
                            )
                            viewModel.updateSystemSettings(updatedSettings)
                            newPassword = ""
                            confirmPassword = ""
                            buyerLoginName = trimmedBuyerLoginName
                            newBuyerPassword = ""
                            clearBuyerPassword = false
                            diningHallLoginName = trimmedDiningHallLoginName
                            newDiningHallPassword = ""
                            clearDiningHallPassword = false
                            usdRate = Formatting.formatDecimal(newUsd)
                            eurRate = Formatting.formatDecimal(newEur)
                            globalMarkup = Formatting.formatDecimal(updatedSettings.globalMarkupPercent)
                            yellowWarningThreshold = formatCentsToInput(newYellow)
                            redWarningThreshold = formatCentsToInput(newRed)
                            veggieAutoOpenTime = normalizedVeggieTime
                            veggieBuyerFeeInput = formatCentsToInput(newBuyerFee)
                            veggieTransportFeeInput = formatCentsToInput(newTransportFee)
                            isSupportEmailLocked = updatedSettings.supportEmail?.isNotBlank() == true
                            onUnsavedStateChanged(false)
                        }
                    },
                    enabled = isAllSettingsValid,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = AccentNavy,
                        disabledContainerColor = SurfaceContainerHighLight
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxHeight()
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = if (hasFieldChanges) Icons.Default.Save else Icons.Default.Check,
                            contentDescription = null,
                            tint = SurfaceWhite,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = if (hasFieldChanges) strings.saveSettings else strings.saved,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = SurfaceWhite
                        )
                    }
                }
            }
        }

        if (statusMessage != null) {
            Surface(
                color = ColorSuccessEmerald.copy(alpha = 0.12f),
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(statusMessage!!, color = ColorSuccessEmerald, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    IconButton(onClick = { viewModel.clearStatusMessages() }) {
                        Icon(Icons.Default.Close, contentDescription = null, tint = ColorSuccessEmerald, modifier = Modifier.size(14.dp))
                    }
                }
            }
        }

        if (errorMessage != null) {
            Surface(
                color = ColorDangerCrimson.copy(alpha = 0.12f),
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(errorMessage!!, color = ColorDangerCrimson, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    IconButton(onClick = { viewModel.clearStatusMessages() }) {
                        Icon(Icons.Default.Close, contentDescription = null, tint = ColorDangerCrimson, modifier = Modifier.size(14.dp))
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            LazyColumn(
                state = listState,
                verticalArrangement = Arrangement.spacedBy(12.dp),
                contentPadding = PaddingValues(bottom = 32.dp, end = 14.dp),
                modifier = Modifier.fillMaxSize()
            ) {
            // CARD 1: PRODUCT PRICING RULES
            item(key = "product-pricing-card") {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = SurfaceWhite,
                    border = CardDefaults.outlinedCardBorder().copy(brush = androidx.compose.ui.graphics.SolidColor(DividerBorder)),
                    shadowElevation = 1.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Sell,
                                contentDescription = null,
                                tint = PrimaryNavy,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(strings.productPricingRulesTitle, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = PrimaryNavy)
                        }
                        AdminLabeledField(
                            label = strings.globalProductMarkupLabel,
                            value = globalMarkup,
                            onValueChange = { globalMarkup = it },
                            placeholder = strings.globalProductMarkupPlaceholder,
                            modifier = Modifier.fillMaxWidth()
                        )
                        if (!isGlobalMarkupValid) {
                            Text(
                                text = strings.invalidMarkupError,
                                fontSize = 11.sp,
                                color = ColorDangerCrimson,
                                modifier = Modifier.padding(top = 4.dp, start = 2.dp)
                            )
                        }
                    }
                }
            }

            if (scaleService != null) {
                item(key = "scale-settings-card") {
                    val scaleState by scaleService.state.collectAsState()
                    val scaleConfig = scaleState.config
                    var portDropdownExpanded by remember { mutableStateOf(false) }
                    var baudDropdownExpanded by remember { mutableStateOf(false) }

                    ScalePollingEffect(
                        scaleService = scaleService,
                        owner = "AdminSettingsTest",
                        enabled = scaleConfig.enabled
                    )

                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = SurfaceWhite,
                        border = CardDefaults.outlinedCardBorder().copy(brush = androidx.compose.ui.graphics.SolidColor(DividerBorder)),
                        shadowElevation = 1.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(20.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Scale,
                                        contentDescription = null,
                                        tint = PrimaryNavy,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Column {
                                        Text(
                                            text = strings.scaleSectionTitle,
                                            fontSize = 16.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = PrimaryNavy
                                        )
                                        Text(
                                            text = strings.scaleEnableDesc,
                                            fontSize = 12.sp,
                                            color = TextSecondaryMuted
                                        )
                                    }
                                }
                                Switch(
                                    checked = scaleConfig.enabled,
                                    onCheckedChange = { enabled ->
                                        scaleService.updateConfig(scaleConfig.copy(enabled = enabled))
                                    }
                                )
                            }

                            if (scaleConfig.enabled) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(modifier = Modifier.weight(1f)) {
                                        OutlinedButton(
                                            onClick = {
                                                scaleService.refreshPorts()
                                                portDropdownExpanded = true
                                            },
                                            shape = RoundedCornerShape(8.dp),
                                            modifier = Modifier.fillMaxWidth().height(46.dp)
                                        ) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                val portText = scaleConfig.portName.ifBlank {
                                                    if (scaleState.availablePorts.isEmpty()) strings.scaleNoPortsFound else "—"
                                                }
                                                Text(
                                                    text = "${strings.scalePortLabel}: $portText",
                                                    fontSize = 13.sp,
                                                    color = PrimaryNavy,
                                                    maxLines = 1
                                                )
                                                Icon(Icons.Default.ArrowDropDown, contentDescription = null, tint = PrimaryNavy)
                                            }
                                        }
                                        DropdownMenu(
                                            expanded = portDropdownExpanded,
                                            onDismissRequest = { portDropdownExpanded = false }
                                        ) {
                                            if (scaleState.availablePorts.isEmpty()) {
                                                DropdownMenuItem(
                                                    text = { Text(strings.scaleNoPortsFound, color = TextSecondaryMuted) },
                                                    onClick = { portDropdownExpanded = false }
                                                )
                                            } else {
                                                scaleState.availablePorts.forEach { port ->
                                                    DropdownMenuItem(
                                                        text = {
                                                            Column {
                                                                Text(port.systemPortName, fontWeight = FontWeight.SemiBold)
                                                                if (port.descriptiveName != port.systemPortName) {
                                                                    Text(port.descriptiveName, fontSize = 11.sp, color = TextSecondaryMuted)
                                                                }
                                                            }
                                                        },
                                                        onClick = {
                                                            scaleService.updateConfig(
                                                                scaleConfig.copy(
                                                                    portName = port.systemPortName,
                                                                    vendorId = port.vendorId,
                                                                    productId = port.productId,
                                                                    serialNumber = port.serialNumber
                                                                )
                                                            )
                                                            portDropdownExpanded = false
                                                        }
                                                    )
                                                }
                                            }
                                        }
                                    }

                                    OutlinedButton(
                                        onClick = { scaleService.refreshPorts() },
                                        shape = RoundedCornerShape(8.dp),
                                        modifier = Modifier.height(46.dp)
                                    ) {
                                        Icon(Icons.Default.Refresh, contentDescription = strings.scaleRefreshPortsBtn, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text(strings.scaleRefreshPortsBtn, fontSize = 13.sp)
                                    }

                                    Box {
                                        OutlinedButton(
                                            onClick = { baudDropdownExpanded = true },
                                            shape = RoundedCornerShape(8.dp),
                                            modifier = Modifier.height(46.dp)
                                        ) {
                                            Text("${strings.scaleBaudRateLabel}: ${scaleConfig.baudRate}", fontSize = 13.sp, color = PrimaryNavy)
                                            Icon(Icons.Default.ArrowDropDown, contentDescription = null, tint = PrimaryNavy)
                                        }
                                        DropdownMenu(
                                            expanded = baudDropdownExpanded,
                                            onDismissRequest = { baudDropdownExpanded = false }
                                        ) {
                                            listOf(2400, 4800, 9600, 19200).forEach { baud ->
                                                DropdownMenuItem(
                                                    text = { Text("$baud") },
                                                    onClick = {
                                                        scaleService.updateConfig(scaleConfig.copy(baudRate = baud))
                                                        baudDropdownExpanded = false
                                                    }
                                                )
                                            }
                                        }
                                    }
                                }

                                ScaleStatusBar(
                                    scaleState = scaleState,
                                    hintText = strings.scaleTestReadoutLabel,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                    }
                }
            }

            // CARD 1B: VEGGIE ORDER SYSTEM
            item(key = "veggie-settings-card") {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = SurfaceWhite,
                    border = CardDefaults.outlinedCardBorder().copy(brush = androidx.compose.ui.graphics.SolidColor(DividerBorder)),
                    shadowElevation = 1.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Eco,
                                contentDescription = null,
                                tint = ColorSuccessEmerald,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(strings.veggieSettingsCardTitle, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = PrimaryNavy)
                        }
                        Text(
                            text = strings.veggieSettingsCardSubtitle,
                            fontSize = 12.sp,
                            color = TextSecondaryMuted
                        )

                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null
                                ) { veggieAutoOpenEnabled = !veggieAutoOpenEnabled }
                                .pointerHoverIcon(PointerIcon.Hand)
                                .padding(vertical = 4.dp, horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Switch(
                                checked = veggieAutoOpenEnabled,
                                onCheckedChange = null,
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = SurfaceWhite,
                                    checkedTrackColor = AccentNavy
                                )
                            )
                            Text(
                                text = strings.veggieAutoOpenEnabledLabel,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                                color = PrimaryNavy
                            )
                        }

                        val weekdayNames = listOf(
                            strings.weekdayMonday,
                            strings.weekdayTuesday,
                            strings.weekdayWednesday,
                            strings.weekdayThursday,
                            strings.weekdayFriday,
                            strings.weekdaySaturday,
                            strings.weekdaySunday
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Column(modifier = Modifier.weight(2f)) {
                                Text(
                                    text = strings.veggieAutoOpenDayLabel,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = PrimaryNavy
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    (1..7).forEach { dayIndex ->
                                        val isSelected = veggieAutoOpenDayOfWeek == dayIndex
                                        val dayLabel = weekdayNames.getOrNull(dayIndex - 1)?.take(3) ?: dayIndex.toString()
                                        OutlinedButton(
                                            onClick = { veggieAutoOpenDayOfWeek = dayIndex },
                                            modifier = Modifier.weight(1f),
                                            shape = RoundedCornerShape(8.dp),
                                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 8.dp),
                                            colors = ButtonDefaults.outlinedButtonColors(
                                                containerColor = if (isSelected) AccentNavy else SurfaceWhite,
                                                contentColor = if (isSelected) SurfaceWhite else PrimaryNavy
                                            )
                                        ) {
                                            Text(dayLabel, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }

                            Column(modifier = Modifier.weight(1f)) {
                                AdminLabeledField(
                                    label = strings.veggieAutoOpenTimeLabel,
                                    value = veggieAutoOpenTime,
                                    onValueChange = { veggieAutoOpenTime = it },
                                    placeholder = "08:00",
                                    modifier = Modifier.fillMaxWidth()
                                )
                                if (!isVeggieTimeValid) {
                                    Text(
                                        text = strings.veggieAutoOpenTimeInvalidError,
                                        fontSize = 11.sp,
                                        color = ColorDangerCrimson,
                                        modifier = Modifier.padding(top = 4.dp, start = 2.dp)
                                    )
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                AdminLabeledField(
                                    label = strings.veggieStandardBuyerFeeLabel,
                                    value = veggieBuyerFeeInput,
                                    onValueChange = { veggieBuyerFeeInput = it },
                                    placeholder = "0",
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }

                            Column(modifier = Modifier.weight(1f)) {
                                AdminLabeledField(
                                    label = strings.veggieStandardTransportFeeLabel,
                                    value = veggieTransportFeeInput,
                                    onValueChange = { veggieTransportFeeInput = it },
                                    placeholder = "0",
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }

                        HorizontalDivider(color = DividerBorder)

                        // Veggie Buyer Login Credentials (Dynamic Name + Password)
                        val isBuyerPasswordConfigured = settings.buyerPasswordHash.isNotBlank() && !clearBuyerPassword
                        val buyerLoginNamePreview = trimmedBuyerLoginName.ifBlank { settings.effectiveBuyerLoginName }
                        val buyerLoginNameError = when {
                            isBuyerLoginNameBlank -> strings.buyerLoginNameEmptyError
                            isBuyerLoginNameTooLong -> strings.buyerLoginNameTooLongError
                            isBuyerLoginNameReservedAdmin -> strings.buyerLoginNameReservedAdminError
                            buyerLoginNameConflictUser != null -> strings.buyerLoginNameDuplicateUserError(buyerLoginNameConflictUser.name)
                            else -> null
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = strings.buyerPasswordTitle,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = PrimaryNavy
                                )
                                AdminStatusBadge(
                                    text = if (isBuyerPasswordConfigured) strings.buyerPasswordConfiguredBadge else strings.buyerPasswordNotConfiguredBadge,
                                    type = if (isBuyerPasswordConfigured) AdminBadgeType.SUCCESS else AdminBadgeType.NAVY
                                )
                            }
                            Text(
                                text = strings.buyerPasswordSubtitle(buyerLoginNamePreview),
                                fontSize = 12.sp,
                                color = TextSecondaryMuted
                            )
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    text = strings.buyerLoginNameLabel,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = PrimaryNavy
                                )
                                OutlinedTextField(
                                    value = buyerLoginName,
                                    onValueChange = { buyerLoginName = it },
                                    placeholder = { Text(strings.buyerLoginNamePlaceholder, fontSize = 13.sp) },
                                    singleLine = true,
                                    isError = buyerLoginNameError != null,
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.fillMaxWidth()
                                )
                                if (buyerLoginNameError != null) {
                                    Text(
                                        text = buyerLoginNameError,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = ColorDangerCrimson
                                    )
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OutlinedTextField(
                                    value = newBuyerPassword,
                                    onValueChange = {
                                        newBuyerPassword = it
                                        if (it.isNotBlank()) clearBuyerPassword = false
                                    },
                                    placeholder = { Text(strings.buyerPasswordPlaceholder, fontSize = 13.sp) },
                                    singleLine = true,
                                    visualTransformation = if (showBuyerPassword) androidx.compose.ui.text.input.VisualTransformation.None else androidx.compose.ui.text.input.PasswordVisualTransformation(),
                                    trailingIcon = {
                                        IconButton(onClick = { showBuyerPassword = !showBuyerPassword }) {
                                            Icon(
                                                imageVector = if (showBuyerPassword) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                                contentDescription = null
                                            )
                                        }
                                    },
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.weight(1f)
                                )
                                if (isBuyerPasswordConfigured) {
                                    OutlinedButton(
                                        onClick = {
                                            newBuyerPassword = ""
                                            clearBuyerPassword = true
                                        },
                                        shape = RoundedCornerShape(10.dp),
                                        colors = ButtonDefaults.outlinedButtonColors(contentColor = ColorDangerCrimson),
                                        modifier = Modifier.height(56.dp)
                                    ) {
                                        Text(strings.clearBuyerPasswordBtn, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // CARD 1C: DINING HALL PORTAL
            item(key = "dining-hall-settings-card") {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = SurfaceWhite,
                    border = CardDefaults.outlinedCardBorder().copy(brush = androidx.compose.ui.graphics.SolidColor(DividerBorder)),
                    shadowElevation = 1.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        val isDiningHallPasswordConfigured = settings.diningHallPasswordHash.isNotBlank() && !clearDiningHallPassword
                        val diningHallLoginNamePreview = trimmedDiningHallLoginName.ifBlank { SystemSettings.DEFAULT_DINING_HALL_LOGIN_NAME }
                        val diningHallLoginNameError = when {
                            isDiningHallLoginNameBlank -> strings.diningHallLoginNameEmptyError
                            isDiningHallLoginNameTooLong -> strings.diningHallLoginNameTooLongError
                            isDiningHallLoginNameReservedAdmin -> strings.diningHallLoginNameReservedAdminError
                            isDiningHallConflictBuyer -> strings.diningHallLoginNameConflictBuyerError
                            diningHallLoginNameConflictUser != null -> strings.diningHallLoginNameDuplicateUserError(diningHallLoginNameConflictUser.name)
                            else -> null
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Restaurant,
                                    contentDescription = null,
                                    tint = PrimaryNavy,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = strings.diningHallPasswordTitle,
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = PrimaryNavy
                                )
                            }
                            AdminStatusBadge(
                                text = if (isDiningHallPasswordConfigured) strings.diningHallPasswordConfiguredBadge else strings.diningHallPasswordNotConfiguredBadge,
                                type = if (isDiningHallPasswordConfigured) AdminBadgeType.SUCCESS else AdminBadgeType.NAVY
                            )
                        }
                        Text(
                            text = strings.diningHallPasswordSubtitle(diningHallLoginNamePreview),
                            fontSize = 12.sp,
                            color = TextSecondaryMuted
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = strings.diningHallLoginNameLabel,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = PrimaryNavy
                            )
                            OutlinedTextField(
                                value = diningHallLoginName,
                                onValueChange = { diningHallLoginName = it },
                                placeholder = { Text(strings.diningHallLoginNamePlaceholder, fontSize = 13.sp) },
                                singleLine = true,
                                isError = diningHallLoginNameError != null,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth()
                            )
                            if (diningHallLoginNameError != null) {
                                Text(
                                    text = diningHallLoginNameError,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = ColorDangerCrimson
                                )
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedTextField(
                                value = newDiningHallPassword,
                                onValueChange = {
                                    newDiningHallPassword = it
                                    if (it.isNotBlank()) clearDiningHallPassword = false
                                },
                                placeholder = { Text(strings.diningHallPasswordPlaceholder, fontSize = 13.sp) },
                                singleLine = true,
                                visualTransformation = if (showDiningHallPassword) androidx.compose.ui.text.input.VisualTransformation.None else androidx.compose.ui.text.input.PasswordVisualTransformation(),
                                trailingIcon = {
                                    IconButton(onClick = { showDiningHallPassword = !showDiningHallPassword }) {
                                        Icon(
                                            imageVector = if (showDiningHallPassword) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                            contentDescription = null
                                        )
                                    }
                                },
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.weight(1f)
                            )
                            if (isDiningHallPasswordConfigured) {
                                OutlinedButton(
                                    onClick = {
                                        newDiningHallPassword = ""
                                        clearDiningHallPassword = true
                                    },
                                    shape = RoundedCornerShape(10.dp),
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = ColorDangerCrimson),
                                    modifier = Modifier.height(56.dp)
                                ) {
                                    Text(strings.clearDiningHallPasswordBtn, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    }
                }
            }

            // CARD 2: BALANCE WARNING THRESHOLDS
            item(key = "balance-warnings-card") {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = SurfaceWhite,
                    border = CardDefaults.outlinedCardBorder().copy(brush = androidx.compose.ui.graphics.SolidColor(DividerBorder)),
                    shadowElevation = 1.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Warning,
                                contentDescription = null,
                                tint = PrimaryNavy,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(strings.balanceWarningsCardTitle, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = PrimaryNavy)
                        }
                        Text(
                            text = strings.balanceWarningsCardSubtitle,
                            fontSize = 12.sp,
                            color = TextSecondaryMuted
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier.padding(bottom = 6.dp)
                                ) {
                                    AdminStatusBadge(
                                        text = strings.lowBalanceWarningTitle,
                                        type = AdminBadgeType.WARNING
                                    )
                                }
                                AdminLabeledField(
                                    label = strings.balanceWarningYellowLabel,
                                    value = yellowWarningThreshold,
                                    onValueChange = { yellowWarningThreshold = it },
                                    placeholder = strings.balanceWarningYellowPlaceholder,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Text(
                                    text = strings.balanceWarningYellowHelper,
                                    fontSize = 11.sp,
                                    color = TextSecondaryMuted,
                                    modifier = Modifier.padding(top = 4.dp, start = 2.dp)
                                )
                                if (!isYellowThresholdValid) {
                                    Text(
                                        text = strings.invalidThresholdAmountError,
                                        fontSize = 11.sp,
                                        color = ColorDangerCrimson,
                                        modifier = Modifier.padding(top = 2.dp, start = 2.dp)
                                    )
                                }
                            }

                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier.padding(bottom = 6.dp)
                                ) {
                                    AdminStatusBadge(
                                        text = strings.negativeBalanceWarningTitle,
                                        type = AdminBadgeType.DANGER
                                    )
                                }
                                AdminLabeledField(
                                    label = strings.balanceWarningRedLabel,
                                    value = redWarningThreshold,
                                    onValueChange = { redWarningThreshold = it },
                                    placeholder = strings.balanceWarningRedPlaceholder,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Text(
                                    text = strings.balanceWarningRedHelper,
                                    fontSize = 11.sp,
                                    color = TextSecondaryMuted,
                                    modifier = Modifier.padding(top = 4.dp, start = 2.dp)
                                )
                                if (!isRedThresholdValid) {
                                    Text(
                                        text = strings.invalidThresholdAmountError,
                                        fontSize = 11.sp,
                                        color = ColorDangerCrimson,
                                        modifier = Modifier.padding(top = 2.dp, start = 2.dp)
                                    )
                                }
                            }
                        }

                        if (isYellowThresholdValid && isRedThresholdValid && !isThresholdOrderValid) {
                            Text(
                                text = strings.yellowMustBeGreaterThanRedError,
                                fontSize = 11.sp,
                                color = ColorDangerCrimson,
                                modifier = Modifier.padding(top = 2.dp, start = 2.dp)
                            )
                        }
                    }
                }
            }

            // CARD 3: CURRENCY EXCHANGE RATES
            item(key = "currency-exchange-card") {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = SurfaceWhite,
                    border = CardDefaults.outlinedCardBorder().copy(brush = androidx.compose.ui.graphics.SolidColor(DividerBorder)),
                    shadowElevation = 1.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.CurrencyExchange,
                                    contentDescription = null,
                                    tint = PrimaryNavy,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(strings.currencyExchangeRatesTitle, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = PrimaryNavy)
                            }

                            OutlinedButton(
                                onClick = {
                                    viewModel.fetchExchangeRates { newUsd, newEur ->
                                        usdRate = Formatting.formatDecimal(newUsd)
                                        eurRate = Formatting.formatDecimal(newEur)
                                    }
                                },
                                enabled = !isFetchingRates,
                                shape = RoundedCornerShape(8.dp),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    contentColor = AccentNavy
                                ),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                modifier = Modifier.pointerHoverIcon(PointerIcon.Hand)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    if (isFetchingRates) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(14.dp),
                                            strokeWidth = 2.dp,
                                            color = AccentNavy
                                        )
                                        Text(strings.updatingRatesButton, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                    } else {
                                        Icon(
                                            imageVector = Icons.Default.Sync,
                                            contentDescription = null,
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Text(strings.updateRatesFromApiButton, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                    }
                                }
                            }
                        }

                        val lastUpdatedText = settings.lastExchangeRateUpdateTimestamp?.let {
                            strings.ratesLastUpdated(Formatting.formatTimestamp(it))
                        } ?: strings.ratesNeverUpdated
                        Text(
                            text = lastUpdatedText,
                            fontSize = 12.sp,
                            color = TextSecondaryMuted
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                AdminLabeledField(
                                    label = strings.usdRateLabel,
                                    value = usdRate,
                                    onValueChange = { usdRate = it },
                                    placeholder = strings.usdRatePlaceholder,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                if (!isUsdRateValid) {
                                    Text(
                                        text = strings.invalidExchangeRateError,
                                        fontSize = 11.sp,
                                        color = ColorDangerCrimson,
                                        modifier = Modifier.padding(top = 4.dp, start = 2.dp)
                                    )
                                }
                            }

                            Column(modifier = Modifier.weight(1f)) {
                                AdminLabeledField(
                                    label = strings.eurRateLabel,
                                    value = eurRate,
                                    onValueChange = { eurRate = it },
                                    placeholder = strings.eurRatePlaceholder,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                if (!isEurRateValid) {
                                    Text(
                                        text = strings.invalidExchangeRateError,
                                        fontSize = 11.sp,
                                        color = ColorDangerCrimson,
                                        modifier = Modifier.padding(top = 4.dp, start = 2.dp)
                                    )
                                }
                            }
                        }

                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null
                                ) { autoUpdateExchangeRates = !autoUpdateExchangeRates }
                                .pointerHoverIcon(PointerIcon.Hand)
                                .padding(vertical = 4.dp, horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Switch(
                                checked = autoUpdateExchangeRates,
                                onCheckedChange = null,
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = SurfaceWhite,
                                    checkedTrackColor = AccentNavy
                                )
                            )
                            Text(
                                text = strings.autoUpdateRatesOnStartupLabel,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                                color = PrimaryNavy
                            )
                        }
                    }
                }
            }

            // CARD 4: KIOSK SYSTEM TIMERS
            item(key = "kiosk-timers-card") {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = SurfaceWhite,
                    border = CardDefaults.outlinedCardBorder().copy(brush = androidx.compose.ui.graphics.SolidColor(DividerBorder)),
                    shadowElevation = 1.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Timer,
                                contentDescription = null,
                                tint = PrimaryNavy,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(strings.kioskSystemTimersTitle, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = PrimaryNavy)
                        }
                        AdminLabeledField(
                            label = strings.inactivityTimeoutLabel,
                            value = inactivityTimeout,
                            onValueChange = { inactivityTimeout = it },
                            placeholder = strings.inactivityTimeoutPlaceholder,
                            modifier = Modifier.fillMaxWidth()
                        )
                        if (!isInactivityTimeoutValid) {
                            Text(
                                text = strings.inactivityTimeoutMinError,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = ColorDangerCrimson,
                                modifier = Modifier.padding(start = 2.dp)
                            )
                        }
                    }
                }
            }

            // CARD 5: REMOTE WEB ADMINISTRATION (LAN)
            if (viewModel.serverUrls.isNotEmpty()) {
                item(key = "remote-admin-card") {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = SurfaceWhite,
                        border = CardDefaults.outlinedCardBorder().copy(brush = androidx.compose.ui.graphics.SolidColor(DividerBorder)),
                        shadowElevation = 1.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(20.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Language,
                                    contentDescription = null,
                                    tint = PrimaryNavy,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(strings.remoteAdminTitle, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = PrimaryNavy)
                            }

                            Text(
                                strings.remoteAdminSubtitle,
                                fontSize = 13.sp,
                                color = TextSecondaryMuted
                            )

                            viewModel.serverUrls.forEach { url ->
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = SurfaceContainerLight,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = url,
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = AccentNavy
                                        )

                                        Button(
                                            onClick = {
                                                clipboardManager.setText(AnnotatedString(url))
                                                copiedUrl = url
                                            },
                                            shape = RoundedCornerShape(6.dp),
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = if (copiedUrl == url) ColorSuccessEmerald else PrimaryNavy
                                            ),
                                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                Icon(
                                                    imageVector = if (copiedUrl == url) Icons.Default.Check else Icons.Default.ContentCopy,
                                                    contentDescription = null,
                                                    tint = SurfaceWhite,
                                                    modifier = Modifier.size(13.dp)
                                                )
                                                Text(
                                                    text = if (copiedUrl == url) strings.urlCopiedToast else strings.copyUrlBtn,
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = SurfaceWhite
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            Text(
                                strings.remoteAdminFirewallNotice,
                                fontSize = 12.sp,
                                color = TextSecondaryMuted
                            )
                        }
                    }
                }
            }

            // CARD 6: MICROSOFT ONEDRIVE INTEGRATION
            item(key = "onedrive-integration-card") {
                val settingsState by viewModel.settings.collectAsState()

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = SurfaceWhite,
                    border = CardDefaults.outlinedCardBorder().copy(brush = androidx.compose.ui.graphics.SolidColor(DividerBorder)),
                    shadowElevation = 1.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Default.Cloud,
                                    contentDescription = null,
                                    tint = PrimaryNavy,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(strings.oneDriveIntegrationTitle, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = PrimaryNavy)
                            }

                            val isConnected = !settingsState.oneDriveRefreshToken.isNullOrBlank()
                            Surface(
                                color = if (isConnected) ColorSuccessEmerald.copy(alpha = 0.12f) else ColorDangerCrimson.copy(alpha = 0.12f),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Text(
                                    text = if (isConnected) strings.connected else strings.disconnected,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isConnected) ColorSuccessEmerald else ColorDangerCrimson
                                )
                            }
                        }

                        var clientIdInput by remember(settingsState.oneDriveClientId) { mutableStateOf(settingsState.oneDriveClientId) }
                        LaunchedEffect(clientIdInput) {
                            if (clientIdInput != settingsState.oneDriveClientId) {
                                kotlinx.coroutines.delay(600)
                                viewModel.updateOneDriveClientId(clientIdInput)
                            }
                        }
                        OutlinedTextField(
                            value = clientIdInput,
                            onValueChange = {
                                clientIdInput = it
                            },
                            label = { Text(strings.azureClientIdLabel) },
                            placeholder = { Text(strings.azureClientIdPlaceholder) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )

                        if (!settingsState.oneDriveRefreshToken.isNullOrBlank()) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text(
                                        text = strings.oneDriveAccountLabel(settingsState.oneDriveAccountEmail ?: strings.microsoftAccount),
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = PrimaryNavy
                                    )
                                    if (!settingsState.oneDriveAccountName.isNullOrBlank()) {
                                        Text(
                                            text = settingsState.oneDriveAccountName ?: "",
                                            fontSize = 11.sp,
                                            color = Color.Gray
                                        )
                                    }
                                }

                                OutlinedButton(
                                    onClick = { viewModel.requestDisconnectOneDrive() },
                                    shape = RoundedCornerShape(8.dp),
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = ColorDangerCrimson)
                                ) {
                                    Text(strings.disconnectOneDrive)
                                }
                            }
                        } else {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = strings.connectOneDriveDesc,
                                    fontSize = 12.sp,
                                    color = Color.DarkGray,
                                    modifier = Modifier.weight(1f).padding(end = 12.dp)
                                )

                                Button(
                                    onClick = { viewModel.startOneDriveAuth() },
                                    shape = RoundedCornerShape(8.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = AccentNavy)
                                ) {
                                    Text(strings.connectOneDrive)
                                }
                            }
                        }
                    }
                }
            }

            // CARD 7: BACKUP ROUTINES MANAGEMENT
            item(key = "backup-routines-card") {
                val routines by viewModel.routines.collectAsState()

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = SurfaceWhite,
                    border = CardDefaults.outlinedCardBorder().copy(brush = androidx.compose.ui.graphics.SolidColor(DividerBorder)),
                    shadowElevation = 1.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Default.Inventory,
                                    contentDescription = null,
                                    tint = PrimaryNavy,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(strings.configuredBackupRoutinesTitle, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = PrimaryNavy)
                                Surface(
                                    color = PrimaryNavy.copy(alpha = 0.1f),
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Text(strings.routinesCountBadge(routines.size), modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp), fontSize = 11.sp, fontWeight = FontWeight.Bold, color = PrimaryNavy)
                                }
                            }

                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OutlinedButton(
                                    onClick = { viewModel.openBackupNowLocalDialog() },
                                    shape = RoundedCornerShape(8.dp),
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = PrimaryNavy)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Save,
                                            contentDescription = null,
                                            tint = PrimaryNavy,
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Text(strings.backupNowLocalBtn, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                    }
                                }

                                Button(
                                    onClick = { viewModel.openCreateRoutineDialog() },
                                    shape = RoundedCornerShape(8.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = AccentNavy)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Add,
                                            contentDescription = null,
                                            tint = SurfaceWhite,
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Text(strings.createRoutine, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }

                        if (routines.isEmpty()) {
                            Card(
                                colors = CardDefaults.cardColors(containerColor = SurfaceContainerHighLight),
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(16.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(strings.noRoutinesYet, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = PrimaryNavy)
                                    Text(strings.noRoutinesYetSub, fontSize = 12.sp, color = AccentNavy)
                                }
                            }
                        } else {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                routines.forEach { routine ->
                                    val lastBackupStr = routine.lastBackupTimestamp?.let {
                                        Formatting.formatTimestamp(it)
                                    } ?: strings.never

                                    val nextDueStr = if (routine.scheduleConfig is de.joelneumann.lojinha.domain.model.BackupScheduleConfig.OnDataChange) {
                                        strings.onRealtimeEvent
                                    } else {
                                        val nextDue = routine.calculateNextDueTimestamp()
                                        if (nextDue == Long.MAX_VALUE) {
                                            strings.never
                                        } else {
                                            Formatting.formatTimestamp(nextDue)
                                        }
                                    }

                                    val scheduleBadgeText = when (val cfg = routine.scheduleConfig) {
                                        is de.joelneumann.lojinha.domain.model.BackupScheduleConfig.Timed -> strings.badgeTimed(cfg.timeOfDay)
                                        is de.joelneumann.lojinha.domain.model.BackupScheduleConfig.Interval -> strings.badgeInterval(cfg.intervalHours, cfg.intervalMinutes)
                                        is de.joelneumann.lojinha.domain.model.BackupScheduleConfig.OnDataChange -> strings.badgeRealtime
                                    }

                                    Card(
                                        colors = CardDefaults.cardColors(containerColor = SurfaceContainerHighLight),
                                        shape = RoundedCornerShape(8.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                                    Text(routine.name, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = PrimaryNavy)

                                                    Surface(
                                                        color = PrimaryNavy.copy(alpha = 0.12f),
                                                        shape = RoundedCornerShape(4.dp)
                                                    ) {
                                                        Text(routine.type.name, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp), fontSize = 10.sp, fontWeight = FontWeight.Bold, color = PrimaryNavy)
                                                    }

                                                    Surface(
                                                         color = ColorSuccessEmerald.copy(alpha = 0.12f),
                                                         shape = RoundedCornerShape(4.dp)
                                                     ) {
                                                         Text(".${routine.fileType.name.lowercase()}", modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp), fontSize = 10.sp, fontWeight = FontWeight.Bold, color = ColorSuccessEmerald)
                                                     }

                                                     Surface(
                                                         color = PrimaryNavy.copy(alpha = 0.08f),
                                                         shape = RoundedCornerShape(4.dp)
                                                     ) {
                                                         val writeModeText = if (routine.writeMode == de.joelneumann.lojinha.domain.model.BackupWriteMode.OVERWRITE_LATEST) strings.badgeOverwrite else strings.badgeNewFile
                                                         Text(writeModeText, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp), fontSize = 10.sp, fontWeight = FontWeight.Bold, color = PrimaryNavy)
                                                     }

                                                     Surface(
                                                         color = AccentNavy.copy(alpha = 0.12f),
                                                         shape = RoundedCornerShape(4.dp)
                                                     ) {
                                                         Text(scheduleBadgeText, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp), fontSize = 10.sp, fontWeight = FontWeight.Bold, color = AccentNavy)
                                                     }
                                                }

                                                Switch(
                                                    checked = routine.isEnabled,
                                                    onCheckedChange = { viewModel.requestToggleRoutine(routine, it) },
                                                    modifier = Modifier.pointerHoverIcon(PointerIcon.Hand)
                                                )
                                            }

                                            Text(strings.targetPathLabel(routine.backupLocationPath), fontSize = 11.sp, color = AccentNavy)
                                            Text(strings.lastBackupNextDueLabel(lastBackupStr, nextDueStr), fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = PrimaryNavy)

                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                Button(
                                                    onClick = { viewModel.runRoutineNow(routine) },
                                                    shape = RoundedCornerShape(6.dp),
                                                    colors = ButtonDefaults.buttonColors(containerColor = AccentNavy),
                                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                                                ) {
                                                    Row(
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                                    ) {
                                                        Icon(
                                                            imageVector = Icons.Default.PlayArrow,
                                                            contentDescription = null,
                                                            tint = SurfaceWhite,
                                                            modifier = Modifier.size(13.dp)
                                                        )
                                                        Text(strings.runNow, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                                    }
                                                }

                                                OutlinedButton(
                                                    onClick = { viewModel.openEditRoutineDialog(routine) },
                                                    shape = RoundedCornerShape(6.dp),
                                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                                                ) {
                                                    Row(
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                                    ) {
                                                        Icon(
                                                            imageVector = Icons.Default.Edit,
                                                            contentDescription = null,
                                                            tint = PrimaryNavy,
                                                            modifier = Modifier.size(13.dp)
                                                        )
                                                        Text(strings.edit, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = PrimaryNavy)
                                                    }
                                                }

                                                OutlinedButton(
                                                    onClick = { viewModel.requestDeleteRoutine(routine) },
                                                    shape = RoundedCornerShape(6.dp),
                                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = ColorDangerCrimson),
                                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                                                ) {
                                                    Row(
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                                    ) {
                                                        Icon(
                                                            imageVector = Icons.Default.Delete,
                                                            contentDescription = null,
                                                            tint = ColorDangerCrimson,
                                                            modifier = Modifier.size(13.dp)
                                                        )
                                                        Text(strings.delete, fontSize = 11.sp, fontWeight = FontWeight.Bold)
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
            }

            // CARD 8: DATABASE RESTORE (.DB) & DATA WIPE
            item(key = "restore-wipe-card") {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = SurfaceWhite,
                    border = CardDefaults.outlinedCardBorder().copy(brush = androidx.compose.ui.graphics.SolidColor(DividerBorder)),
                    shadowElevation = 1.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Restore,
                                contentDescription = null,
                                tint = PrimaryNavy,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(strings.databaseRestoreResetTitle, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = PrimaryNavy)
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Button(
                                onClick = {
                                    pickFile(strings.selectDbBackupFile, ".db") { selectedFile ->
                                        viewModel.setRestoreDbFile(selectedFile)
                                    }
                                },
                                shape = RoundedCornerShape(8.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = ColorDangerCrimson),
                                modifier = Modifier.weight(1f)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.RestoreFromTrash,
                                        contentDescription = null,
                                        tint = SurfaceWhite,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(strings.restoreDatabaseBtn, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = SurfaceWhite)
                                }
                            }

                            Button(
                                onClick = {
                                    viewModel.setShowWipeDataDialog(true)
                                },
                                shape = RoundedCornerShape(8.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = ColorDangerCrimson),
                                modifier = Modifier.weight(1f)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.DeleteForever,
                                        contentDescription = null,
                                        tint = SurfaceWhite,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(strings.factoryResetBtn, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = SurfaceWhite)
                                }
                            }
                        }
                    }
                }
            }

            // CARD 9: CSV DATA IMPORT
            item(key = "csv-import-card") {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = SurfaceWhite,
                    border = CardDefaults.outlinedCardBorder().copy(brush = androidx.compose.ui.graphics.SolidColor(DividerBorder)),
                    shadowElevation = 1.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.FileUpload,
                                contentDescription = null,
                                tint = PrimaryNavy,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(strings.importCsvDataTitle, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = PrimaryNavy)
                        }
                        Text(strings.importCsvDataDesc, fontSize = 12.sp, color = AccentNavy)

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    pickFile(strings.selectProductsCsvFile, ".csv") { selectedFile ->
                                        viewModel.prepareCsvImport(selectedFile, "Products")
                                    }
                                },
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Sell,
                                        contentDescription = null,
                                        tint = PrimaryNavy,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Text(strings.importProductsCsvBtn, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = PrimaryNavy)
                                }
                            }

                            OutlinedButton(
                                onClick = {
                                    pickFile(strings.selectUsersCsvFile, ".csv") { selectedFile ->
                                        viewModel.prepareCsvImport(selectedFile, "Users")
                                    }
                                },
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Person,
                                        contentDescription = null,
                                        tint = PrimaryNavy,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Text(strings.importUsersCsvBtn, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = PrimaryNavy)
                                }
                            }

                            OutlinedButton(
                                onClick = {
                                    pickFile(strings.selectVeggieProductsCsvFile, ".csv") { selectedFile ->
                                        viewModel.prepareCsvImport(selectedFile, "VeggieProducts")
                                    }
                                },
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Eco,
                                        contentDescription = null,
                                        tint = ColorSuccessEmerald,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Text(strings.importVeggieProductsCsvBtn, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = PrimaryNavy)
                                }
                            }

                            OutlinedButton(
                                onClick = {
                                    viewModel.openVeggieImagesFolder()
                                },
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.FolderOpen,
                                        contentDescription = null,
                                        tint = PrimaryNavy,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Text(strings.openVeggieImagesFolderBtn, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = PrimaryNavy)
                                }
                            }
                        }
                    }
                }
            }

            // CARD 10: ADMIN MASTER PASSWORD
            item(key = "admin-security-card") {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = SurfaceWhite,
                    border = CardDefaults.outlinedCardBorder().copy(brush = androidx.compose.ui.graphics.SolidColor(DividerBorder)),
                    shadowElevation = 1.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Lock,
                                contentDescription = null,
                                tint = PrimaryNavy,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(strings.adminMasterPasswordTitle, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = PrimaryNavy)
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            AdminLabeledField(
                                label = strings.newPasswordLabel,
                                value = newPassword,
                                onValueChange = { newPassword = it },
                                placeholder = strings.newPasswordPlaceholder,
                                visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                                 trailingIcon = {
                                    IconButton(onClick = { showPassword = !showPassword }) {
                                        Icon(
                                            imageVector = if (showPassword) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                            contentDescription = strings.togglePasswordVisibility,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                },
                                modifier = Modifier.weight(1f)
                            )

                            AdminLabeledField(
                                label = strings.confirmNewPasswordLabel,
                                value = confirmPassword,
                                onValueChange = { confirmPassword = it },
                                placeholder = strings.confirmNewPasswordPlaceholder,
                                visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                                trailingIcon = {
                                    IconButton(onClick = { showPassword = !showPassword }) {
                                        Icon(
                                            imageVector = if (showPassword) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                            contentDescription = strings.togglePasswordVisibility,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                },
                                modifier = Modifier.weight(1f)
                            )
                        }

                        if (isPasswordEntered) {
                            if (!doPasswordsMatch) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Error,
                                        contentDescription = null,
                                        tint = ColorDangerCrimson,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(strings.passwordsDoNotMatch, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = ColorDangerCrimson)
                                }
                            } else if (newPassword.isNotBlank()) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Check,
                                        contentDescription = null,
                                        tint = ColorSuccessEmerald,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(strings.passwordsMatch, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = ColorSuccessEmerald)
                                }
                            }
                        }
                    }
                }
            }

            // CARD 11: SUPPORT CONTACT
            item(key = "support-contact-card") {
                val uriHandler = androidx.compose.ui.platform.LocalUriHandler.current

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = SurfaceWhite,
                    border = CardDefaults.outlinedCardBorder().copy(brush = androidx.compose.ui.graphics.SolidColor(DividerBorder)),
                    shadowElevation = 1.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ContactSupport,
                                contentDescription = null,
                                tint = PrimaryNavy,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(strings.supportContactTitle, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = PrimaryNavy)
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.Bottom,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            AdminLabeledField(
                                label = strings.supportEmailLabel,
                                value = supportEmail,
                                onValueChange = { supportEmail = it },
                                placeholder = strings.supportEmailPlaceholder,
                                enabled = !isSupportEmailLocked,
                                modifier = Modifier.weight(1f)
                            )
                            if (isSupportEmailLocked) {
                                IconButton(
                                    onClick = { showUnlockSupportEmailDialog = true },
                                    modifier = Modifier.size(48.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Lock,
                                        contentDescription = strings.unlockSupportEmailTitle,
                                        tint = PrimaryNavy.copy(alpha = 0.6f),
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }

                        if (showUnlockSupportEmailDialog) {
                            AlertDialog(
                                onDismissRequest = { showUnlockSupportEmailDialog = false },
                                containerColor = SurfaceWhite,
                                shape = RoundedCornerShape(16.dp),
                                properties = DialogProperties(dismissOnBackPress = true, dismissOnClickOutside = true),
                                modifier = Modifier.confirmationDialogKeys(
                                    onCancel = { showUnlockSupportEmailDialog = false },
                                    onConfirm = { isSupportEmailLocked = false; showUnlockSupportEmailDialog = false }
                                ),
                                title = {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Lock,
                                            contentDescription = null,
                                            tint = PrimaryNavy,
                                            modifier = Modifier.size(20.dp)
                                        )
                                        Text(
                                            text = strings.unlockSupportEmailTitle,
                                            fontSize = 18.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = PrimaryNavy
                                        )
                                    }
                                },
                                text = {
                                    Text(
                                        text = strings.unlockSupportEmailMessage,
                                        fontSize = 14.sp,
                                        color = TextSecondarySubtle
                                    )
                                },
                                confirmButton = {
                                    Button(
                                        onClick = { isSupportEmailLocked = false; showUnlockSupportEmailDialog = false },
                                        colors = ButtonDefaults.buttonColors(containerColor = PrimaryNavy)
                                    ) {
                                        Text(strings.unlockSupportEmailConfirm, color = SurfaceWhite, fontWeight = FontWeight.Bold)
                                    }
                                },
                                dismissButton = {
                                    OutlinedButton(onClick = { showUnlockSupportEmailDialog = false }) {
                                        Text(strings.cancel)
                                    }
                                }
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    val email = supportEmail.takeIf { it.isNotBlank() } ?: ""
                                    uriHandler.openUri("mailto:$email")
                                },
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Email,
                                        contentDescription = null,
                                        tint = PrimaryNavy,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Text(strings.contactSupportBtn, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = PrimaryNavy)
                                }
                            }

                            OutlinedButton(
                                onClick = {
                                    uriHandler.openUri("https://github.com/Joelneumann/lojinha-system")
                                },
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Code,
                                        contentDescription = null,
                                        tint = PrimaryNavy,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Text(strings.githubRepoBtn, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = PrimaryNavy)
                                }
                            }
                        }

                        HorizontalDivider(color = DividerBorder, thickness = 1.dp)

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.BugReport,
                                contentDescription = null,
                                tint = PrimaryNavy,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(strings.diagnosticsSectionTitle, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = PrimaryNavy)
                        }

                        if (viewModel.logDirectoryPath.isNotBlank()) {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    "${strings.logFolderLabel}: ${viewModel.logDirectoryPath}",
                                    fontSize = 12.sp,
                                    color = AccentNavy
                                )
                                if (logFolderSize.isNotBlank()) {
                                    Text(
                                        strings.logSizeLabel(logFolderSize),
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = PrimaryNavy
                                    )
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Button(
                                onClick = {
                                    val email = supportEmail.takeIf { it.isNotBlank() } ?: ""
                                    viewModel.exportSupportBundle(prepareEmail = true, recipientEmail = email)
                                },
                                shape = RoundedCornerShape(8.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = PrimaryNavy),
                                modifier = Modifier.weight(1f)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Email,
                                        contentDescription = null,
                                        tint = SurfaceWhite,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Text(strings.exportAndEmailSupportBundleBtn, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = SurfaceWhite)
                                }
                            }

                            OutlinedButton(
                                onClick = {
                                    viewModel.exportSupportBundle(prepareEmail = false, recipientEmail = "")
                                },
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Archive,
                                        contentDescription = null,
                                        tint = PrimaryNavy,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Text(strings.exportSupportBundleBtn, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = PrimaryNavy)
                                }
                            }
                        }

                        OutlinedButton(
                            onClick = {
                                viewModel.openLogFolder()
                            },
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.FolderOpen,
                                    contentDescription = null,
                                    tint = PrimaryNavy,
                                    modifier = Modifier.size(15.dp)
                                )
                                Text(strings.openLogFolderBtn, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = PrimaryNavy)
                            }
                        }
                    }
                }
            }

            // CARD 12: SYSTEM & KIOSK ACTIONS
            item(key = "kiosk-actions-card") {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = SurfaceWhite,
                    border = CardDefaults.outlinedCardBorder().copy(brush = androidx.compose.ui.graphics.SolidColor(DividerBorder)),
                    shadowElevation = 1.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.PowerSettingsNew,
                                    contentDescription = null,
                                    tint = ColorDangerCrimson,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(strings.kioskActionsTitle, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = PrimaryNavy)
                            }

                            Text(
                                text = strings.appVersionLabel(AppVersion.CURRENT),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                                color = TextSecondaryMuted
                            )
                        }

                        Button(
                            onClick = { viewModel.openExitConfirmationDialog() },
                            shape = RoundedCornerShape(8.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = ColorDangerCrimson)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ExitToApp,
                                    contentDescription = null,
                                    tint = SurfaceWhite,
                                    modifier = Modifier.size(15.dp)
                                )
                                Text(strings.exitKioskBtn, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = SurfaceWhite)
                            }
                        }
                    }
                }
            }
        }

        AppVerticalScrollbar(
            scrollState = listState,
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .fillMaxHeight()
                .padding(vertical = 4.dp)
        )
    }

    val showExitConfirmationDialog by viewModel.showExitConfirmationDialog.collectAsState()
    if (showExitConfirmationDialog) {
        AlertDialog(
            onDismissRequest = { viewModel.dismissExitConfirmationDialog() },
            properties = DialogProperties(dismissOnBackPress = true, dismissOnClickOutside = true),
            modifier = Modifier.confirmationDialogKeys(
                onCancel = { viewModel.dismissExitConfirmationDialog() },
                onConfirm = { viewModel.confirmExitApplication() }
            ),
            title = { Text(strings.exitKioskConfirmTitle, fontWeight = FontWeight.Bold, color = PrimaryNavy) },
            text = { Text(strings.exitKioskConfirmMessage, color = PrimaryNavy) },
            confirmButton = {
                Button(
                    onClick = { viewModel.confirmExitApplication() },
                    colors = ButtonDefaults.buttonColors(containerColor = ColorDangerCrimson)
                ) {
                    Text(strings.exitConfirmBtn, color = SurfaceWhite, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                OutlinedButton(
                    onClick = { viewModel.dismissExitConfirmationDialog() }
                ) {
                    Text(strings.cancel, color = PrimaryNavy)
                }
            },
            containerColor = SurfaceWhite,
            shape = RoundedCornerShape(12.dp)
        )
    }

    // MULTI-APPROVAL DIALOG TRIGGERS
    if (activeRestoreDbFile != null) {
        DbRestoreMultiApprovalDialog(
            file = activeRestoreDbFile!!,
            adminPasswordHash = settings.adminPasswordHash,
            isExecuting = isRestoringDb,
            onConfirmRestore = { preserveRoutines, preservePass ->
                viewModel.executeDbRestore(activeRestoreDbFile!!, preserveRoutines, preservePass)
            },
            onDismiss = {
                viewModel.setRestoreDbFile(null)
            }
        )
    }

    if (showWipeDataDialog) {
        WipeDataMultiApprovalDialog(
            adminPasswordHash = settings.adminPasswordHash,
            isExecuting = isWipingData,
            onConfirmWipe = { preserveRoutines, preservePass ->
                viewModel.executeWipeData(preserveRoutines, preservePass)
            },
            onDismiss = {
                viewModel.setShowWipeDataDialog(false)
            }
        )
    }

    if (csvImportPreview != null) {
        CsvImportMultiApprovalDialog(
            file = csvImportPreview!!.first,
            importResultPreview = csvImportPreview!!.second,
            importType = csvImportType,
            adminPasswordHash = settings.adminPasswordHash,
            isExecuting = isImportingCsv,
            onConfirmImport = {
                viewModel.executeCsvImport()
            },
            onDismiss = {
                viewModel.clearCsvImportPreview()
            }
        )
    }

    val showRoutineDialog by viewModel.showRoutineDialog.collectAsState()
    val editingRoutine by viewModel.editingRoutine.collectAsState()

    val showBackupNowLocalDialog by viewModel.showBackupNowLocalDialog.collectAsState()
    val isExecutingBackupNow by viewModel.isExecutingBackupNow.collectAsState()
    val lastLocalBackupPath by viewModel.lastLocalBackupPath.collectAsState()

    if (showBackupNowLocalDialog) {
        val routines by viewModel.routines.collectAsState()
        val defaultPath = lastLocalBackupPath.ifBlank {
            routines.firstOrNull { it.type == de.joelneumann.lojinha.domain.model.BackupType.LOCAL && it.backupLocationPath.isNotBlank() }?.backupLocationPath ?: ""
        }
        de.joelneumann.lojinha.ui.components.admin.BackupNowLocalDialog(
            initialPath = defaultPath,
            isExecuting = isExecutingBackupNow,
            onExecuteBackup = { path, fileType, writeMode ->
                viewModel.executeBackupNowLocal(path, fileType, writeMode)
            },
            onDismiss = {
                viewModel.closeBackupNowLocalDialog()
            }
        )
    }

    val routineToDelete by viewModel.routineToDelete.collectAsState()
    val routineToToggle by viewModel.routineToToggle.collectAsState()

    if (showRoutineDialog) {
        de.joelneumann.lojinha.ui.components.admin.BackupRoutineDialog(
            initialRoutine = editingRoutine,
            onSaveRoutine = { routine ->
                viewModel.saveBackupRoutine(routine)
            },
            onDismiss = {
                viewModel.closeRoutineDialog()
            }
        )
    }

    if (routineToDelete != null) {
        de.joelneumann.lojinha.ui.components.admin.DeleteRoutineConfirmationDialog(
            routine = routineToDelete!!,
            onConfirmDelete = {
                viewModel.confirmDeleteRoutine()
            },
            onDismiss = {
                viewModel.cancelDeleteRoutine()
            }
        )
    }

    if (routineToToggle != null) {
        de.joelneumann.lojinha.ui.components.admin.ToggleRoutineConfirmationDialog(
            routine = routineToToggle!!.first,
            targetState = routineToToggle!!.second,
            onConfirmToggle = {
                viewModel.confirmToggleRoutine()
            },
            onDismiss = {
                viewModel.cancelToggleRoutine()
            }
        )
    }

    val showOneDriveAuthDialog by viewModel.showOneDriveAuthDialog.collectAsState()
    val oneDriveAuthStatus by viewModel.oneDriveAuthStatus.collectAsState()
    val showOneDriveDisconnectDialog by viewModel.showOneDriveDisconnectDialog.collectAsState()
    val showOneDriveSuccessDialog by viewModel.showOneDriveSuccessDialog.collectAsState()

    if (showOneDriveAuthDialog) {
        de.joelneumann.lojinha.ui.components.admin.OneDriveAuthDialog(
            statusMessage = oneDriveAuthStatus,
            onDismiss = { viewModel.cancelOneDriveAuth() }
        )
    }

    if (showOneDriveDisconnectDialog) {
        de.joelneumann.lojinha.ui.components.admin.OneDriveDisconnectDialog(
            accountEmail = settings.oneDriveAccountEmail,
            onConfirm = { viewModel.confirmDisconnectOneDrive() },
            onDismiss = { viewModel.cancelDisconnectOneDrive() }
        )
    }

    if (showOneDriveSuccessDialog != null) {
        de.joelneumann.lojinha.ui.components.admin.OneDriveSuccessDialog(
            accountEmail = showOneDriveSuccessDialog!!,
            onDismiss = { viewModel.dismissOneDriveSuccessDialog() }
        )
    }
}
}
