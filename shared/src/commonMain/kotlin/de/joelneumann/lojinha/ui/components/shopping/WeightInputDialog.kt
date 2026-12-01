package de.joelneumann.lojinha.ui.components.shopping

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.*
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import de.joelneumann.lojinha.domain.scale.ScaleConnectionStatus
import de.joelneumann.lojinha.domain.scale.ScaleReadingStatus
import de.joelneumann.lojinha.domain.scale.ScaleUiState
import de.joelneumann.lojinha.ui.components.general.ScaleStatusBar
import de.joelneumann.lojinha.ui.i18n.I18n
import de.joelneumann.lojinha.ui.theme.*
import de.joelneumann.lojinha.ui.utils.Formatting
import de.joelneumann.lojinha.ui.utils.formModalKeys
import de.joelneumann.lojinha.ui.utils.safeRequestFocus
import kotlinx.coroutines.launch

@Composable
fun WeightInputDialog(
    productName: String,
    weightInput: String,
    weightError: String?,
    onWeightInputChange: (String) -> Unit,
    onDismiss: () -> Unit,
    onSubmit: () -> Unit,
    modifier: Modifier = Modifier,
    maxAvailableQuantityText: String? = null,
    scaleState: ScaleUiState? = null
) {
    val strings = I18n.current
    val coroutineScope = rememberCoroutineScope()
    val weightFocusRequester = remember { FocusRequester() }
    var showWeightTooltip by remember { mutableStateOf(false) }
    val canSubmit = weightError == null && weightInput.isNotBlank()

    var textFieldValue by remember {
        mutableStateOf(
            TextFieldValue(
                text = weightInput,
                selection = TextRange(0, weightInput.length)
            )
        )
    }
    var hadFocus by remember { mutableStateOf(false) }
    var justFocused by remember { mutableStateOf(false) }

    LaunchedEffect(weightInput) {
        if (weightInput != textFieldValue.text) {
            textFieldValue = textFieldValue.copy(
                text = weightInput,
                selection = TextRange(0, weightInput.length)
            )
        }
    }

    LaunchedEffect(Unit) {
        weightFocusRequester.safeRequestFocus()
    }

    // Preserve pre-filled weights (e.g. editing an existing cart item) unless the user clicks "Use"
    var hasManualEdit by remember { mutableStateOf(weightInput.isNotBlank()) }
    var lastAutoAppliedGrams by remember {
        mutableStateOf(
            if (weightInput.isNotBlank()) scaleState?.reading?.grams else null
        )
    }
    LaunchedEffect(scaleState?.reading) {
        val reading = scaleState?.reading
        if (!hasManualEdit &&
            scaleState?.config?.enabled == true &&
            scaleState.connectionStatus == ScaleConnectionStatus.CONNECTED &&
            reading != null &&
            reading.isStable &&
            reading.status == ScaleReadingStatus.OK &&
            reading.grams > 0L &&
            reading.grams != lastAutoAppliedGrams
        ) {
            lastAutoAppliedGrams = reading.grams
            onWeightInputChange(Formatting.formatWeightForInput(reading.grams))
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(dismissOnBackPress = true, dismissOnClickOutside = true)
    ) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = SurfaceWhite,
            modifier = modifier
                .width(420.dp)
                .wrapContentHeight()
                .focusable()
                .formModalKeys(
                    onCancel = onDismiss,
                    onConfirm = { if (canSubmit) onSubmit() },
                    confirmEnabled = canSubmit
                )
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = strings.weightDialogTitle,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    color = PrimaryNavy
                )

                Spacer(modifier = Modifier.height(8.dp))

                Text(
                    text = strings.weightDialogMsg(productName),
                    fontSize = 14.sp,
                    color = TextSecondarySubtle,
                    textAlign = TextAlign.Center
                )

                if (maxAvailableQuantityText != null) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = SurfaceContainerHighLight,
                        border = BorderStroke(1.dp, DividerBorder)
                    ) {
                        Text(
                            text = strings.availableStockLabel(maxAvailableQuantityText),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = TextSecondarySubtle,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                val detectedUnit = Formatting.detectWeightUnit(weightInput)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedTextField(
                        value = textFieldValue,
                        onValueChange = { newValue ->
                            if (justFocused && newValue.text == textFieldValue.text) {
                                textFieldValue = newValue.copy(
                                    selection = TextRange(0, newValue.text.length)
                                )
                                justFocused = false
                            } else {
                                justFocused = false
                                textFieldValue = newValue
                                if (newValue.text != weightInput) {
                                    hasManualEdit = true
                                    onWeightInputChange(newValue.text)
                                }
                            }
                        },
                        textStyle = LocalTextStyle.current.copy(fontSize = 15.sp),
                        singleLine = true,
                        isError = weightError != null,
                        shape = RoundedCornerShape(12.dp),
                        trailingIcon = {
                            IconButton(
                                onClick = {
                                    showWeightTooltip = !showWeightTooltip
                                    coroutineScope.launch { weightFocusRequester.safeRequestFocus() }
                                },
                                modifier = Modifier.size(36.dp)
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = if (showWeightTooltip) PrimaryNavy else Color.Transparent,
                                    border = BorderStroke(
                                        width = 1.5.dp,
                                        color = if (showWeightTooltip) PrimaryNavy else TextSecondaryMuted
                                    ),
                                    modifier = Modifier.size(22.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text(
                                            text = "i",
                                            color = if (showWeightTooltip) SurfaceWhite else TextSecondaryMuted,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                            style = TextStyle(fontFamily = FontFamily.Serif)
                                        )
                                    }
                                }
                            }
                        },
                        modifier = Modifier
                            .weight(1f)
                            .height(56.dp)
                            .focusRequester(weightFocusRequester)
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
                            .onKeyEvent { keyEvent ->
                                if (keyEvent.type == KeyEventType.KeyDown && (keyEvent.key == Key.Enter || keyEvent.key == Key.NumPadEnter)) {
                                    if (canSubmit) {
                                        onSubmit()
                                    }
                                    true
                                } else false
                            },
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = { if (canSubmit) onSubmit() })
                    )

                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (detectedUnit != null) AccentNavy.copy(alpha = 0.12f) else SurfaceContainerLight,
                        border = BorderStroke(
                            width = if (detectedUnit != null) 1.5.dp else 1.dp,
                            color = if (detectedUnit != null) AccentNavy else DividerBorder
                        ),
                        modifier = Modifier
                            .width(68.dp)
                            .height(56.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = detectedUnit?.symbol ?: "—",
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (detectedUnit != null) PrimaryNavy else TextSecondaryMuted
                            )
                        }
                    }
                }

                if (showWeightTooltip) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = SurfaceContainerHighLight,
                        border = CardDefaults.outlinedCardBorder().copy(brush = SolidColor(DividerBorder)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = strings.weightTooltip,
                            fontSize = 12.sp,
                            color = TextSecondarySubtle,
                            modifier = Modifier.padding(12.dp),
                            lineHeight = 16.sp
                        )
                    }
                }

                if (weightError != null) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(weightError, color = ColorDangerCrimson, fontSize = 12.sp)
                }

                if (scaleState != null && scaleState.config.enabled) {
                    val reading = scaleState.reading
                    val canUseScale = scaleState.connectionStatus == ScaleConnectionStatus.CONNECTED &&
                        reading != null &&
                        reading.grams > 0L &&
                        (reading.status == ScaleReadingStatus.OK || reading.status == ScaleReadingStatus.UNSTABLE)
                    Spacer(modifier = Modifier.height(12.dp))
                    ScaleStatusBar(
                        scaleState = scaleState,
                        actionLabel = strings.scaleUseBtn,
                        actionEnabled = canUseScale,
                        onActionClick = {
                            if (reading != null && reading.grams > 0L) {
                                hasManualEdit = false
                                lastAutoAppliedGrams = reading.grams
                                onWeightInputChange(Formatting.formatWeightForInput(reading.grams))
                                coroutineScope.launch { weightFocusRequester.safeRequestFocus() }
                            }
                        },
                        inputActiveLabel = if (!hasManualEdit) strings.scaleInputOnLabel else strings.scaleInputOffLabel,
                        isInputActive = !hasManualEdit,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                Spacer(modifier = Modifier.height(24.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(strings.cancel)
                    }

                    Button(
                        onClick = onSubmit,
                        enabled = canSubmit,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(8.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = AccentNavy)
                    ) {
                        Text(strings.confirm, color = SurfaceWhite)
                    }
                }
            }
        }
    }
}
