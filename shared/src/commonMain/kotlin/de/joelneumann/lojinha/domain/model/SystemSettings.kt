package de.joelneumann.lojinha.domain.model

import kotlinx.serialization.Serializable

@Serializable
data class SystemSettings(
    val adminPasswordHash: String = "8c6976e5b5410415bde908bd4dee15dfb167a9c873fc4bb8a81f6f2ab448a918", // SHA-256 of "admin"
    val globalMarkupPercent: Double = 0.0,
    val usdExchangeRate: Double = 0.18,
    val eurExchangeRate: Double = 0.16,
    val inactivityTimeoutMinutes: Int = 3,
    val backupLocationPath: String = "",
    val autoBackupEnabled: Boolean = false,
    val autoBackupFormat: String = "DB",
    val autoBackupScheduleType: String = "DAILY",
    val autoBackupTime: String = "02:00",
    val autoBackupIntervalHours: Int = 24,
    val lastBackupTimestamp: Long? = null,
    val oneDriveClientId: String = "202e1c94-b152-4751-b0e6-a2a4b8eb4901",
    val oneDriveRefreshToken: String? = null,
    val oneDriveAccountEmail: String? = null,
    val oneDriveAccountName: String? = null,
    val oneDriveDefaultFolder: String = "/LojinhaBackups",
    val oneDriveTenant: String = "common",
    val supportEmail: String? = null,
    val autoUpdateExchangeRates: Boolean = true,
    val lastExchangeRateUpdateTimestamp: Long? = null,
    val yellowBalanceWarningThresholdCents: Long = 300_00L,
    val redBalanceWarningThresholdCents: Long = 0L,
    val veggieAutoOpenEnabled: Boolean = false,
    val veggieAutoOpenDayOfWeek: Int = 1,
    val veggieAutoOpenTime: String = "08:00",
    val defaultVeggieBuyerFeeCents: Long = 0L,
    val defaultVeggieTransportFeeCents: Long = 0L,
    val buyerPasswordHash: String = "",
    val buyerLoginName: String = DEFAULT_BUYER_LOGIN_NAME,
    val diningHallPasswordHash: String = "",
    val diningHallLoginName: String = DEFAULT_DINING_HALL_LOGIN_NAME
) {
    val effectiveBuyerLoginName: String
        get() = buyerLoginName.trim().ifBlank { DEFAULT_BUYER_LOGIN_NAME }

    val effectiveDiningHallLoginName: String
        get() = diningHallLoginName.trim().ifBlank { DEFAULT_DINING_HALL_LOGIN_NAME }

    fun exchangeRateFor(currency: SecondaryCurrency): Double {
        return when (currency) {
            SecondaryCurrency.USD -> usdExchangeRate
            SecondaryCurrency.EUR -> eurExchangeRate
            SecondaryCurrency.NONE -> 0.0
        }
    }

    companion object {
        const val DEFAULT_BUYER_LOGIN_NAME = "Supplier"
        const val MAX_BUYER_LOGIN_NAME_LENGTH = 50
        const val DEFAULT_DINING_HALL_LOGIN_NAME = "DiningHall"
        const val MAX_DINING_HALL_LOGIN_NAME_LENGTH = 50
    }
}
