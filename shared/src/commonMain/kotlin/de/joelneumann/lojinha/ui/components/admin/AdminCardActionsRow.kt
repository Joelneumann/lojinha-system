package de.joelneumann.lojinha.ui.components.admin

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.joelneumann.lojinha.ui.components.general.HorizontalScrollableRow
import de.joelneumann.lojinha.ui.i18n.I18n
import de.joelneumann.lojinha.ui.theme.*

@Composable
fun AdminCardActionsRow(
    onEdit: () -> Unit,
    toggleStatusText: String,
    onToggleStatus: () -> Unit,
    isStatusActive: Boolean,
    onDelete: () -> Unit,
    onHistory: (() -> Unit)? = null,
    onAddToShoppingList: (() -> Unit)? = null,
    onCustomExpense: (() -> Unit)? = null,
    onCustomIncome: (() -> Unit)? = null,
    onExportPdf: (() -> Unit)? = null,
    onExportCsv: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val strings = I18n.current

    HorizontalScrollableRow(
        modifier = modifier.fillMaxWidth(),
        fillAvailableWidth = true,
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Button(
                onClick = onEdit,
                colors = ButtonDefaults.buttonColors(containerColor = AccentNavy),
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.height(40.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Edit,
                        contentDescription = null,
                        tint = SurfaceWhite,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = strings.edit,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = SurfaceWhite,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }

            if (onHistory != null) {
                OutlinedButton(
                    onClick = onHistory,
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.height(40.dp),
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = PrimaryNavy
                    )
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.History,
                            contentDescription = null,
                            tint = PrimaryNavy,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = strings.history,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = PrimaryNavy,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }

            if (onAddToShoppingList != null) {
                OutlinedButton(
                    onClick = onAddToShoppingList,
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.height(40.dp),
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = AccentNavy
                    )
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.AddShoppingCart,
                            contentDescription = null,
                            tint = AccentNavy,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = strings.shoppingListAddToBtn,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = AccentNavy,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }

            if (onCustomExpense != null) {
                OutlinedButton(
                    onClick = onCustomExpense,
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.height(40.dp),
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = PrimaryNavy
                    )
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ReceiptLong,
                            contentDescription = null,
                            tint = PrimaryNavy,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = strings.customExpense,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = PrimaryNavy,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }

            if (onCustomIncome != null) {
                OutlinedButton(
                    onClick = onCustomIncome,
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.height(40.dp),
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = PrimaryNavy
                    )
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.AddCircle,
                            contentDescription = null,
                            tint = PrimaryNavy,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = strings.customIncome,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = PrimaryNavy,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }

            if (onExportPdf != null) {
                OutlinedButton(
                    onClick = onExportPdf,
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.height(40.dp),
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = PrimaryNavy
                    )
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Print,
                            contentDescription = null,
                            tint = PrimaryNavy,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = strings.printTransactions,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = PrimaryNavy,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }

            if (onExportCsv != null) {
                CompactCsvExportButton(
                    onClick = onExportCsv,
                    modifier = Modifier.height(40.dp)
                )
            }
        }

        Spacer(modifier = Modifier.width(12.dp))

        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedButton(
                onClick = onToggleStatus,
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.height(40.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = if (isStatusActive) Icons.Default.Warning else Icons.Default.CheckCircle,
                        contentDescription = null,
                        tint = if (isStatusActive) ColorWarningAmber else ColorSuccessEmerald,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = toggleStatusText.trim(),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (isStatusActive) ColorWarningAmber else ColorSuccessEmerald,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }

            Button(
                onClick = onDelete,
                colors = ButtonDefaults.buttonColors(containerColor = ColorDangerCrimson),
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.height(40.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Delete,
                        contentDescription = null,
                        tint = SurfaceWhite,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = strings.delete,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = SurfaceWhite,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }
    }
}

