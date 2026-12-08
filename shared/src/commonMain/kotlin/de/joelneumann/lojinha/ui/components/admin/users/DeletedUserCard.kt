package de.joelneumann.lojinha.ui.components.admin.users

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.joelneumann.lojinha.domain.model.User
import de.joelneumann.lojinha.ui.components.admin.AdminBadgeType
import de.joelneumann.lojinha.ui.components.admin.AdminStatusBadge
import de.joelneumann.lojinha.ui.components.userselection.UserAvatar
import de.joelneumann.lojinha.ui.i18n.I18n
import de.joelneumann.lojinha.ui.theme.*
import de.joelneumann.lojinha.ui.utils.Formatting
import androidx.compose.ui.window.DialogProperties
import de.joelneumann.lojinha.ui.utils.confirmationDialogKeys

@Composable
fun DeletedUserCard(
    user: User,
    onRestoreUser: () -> Unit,
    modifier: Modifier = Modifier,
    allUsers: List<User> = emptyList()
) {
    val strings = I18n.current
    var showRestoreConfirm by remember { mutableStateOf(false) }

    val hasBarcodeCollision = remember(user, allUsers) {
        val b = user.userBarcode
        val bn = user.userBarcodeNumber
        if (b == null && bn == null) false
        else allUsers.any { other ->
            !other.isDeleted && other.id != user.id && (
                (b != null && (other.userBarcode.equals(b, ignoreCase = true) || other.userBarcodeNumber.equals(b, ignoreCase = true))) ||
                (bn != null && (other.userBarcode.equals(bn, ignoreCase = true) || other.userBarcodeNumber.equals(bn, ignoreCase = true)))
            )
        }
    }

    Surface(
        shape = RoundedCornerShape(10.dp),
        color = SurfaceWhite,
        border = CardDefaults.outlinedCardBorder().copy(
            brush = androidx.compose.ui.graphics.SolidColor(DividerBorder)
        ),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                UserAvatar(
                    user = user,
                    modifier = Modifier.size(40.dp),
                    fontSize = 15.sp
                )

                Column {
                    @OptIn(ExperimentalLayoutApi::class)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        itemVerticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = user.name,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            color = PrimaryNavy
                        )
                        AdminStatusBadge(
                            text = strings.deleted,
                            type = AdminBadgeType.DANGER
                        )
                    }
                    Text(
                        text = "${strings.balance}: ${Formatting.formatBrl(user.balance)}" +
                                if (user.userBarcodeNumber != null) strings.userBarcodeIdBadge(user.userBarcodeNumber) else "",
                        fontSize = 13.sp,
                        color = TextSecondaryMuted
                    )
                }
            }

            Button(
                onClick = { showRestoreConfirm = true },
                colors = ButtonDefaults.buttonColors(containerColor = ColorSuccessEmerald),
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.height(38.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Restore,
                        contentDescription = null,
                        tint = SurfaceWhite,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(strings.restoreUserBtn, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = SurfaceWhite, maxLines = 1, softWrap = false)
                }
            }
        }
    }

    if (showRestoreConfirm) {
        AlertDialog(
            onDismissRequest = { showRestoreConfirm = false },
            containerColor = SurfaceWhite,
            shape = RoundedCornerShape(16.dp),
            properties = DialogProperties(dismissOnBackPress = true, dismissOnClickOutside = true),
            modifier = Modifier.confirmationDialogKeys(
                onCancel = { showRestoreConfirm = false },
                onConfirm = {
                    onRestoreUser()
                    showRestoreConfirm = false
                }
            ),
            title = { Text(strings.confirmUserRestorationTitle, fontWeight = FontWeight.Bold, color = ColorSuccessEmerald) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(strings.confirmUserRestorationMsg(user.name))
                    if (hasBarcodeCollision) {
                        Text(
                            text = strings.restoredUserBarcodeCollisionNotice,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = ColorWarningAmber
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onRestoreUser()
                        showRestoreConfirm = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ColorSuccessEmerald)
                ) {
                    Text(strings.yesRestoreUser, color = SurfaceWhite, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                OutlinedButton(onClick = { showRestoreConfirm = false }) {
                    Text(strings.cancel)
                }
            }
        )
    }
}
