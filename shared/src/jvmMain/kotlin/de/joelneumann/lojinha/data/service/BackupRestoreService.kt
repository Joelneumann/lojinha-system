package de.joelneumann.lojinha.data.service

import androidx.room.Room
import androidx.room.immediateTransaction
import androidx.room.useWriterConnection
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import de.joelneumann.lojinha.data.database.AppDatabase
import de.joelneumann.lojinha.data.database.Converters
import de.joelneumann.lojinha.data.database.DatabaseFactory
import de.joelneumann.lojinha.data.entity.AdminNoteEntity
import de.joelneumann.lojinha.data.entity.BackupEntity
import de.joelneumann.lojinha.data.entity.BillingListEntity
import de.joelneumann.lojinha.data.entity.BillingListUserEntity
import de.joelneumann.lojinha.data.entity.DiningHallCategoryEntity
import de.joelneumann.lojinha.data.entity.DiningHallMasterItemEntity
import de.joelneumann.lojinha.data.entity.ProductEntity
import de.joelneumann.lojinha.data.entity.ProductStockAdjustmentEntity
import de.joelneumann.lojinha.data.entity.SettingsEntity
import de.joelneumann.lojinha.data.entity.ShoppingListItemEntity
import de.joelneumann.lojinha.data.entity.TransactionEntity
import de.joelneumann.lojinha.data.entity.UserEntity
import de.joelneumann.lojinha.data.entity.VeggieOrderEntryEntity
import de.joelneumann.lojinha.data.entity.VeggieOrderRoundEntity
import de.joelneumann.lojinha.data.entity.VeggieProductEntity
import de.joelneumann.lojinha.data.entity.VeggieRoundProductSettlementEntity
import de.joelneumann.lojinha.data.entity.VeggieUnitTypeEntity
import de.joelneumann.lojinha.data.entity.VeggieUserFavoriteEntity
import de.joelneumann.lojinha.domain.model.Barcode
import de.joelneumann.lojinha.domain.model.CsvImportResult
import de.joelneumann.lojinha.domain.model.Language
import de.joelneumann.lojinha.domain.model.Product
import de.joelneumann.lojinha.domain.model.SecondaryCurrency
import de.joelneumann.lojinha.domain.model.SystemSettings
import de.joelneumann.lojinha.domain.model.TransactionType
import de.joelneumann.lojinha.domain.model.UnitType
import de.joelneumann.lojinha.domain.model.User
import de.joelneumann.lojinha.domain.model.VeggieQuantityScaling
import de.joelneumann.lojinha.ui.i18n.I18n
import de.joelneumann.lojinha.ui.utils.Formatting
import de.joelneumann.lojinha.ui.utils.IsoWeekUtils
import de.joelneumann.lojinha.ui.utils.isReservedAdminName
import de.joelneumann.lojinha.ui.utils.normalizeUserName
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import kotlin.math.round
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

class BackupRestoreService(
    private val db: AppDatabase,
    private val dbFile: File = de.joelneumann.lojinha.data.database.DatabaseFactory.getDatabaseFile(),
    private val veggieImageDir: File = File(System.getProperty("user.home"), ".lojinha/veggie_images")
) {

    private fun getTimestampString(): String {
        val sdf = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault())
        return sdf.format(Date())
    }

    fun parseBooleanFlexible(str: String): Boolean? = when (str.trim().lowercase()) {
        "true", "1", "yes", "sim", "ja" -> true
        "false", "0", "no", "não", "nao", "nein" -> false
        else -> null
    }

    suspend fun performDbSnapshot(targetFile: File): File = withContext(Dispatchers.IO) {
        if (!dbFile.exists()) {
            db.useWriterConnection { }
        }
        require(dbFile.exists()) { "Database file not found at ${dbFile.absolutePath}" }

        targetFile.parentFile?.mkdirs()
        // Write snapshot to a temporary file first so an error never destroys an existing OVERWRITE_LATEST backup
        val tempFile = File(targetFile.parentFile, "${targetFile.name}.${System.currentTimeMillis()}.tmp")
        if (tempFile.exists()) {
            tempFile.delete()
        }

        // Use native VACUUM INTO for an atomic, crash-consistent live snapshot with full WAL integration
        val escapedPath = tempFile.absolutePath.replace("'", "''")
        val connection = BundledSQLiteDriver().open(dbFile.absolutePath)
        try {
            val busyStmt = connection.prepare("PRAGMA busy_timeout = 5000")
            try {
                busyStmt.step()
            } finally {
                busyStmt.close()
            }
            val stmt = connection.prepare("VACUUM INTO '$escapedPath'")
            try {
                stmt.step()
            } finally {
                stmt.close()
            }
        } finally {
            connection.close()
        }

        if (!tempFile.exists()) {
            throw IllegalStateException("Failed to create database snapshot at ${tempFile.absolutePath}")
        }
        try {
            java.nio.file.Files.move(
                tempFile.toPath(),
                targetFile.toPath(),
                java.nio.file.StandardCopyOption.REPLACE_EXISTING
            )
        } catch (e: Exception) {
            tempFile.delete()
            throw e
        }
        targetFile
    }

    suspend fun performDbBackup(
        destinationDir: File,
        writeMode: de.joelneumann.lojinha.domain.model.BackupWriteMode = de.joelneumann.lojinha.domain.model.BackupWriteMode.CREATE_NEW_FILE
    ): File = withContext(Dispatchers.IO) {
        require(destinationDir.exists() && destinationDir.isDirectory) { "Destination directory does not exist or is not a directory: ${destinationDir.absolutePath}" }
        val backupFileName = if (writeMode == de.joelneumann.lojinha.domain.model.BackupWriteMode.OVERWRITE_LATEST) {
            "lojinha_backup_latest.db"
        } else {
            "lojinha_backup_${getTimestampString()}.db"
        }
        val targetFile = File(destinationDir, backupFileName)
        performDbSnapshot(targetFile)
    }

    suspend fun performLocalBackup(
        destinationDir: File,
        fileType: de.joelneumann.lojinha.domain.model.BackupFileType,
        writeMode: de.joelneumann.lojinha.domain.model.BackupWriteMode = de.joelneumann.lojinha.domain.model.BackupWriteMode.CREATE_NEW_FILE
    ): List<File> = withContext(Dispatchers.IO) {
        if (!destinationDir.exists()) {
            destinationDir.mkdirs()
        }
        require(destinationDir.exists() && destinationDir.isDirectory) { "Destination directory does not exist or is not a directory: ${destinationDir.absolutePath}" }
        when (fileType) {
            de.joelneumann.lojinha.domain.model.BackupFileType.DB -> listOf(performDbBackup(destinationDir, writeMode))
            de.joelneumann.lojinha.domain.model.BackupFileType.CSV -> listOf(performCsvBackup(destinationDir, writeMode))
            de.joelneumann.lojinha.domain.model.BackupFileType.BOTH -> {
                val dbResult = performDbBackup(destinationDir, writeMode)
                val csvResult = performCsvBackup(destinationDir, writeMode)
                listOf(dbResult, csvResult)
            }
        }
    }

    suspend fun executeRoutineBackup(routine: de.joelneumann.lojinha.domain.model.BackupRoutine): List<File> = withContext(Dispatchers.IO) {
        val dir = File(routine.backupLocationPath)
        performLocalBackup(dir, routine.fileType, routine.writeMode)
    }

    suspend fun performCsvBackup(
        destinationDir: File,
        writeMode: de.joelneumann.lojinha.domain.model.BackupWriteMode = de.joelneumann.lojinha.domain.model.BackupWriteMode.CREATE_NEW_FILE
    ): File = withContext(Dispatchers.IO) {
        require(destinationDir.exists() && destinationDir.isDirectory) { "Destination directory does not exist: ${destinationDir.absolutePath}" }
        val isOverwriteLatest = writeMode == de.joelneumann.lojinha.domain.model.BackupWriteMode.OVERWRITE_LATEST
        val folderName = if (isOverwriteLatest) {
            "lojinha_csv_export_latest"
        } else {
            "lojinha_csv_export_${getTimestampString()}"
        }
        val finalFolder = File(destinationDir, folderName)
        val exportFolder = if (isOverwriteLatest) {
            File(destinationDir, "${folderName}.${System.currentTimeMillis()}.tmp").apply {
                if (exists()) deleteRecursively()
                mkdirs()
            }
        } else {
            finalFolder.apply { mkdirs() }
        }

        val converters = Converters()

        // 1. Export Products
        val products = db.productDao().getAllProducts().map { it.toDomain() }
        val productsCsv = File(exportFolder, "products.csv")
        val productLines = mutableListOf("id;name;barcodes;basePrice;unitType;stockQuantity;customMarkupPercent;isActive")
        products.forEach { p ->
            val barcodeStr = p.barcodes.joinToString("|") { "${it.code}:${it.description ?: ""}" }
            val line = listOf(
                escapeCsv(p.id),
                escapeCsv(p.name),
                escapeCsv(barcodeStr),
                escapeCsv(Formatting.formatBrlCanonical(p.basePrice)),
                p.unitType.name,
                p.stockQuantity.toString(),
                p.customMarkupPercent?.toString() ?: "",
                p.isActive.toString()
            ).joinToString(CSV_DELIMITER)
            productLines.add(line)
        }
        writeCsvFile(productsCsv, productLines)

        // 2. Export Users
        val users = db.userDao().getAllUsers().map { it.toDomain() }
        val usersCsv = File(exportFolder, "users.csv")
        val userLines = mutableListOf("id;name;nickname;balance;language;secondaryCurrency;pin;userBarcode;userBarcodeNumber;isActive;isDeleted;avatarType;avatarEmoji;avatarColor;requirePinOnKiosk;barcodeBypassPin;separateBuyerPdfPacking")
        users.forEach { u ->
            val line = listOf(
                escapeCsv(u.id),
                escapeCsv(u.name),
                escapeCsv(u.nickname ?: ""),
                escapeCsv(Formatting.formatBrlCanonical(u.balance)),
                u.language.code,
                u.secondaryCurrency.name,
                escapeCsv(u.pin?.let { if (de.joelneumann.lojinha.security.PasswordHasher.isHash(it)) it else de.joelneumann.lojinha.security.PasswordHasher.hash(it) } ?: ""),
                escapeCsv(u.userBarcode ?: ""),
                escapeCsv(u.userBarcodeNumber ?: ""),
                u.isActive.toString(),
                u.isDeleted.toString(),
                escapeCsv(u.avatar.type.name),
                escapeCsv(u.avatar.emoji),
                escapeCsv(u.avatar.colorHex),
                u.requirePinOnKiosk.toString(),
                u.barcodeBypassPin.toString(),
                u.separateBuyerPdfPacking.toString()
            ).joinToString(CSV_DELIMITER)
            userLines.add(line)
        }
        writeCsvFile(usersCsv, userLines)

        // 3. Export Transactions
        val transactions = db.transactionDao().getAllTransactions().map { it.toDomain() }
        val txCsv = File(exportFolder, "transactions.csv")
        val txLines = mutableListOf("id;userId;userNameSnapshot;timestamp;type;referenceTransactionId;note;totalAmount;itemCount;items;userBalanceBefore;userBalanceAfter")
        transactions.forEach { t ->
            val itemsSerialized = converters.fromTransactionItemList(t.items)
            val line = listOf(
                escapeCsv(t.id),
                escapeCsv(t.userId),
                escapeCsv(t.userNameSnapshot),
                t.timestamp.toString(),
                t.type.name,
                escapeCsv(t.referenceTransactionId ?: ""),
                escapeCsv(t.note ?: ""),
                escapeCsv(Formatting.formatBrlCanonical(t.totalAmount)),
                t.items.size.toString(),
                escapeCsv(itemsSerialized),
                t.userBalanceBefore?.let { escapeCsv(Formatting.formatBrlCanonical(it)) } ?: "",
                t.userBalanceAfter?.let { escapeCsv(Formatting.formatBrlCanonical(it)) } ?: ""
            ).joinToString(CSV_DELIMITER)
            txLines.add(line)
        }
        writeCsvFile(txCsv, txLines)

        // 4. Export Combined Billing Lists & Members (QA-05)
        val billingLists = db.billingListDao().getAllBillingLists()
        val billingListUsers = db.billingListDao().getAllBillingListUsers().groupBy { it.listId }
        val usersMap = users.associateBy { it.id }
        val blCsv = File(exportFolder, "billing_lists.csv")
        val blLines = mutableListOf("listId;listName;type;basePrice;comment;isDeleted;userId;userName;quantity")
        billingLists.forEach { bl ->
            val members = billingListUsers[bl.id]
            val priceStr = bl.basePrice?.let { Formatting.formatBrlCanonical(it) } ?: ""
            if (members.isNullOrEmpty()) {
                blLines.add(
                    listOf(
                        escapeCsv(bl.id),
                        escapeCsv(bl.name),
                        bl.type,
                        escapeCsv(priceStr),
                        escapeCsv(bl.comment ?: ""),
                        bl.isDeleted.toString(),
                        "",
                        "",
                        "0"
                    ).joinToString(CSV_DELIMITER)
                )
            } else {
                members.forEach { m ->
                    blLines.add(
                        listOf(
                            escapeCsv(bl.id),
                            escapeCsv(bl.name),
                            bl.type,
                            escapeCsv(priceStr),
                            escapeCsv(bl.comment ?: ""),
                            bl.isDeleted.toString(),
                            escapeCsv(m.userId),
                            escapeCsv(usersMap[m.userId]?.name ?: ""),
                            m.quantity.toString()
                        ).joinToString(CSV_DELIMITER)
                    )
                }
            }
        }
        writeCsvFile(blCsv, blLines)

        // 5. Export Admin Notes & Suggestions
        val notes = db.adminNoteDao().getAllNotes()
        val notesCsv = File(exportFolder, "admin_notes.csv")
        val noteLines = mutableListOf("id;userId;userNameSnapshot;timestamp;message")
        notes.forEach { n ->
            val line = listOf(
                escapeCsv(n.id),
                escapeCsv(n.userId),
                escapeCsv(n.userNameSnapshot),
                n.timestamp.toString(),
                escapeCsv(n.message)
            ).joinToString(CSV_DELIMITER)
            noteLines.add(line)
        }
        writeCsvFile(notesCsv, noteLines)

        // 6. Export Product Stock Adjustments
        val stockAdjustments = db.productStockAdjustmentDao().getAllAdjustments()
        val stockAdjCsv = File(exportFolder, "product_stock_adjustments.csv")
        val stockAdjLines = mutableListOf("id;productId;timestamp;deltaQuantity;resultingQuantity;note")
        stockAdjustments.forEach { sa ->
            val line = listOf(
                escapeCsv(sa.id),
                escapeCsv(sa.productId),
                sa.timestamp.toString(),
                sa.deltaQuantity.toString(),
                sa.resultingQuantity?.toString() ?: "",
                escapeCsv(sa.note ?: "")
            ).joinToString(CSV_DELIMITER)
            stockAdjLines.add(line)
        }
        writeCsvFile(stockAdjCsv, stockAdjLines)

        // 7. Export Veggie Products Catalog
        val veggieUnitsById = db.veggieOrderDao().getAllUnitTypes().associateBy { it.id }
        val veggieProducts = db.veggieOrderDao().getAllVeggieProducts(includeDeleted = true)
        val veggieProductsCsv = File(exportFolder, "veggie_products.csv")
        val veggieProductLines = mutableListOf(
            "id;name;description;estimatedPrice;unitTypeId;unitTypeName;allowDecimals;imageFileName;excludeFromBuyerPdf;separateBuyerPdfPacking;isActive;isDeleted;deliveryUnitTypeId"
        )
        veggieProducts.forEach { vp ->
            val unit = veggieUnitsById[vp.unitTypeId]
            val line = listOf(
                escapeCsv(vp.id),
                escapeCsv(vp.name),
                escapeCsv(vp.description ?: ""),
                vp.estimatedPriceCents?.let { escapeCsv(Formatting.formatBrlCanonical(it)) } ?: "",
                escapeCsv(vp.unitTypeId),
                escapeCsv(unit?.name ?: ""),
                (unit?.allowDecimals ?: false).toString(),
                escapeCsv(vp.imageFileName ?: ""),
                vp.excludeFromBuyerPdf.toString(),
                vp.separateBuyerPdfPacking.toString(),
                vp.isActive.toString(),
                vp.isDeleted.toString(),
                escapeCsv(vp.deliveryUnitTypeId ?: "")
            ).joinToString(CSV_DELIMITER)
            veggieProductLines.add(line)
        }
        writeCsvFile(veggieProductsCsv, veggieProductLines)

        // 8. Export Veggie Orders & Rounds
        val veggieRounds = db.veggieOrderDao().getAllRounds()
        val veggieOrdersCsv = File(exportFolder, "veggie_orders.csv")
        val veggieOrderLines = mutableListOf(
            "roundId;isoYear;weekOfYear;openedAt;closedAt;settledAt;status;buyerOperationFee;transportFee;transporterUserId;entryId;userId;userName;veggieProductId;veggieName;unitName;allowDecimals;orderedQuantity;actualQuantity;marketUnitPrice;productTotalSpent;effectiveUnitPrice;finalItemTotal;deliveryUnitName;deliveryAllowDecimals"
        )
        veggieRounds.forEach { r ->
            val weekInfo = IsoWeekUtils.fromEpochMillis(r.openedAt)
            val entries = db.veggieOrderDao().getRoundEntries(r.id)
            val settlementsByProduct = db.veggieOrderDao().getRoundProductSettlements(r.id).associateBy { it.veggieProductId }
            val buyerFeeStr = Formatting.formatBrlCanonical(r.buyerOperationFeeCents)
            val transportFeeStr = Formatting.formatBrlCanonical(r.transportFeeCents)

            if (entries.isEmpty()) {
                val emptyRoundLine = listOf(
                    escapeCsv(r.id),
                    weekInfo.isoYear.toString(),
                    weekInfo.weekOfYear.toString(),
                    r.openedAt.toString(),
                    r.closedAt?.toString() ?: "",
                    r.settledAt?.toString() ?: "",
                    r.status,
                    escapeCsv(buyerFeeStr),
                    escapeCsv(transportFeeStr),
                    escapeCsv(r.transporterUserId ?: ""),
                    "", "", "", "", "", "", "", "", "", "", "", "", "", "", ""
                ).joinToString(CSV_DELIMITER)
                veggieOrderLines.add(emptyRoundLine)
            } else {
                entries.forEach { e ->
                    val settlement = settlementsByProduct[e.veggieProductId]
                    val orderedStr = VeggieQuantityScaling.formatScaledQuantity(e.orderedQuantityScaled, e.allowDecimalsSnapshot)
                    val actualStr = e.actualQuantityScaled?.let {
                        VeggieQuantityScaling.formatScaledQuantity(it, e.deliveryAllowDecimalsSnapshot ?: e.allowDecimalsSnapshot)
                    } ?: ""
                    val marketUnitStr = settlement?.marketUnitPriceCents?.let { Formatting.formatBrlCanonical(it) } ?: ""
                    val totalSpentStr = settlement?.totalSpentCents?.let { Formatting.formatBrlCanonical(it) } ?: ""
                    val effectiveUnitStr = e.effectiveUnitPriceCents?.let { Formatting.formatBrlCanonical(it) } ?: ""
                    val finalItemTotalStr = e.finalItemTotalCents?.let { Formatting.formatBrlCanonical(it) } ?: ""

                    val entryLine = listOf(
                        escapeCsv(r.id),
                        weekInfo.isoYear.toString(),
                        weekInfo.weekOfYear.toString(),
                        r.openedAt.toString(),
                        r.closedAt?.toString() ?: "",
                        r.settledAt?.toString() ?: "",
                        r.status,
                        escapeCsv(buyerFeeStr),
                        escapeCsv(transportFeeStr),
                        escapeCsv(r.transporterUserId ?: ""),
                        escapeCsv(e.id),
                        escapeCsv(e.userId),
                        escapeCsv(e.userNameSnapshot),
                        escapeCsv(e.veggieProductId),
                        escapeCsv(e.veggieNameSnapshot),
                        escapeCsv(e.unitNameSnapshot),
                        e.allowDecimalsSnapshot.toString(),
                        escapeCsv(orderedStr),
                        escapeCsv(actualStr),
                        escapeCsv(marketUnitStr),
                        escapeCsv(totalSpentStr),
                        escapeCsv(effectiveUnitStr),
                        escapeCsv(finalItemTotalStr),
                        escapeCsv(e.deliveryUnitNameSnapshot ?: ""),
                        e.deliveryAllowDecimalsSnapshot?.toString() ?: ""
                    ).joinToString(CSV_DELIMITER)
                    veggieOrderLines.add(entryLine)
                }
            }
        }
        writeCsvFile(veggieOrdersCsv, veggieOrderLines)

        if (isOverwriteLatest) {
            try {
                replaceLatestCsvFolder(exportFolder, finalFolder)
            } finally {
                if (exportFolder.exists()) {
                    exportFolder.deleteRecursively()
                }
            }
        }
        finalFolder
    }

    private suspend fun replaceLatestCsvFolder(exportFolder: File, finalFolder: File) {
        val maxAttempts = 3
        var lastError: Exception? = null
        for (attempt in 1..maxAttempts) {
            try {
                if (finalFolder.exists()) {
                    finalFolder.deleteRecursively()
                }
                if (!finalFolder.exists() && exportFolder.renameTo(finalFolder)) {
                    return
                }
                if (!finalFolder.exists()) {
                    finalFolder.mkdirs()
                }
                val exportedFiles = exportFolder.listFiles()?.filter { it.isFile }.orEmpty()
                for (srcFile in exportedFiles) {
                    val destFile = File(finalFolder, srcFile.name)
                    java.nio.file.Files.copy(
                        srcFile.toPath(),
                        destFile.toPath(),
                        java.nio.file.StandardCopyOption.REPLACE_EXISTING
                    )
                }
                return
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                lastError = e
                if (attempt < maxAttempts) {
                    kotlinx.coroutines.delay(150L)
                }
            }
        }
        throw lastError ?: IllegalStateException("Failed to replace CSV export directory: ${finalFolder.absolutePath}")
    }

    private fun getTableColumns(connection: androidx.sqlite.SQLiteConnection, tableName: String): Set<String> {
        val cols = mutableSetOf<String>()
        val stmt = connection.prepare("PRAGMA table_info($tableName)")
        try {
            while (stmt.step()) {
                cols.add(stmt.getText(1).lowercase())
            }
        } finally {
            stmt.close()
        }
        return cols
    }

    suspend fun restoreDbFromBackup(
        backupFile: File,
        preserveExistingRoutines: Boolean = false,
        preserveCurrentAdminPassword: Boolean = true
    ) = withContext(Dispatchers.IO) {
        require(backupFile.exists() && backupFile.isFile) { "Backup file does not exist: ${backupFile.absolutePath}" }

        val converters = Converters()
        val backupUsers = mutableListOf<UserEntity>()
        val backupProducts = mutableListOf<ProductEntity>()
        val backupTransactions = mutableListOf<TransactionEntity>()
        var backupSettings: SettingsEntity? = null
        val backupRoutines = mutableListOf<BackupEntity>()
        val backupBillingLists = mutableListOf<BillingListEntity>()
        val backupBillingListUsers = mutableListOf<BillingListUserEntity>()
        val backupNotes = mutableListOf<AdminNoteEntity>()
        val backupStockAdjustments = mutableListOf<ProductStockAdjustmentEntity>()
        val backupShoppingListItems = mutableListOf<ShoppingListItemEntity>()
        val backupDiningHallCategories = mutableListOf<DiningHallCategoryEntity>()
        val backupDiningHallMasterItems = mutableListOf<DiningHallMasterItemEntity>()
        val backupVeggieUnitTypes = mutableListOf<VeggieUnitTypeEntity>()
        val backupVeggieProducts = mutableListOf<VeggieProductEntity>()
        val backupVeggieRounds = mutableListOf<VeggieOrderRoundEntity>()
        val backupVeggieSettlements = mutableListOf<VeggieRoundProductSettlementEntity>()
        val backupVeggieEntries = mutableListOf<VeggieOrderEntryEntity>()
        val backupVeggieFavorites = mutableListOf<VeggieUserFavoriteEntity>()
        val tableNames = mutableSetOf<String>()

        // 1. Copy backupFile to a temp file before opening so read-only media/shares don't fail or get sidecar files
        val tempBackupCopy = File.createTempFile("lojinha_restore_", ".db")
        backupFile.copyTo(tempBackupCopy, overwrite = true)
        val connection = BundledSQLiteDriver().open(tempBackupCopy.absolutePath)
        try {
            // Quick integrity check before processing
            val integrityStmt = connection.prepare("PRAGMA quick_check")
            try {
                if (integrityStmt.step()) {
                    val result = integrityStmt.getText(0)
                    if (result.lowercase() != "ok") {
                        throw IllegalStateException("Backup file failed integrity check: $result")
                    }
                }
            } finally {
                integrityStmt.close()
            }

            val stmtTables = connection.prepare("SELECT name FROM sqlite_master WHERE type='table'")
            try {
                while (stmtTables.step()) {
                    tableNames.add(stmtTables.getText(0).lowercase())
                }
            } finally {
                stmtTables.close()
            }

            // Guard: Ensure target file is a genuine Lojinha backup before proceeding
            val requiredTables = setOf("users", "products", "transactions", "settings")
            require(tableNames.any { it in requiredTables }) {
                "The selected database file does not contain Lojinha tables and cannot be restored."
            }

            // Read users
            if (tableNames.contains("users")) {
                val userColumns = getTableColumns(connection, "users")

                val hasIsDeleted = userColumns.contains("isdeleted")
                val hasAvatarType = userColumns.contains("avatartype")
                val hasAvatarEmoji = userColumns.contains("avataremoji")
                val hasAvatarColor = userColumns.contains("avatarcolor")
                val hasRequirePinOnKiosk = userColumns.contains("requirepinonkiosk")
                val hasBarcodeBypassPin = userColumns.contains("barcodebypasspin")
                val hasSeparateBuyerPdfPacking = userColumns.contains("separatebuyerpdfpacking")
                val hasNickname = userColumns.contains("nickname")

                val userQuery = buildString {
                    append("SELECT id, name, balance, language, secondaryCurrency, pin, userBarcode, userBarcodeNumber, isActive")
                    if (hasIsDeleted) append(", isDeleted") else append(", 0")
                    if (hasAvatarType) append(", avatarType") else append(", 'INITIALS'")
                    if (hasAvatarEmoji) append(", avatarEmoji") else append(", '😀'")
                    if (hasAvatarColor) append(", avatarColor") else append(", '#1E293B'")
                    if (hasRequirePinOnKiosk) append(", requirePinOnKiosk") else append(", 1")
                    if (hasNickname) append(", nickname") else append(", NULL")
                    if (hasBarcodeBypassPin) append(", barcodeBypassPin") else append(", 0")
                    if (hasSeparateBuyerPdfPacking) append(", separateBuyerPdfPacking") else append(", 0")
                    append(" FROM users")
                }

                val stmt = connection.prepare(userQuery)
                try {
                    while (stmt.step()) {
                        val u = UserEntity(
                            id = stmt.getText(0),
                            name = stmt.getText(1),
                            balance = stmt.getLong(2),
                            language = stmt.getText(3),
                            secondaryCurrency = stmt.getText(4),
                            pin = if (stmt.isNull(5)) null else {
                                val raw = stmt.getText(5)
                                if (raw.isBlank()) null else if (de.joelneumann.lojinha.security.PasswordHasher.isHash(raw)) raw else de.joelneumann.lojinha.security.PasswordHasher.hash(raw.trim())
                            },
                            userBarcode = if (stmt.isNull(6)) null else stmt.getText(6),
                            userBarcodeNumber = if (stmt.isNull(7)) null else stmt.getText(7),
                            isActive = stmt.getLong(8) != 0L,
                            isDeleted = stmt.getLong(9) != 0L,
                            avatarType = if (stmt.isNull(10)) "INITIALS" else stmt.getText(10),
                            avatarEmoji = if (stmt.isNull(11)) "😀" else stmt.getText(11),
                            avatarColor = if (stmt.isNull(12)) "#1E293B" else stmt.getText(12),
                            requirePinOnKiosk = if (stmt.isNull(13)) true else stmt.getLong(13) != 0L,
                            nickname = if (stmt.isNull(14)) null else stmt.getText(14).trim().ifBlank { null },
                            barcodeBypassPin = if (stmt.isNull(15)) false else stmt.getLong(15) != 0L,
                            separateBuyerPdfPacking = if (stmt.isNull(16)) false else stmt.getLong(16) != 0L
                        )
                        backupUsers.add(u)
                    }
                } finally {
                    stmt.close()
                }
            }

            // Read products
            if (tableNames.contains("products")) {
                val productCols = getTableColumns(connection, "products")

                val hasMarkup = productCols.contains("custommarkuppercent")
                val query = buildString {
                    append("SELECT id, name, barcodes, basePrice, unitType, stockQuantity, ")
                    append(if (hasMarkup) "customMarkupPercent" else "NULL")
                    append(", isActive FROM products")
                }

                val stmt = connection.prepare(query)
                try {
                    while (stmt.step()) {
                        val barcodesStr = if (stmt.isNull(2)) "" else stmt.getText(2)
                        val customMarkup = if (hasMarkup && !stmt.isNull(6)) stmt.getDouble(6) else null

                        val p = ProductEntity(
                            id = stmt.getText(0),
                            name = stmt.getText(1),
                            barcodes = converters.toBarcodeList(barcodesStr),
                            basePrice = stmt.getLong(3),
                            unitType = stmt.getText(4),
                            stockQuantity = stmt.getLong(5),
                            customMarkupPercent = customMarkup,
                            isActive = stmt.getLong(7) != 0L
                        )
                        backupProducts.add(p)
                    }
                } finally {
                    stmt.close()
                }
            }

            // Read transactions
            if (tableNames.contains("transactions")) {
                val txColumns = getTableColumns(connection, "transactions")

                val hasSnapshots = txColumns.contains("userbalancebefore") && txColumns.contains("userbalanceafter")
                val query = if (hasSnapshots) {
                    "SELECT id, userId, userNameSnapshot, timestamp, type, referenceTransactionId, note, totalAmount, items, userBalanceBefore, userBalanceAfter FROM transactions"
                } else {
                    "SELECT id, userId, userNameSnapshot, timestamp, type, referenceTransactionId, note, totalAmount, items FROM transactions"
                }

                val stmt = connection.prepare(query)
                try {
                    while (stmt.step()) {
                        val itemsStr = if (stmt.isNull(8)) "" else stmt.getText(8)
                        val balBefore = if (hasSnapshots && !stmt.isNull(9)) stmt.getLong(9) else null
                        val balAfter = if (hasSnapshots && !stmt.isNull(10)) stmt.getLong(10) else null

                        val t = TransactionEntity(
                            id = stmt.getText(0),
                            userId = stmt.getText(1),
                            userNameSnapshot = stmt.getText(2),
                            timestamp = stmt.getLong(3),
                            type = stmt.getText(4),
                            referenceTransactionId = if (stmt.isNull(5)) null else stmt.getText(5),
                            note = if (stmt.isNull(6)) null else stmt.getText(6),
                            totalAmount = stmt.getLong(7),
                            items = converters.toTransactionItemList(itemsStr),
                            userBalanceBefore = balBefore,
                            userBalanceAfter = balAfter
                        )
                        backupTransactions.add(t)
                    }
                } finally {
                    stmt.close()
                }
            }

            // Read settings
            if (tableNames.contains("settings")) {
                val settingsColumns = getTableColumns(connection, "settings")

                val settingsQuery = buildString {
                    append("SELECT id, adminPasswordHash, globalMarkupPercent, usdExchangeRate, eurExchangeRate, inactivityTimeoutMinutes")
                    append(if (settingsColumns.contains("backuplocationpath")) ", backupLocationPath" else ", ''")
                    append(if (settingsColumns.contains("autobackupenabled")) ", autoBackupEnabled" else ", 0")
                    append(if (settingsColumns.contains("autobackupformat")) ", autoBackupFormat" else ", 'DB'")
                    append(if (settingsColumns.contains("autobackupscheduletype")) ", autoBackupScheduleType" else ", 'DAILY'")
                    append(if (settingsColumns.contains("autobackuptime")) ", autoBackupTime" else ", '02:00'")
                    append(if (settingsColumns.contains("autobackupintervalhours")) ", autoBackupIntervalHours" else ", 24")
                    append(if (settingsColumns.contains("lastbackuptimestamp")) ", lastBackupTimestamp" else ", NULL")
                    append(if (settingsColumns.contains("onedriveclientid")) ", oneDriveClientId" else ", '202e1c94-b152-4751-b0e6-a2a4b8eb4901'")
                    append(if (settingsColumns.contains("onedriverefreshtoken")) ", oneDriveRefreshToken" else ", NULL")
                    append(if (settingsColumns.contains("onedriveaccountemail")) ", oneDriveAccountEmail" else ", NULL")
                    append(if (settingsColumns.contains("onedriveaccountname")) ", oneDriveAccountName" else ", NULL")
                    append(if (settingsColumns.contains("onedrivedefaultfolder")) ", oneDriveDefaultFolder" else ", '/LojinhaBackups'")
                    append(if (settingsColumns.contains("onedrivetenant")) ", oneDriveTenant" else ", 'common'")
                    append(if (settingsColumns.contains("supportemail")) ", supportEmail" else ", NULL")
                    append(if (settingsColumns.contains("autoupdateexchangerates")) ", autoUpdateExchangeRates" else ", 1")
                    append(if (settingsColumns.contains("lastexchangerateupdatetimestamp")) ", lastExchangeRateUpdateTimestamp" else ", NULL")
                    append(if (settingsColumns.contains("yellowbalancewarningthresholdcents")) ", yellowBalanceWarningThresholdCents" else ", 30000")
                    append(if (settingsColumns.contains("redbalancewarningthresholdcents")) ", redBalanceWarningThresholdCents" else ", 0")
                    append(if (settingsColumns.contains("veggieautoopenenabled")) ", veggieAutoOpenEnabled" else ", 0")
                    append(if (settingsColumns.contains("veggieautoopendayofweek")) ", veggieAutoOpenDayOfWeek" else ", 1")
                    append(if (settingsColumns.contains("veggieautoopentime")) ", veggieAutoOpenTime" else ", '08:00'")
                    append(if (settingsColumns.contains("defaultveggiebuyerfeecents")) ", defaultVeggieBuyerFeeCents" else ", 0")
                    append(if (settingsColumns.contains("defaultveggietransportfeecents")) ", defaultVeggieTransportFeeCents" else ", 0")
                    append(if (settingsColumns.contains("buyerpasswordhash")) ", buyerPasswordHash" else ", ''")
                    append(if (settingsColumns.contains("buyerloginname")) ", buyerLoginName" else ", 'Buyer'")
                    append(if (settingsColumns.contains("dininghallpasswordhash")) ", diningHallPasswordHash" else ", ''")
                    append(if (settingsColumns.contains("dininghallloginname")) ", diningHallLoginName" else ", 'DiningHall'")
                    append(" FROM settings LIMIT 1")
                }

                val stmt = connection.prepare(settingsQuery)
                try {
                    if (stmt.step()) {
                        backupSettings = SettingsEntity(
                            id = stmt.getLong(0).toInt(),
                            adminPasswordHash = {
                                val raw = stmt.getText(1)
                                if (de.joelneumann.lojinha.security.PasswordHasher.isHash(raw)) raw else de.joelneumann.lojinha.security.PasswordHasher.hash(raw)
                            }(),
                            globalMarkupPercent = stmt.getDouble(2),
                            usdExchangeRate = stmt.getDouble(3),
                            eurExchangeRate = stmt.getDouble(4),
                            inactivityTimeoutMinutes = stmt.getLong(5).toInt(),
                            backupLocationPath = if (stmt.isNull(6)) "" else stmt.getText(6),
                            autoBackupEnabled = stmt.getLong(7) != 0L,
                            autoBackupFormat = if (stmt.isNull(8)) "DB" else stmt.getText(8),
                            autoBackupScheduleType = if (stmt.isNull(9)) "DAILY" else stmt.getText(9),
                            autoBackupTime = if (stmt.isNull(10)) "02:00" else stmt.getText(10),
                            autoBackupIntervalHours = stmt.getLong(11).toInt(),
                            lastBackupTimestamp = if (stmt.isNull(12)) null else stmt.getLong(12),
                            oneDriveClientId = if (stmt.isNull(13)) "202e1c94-b152-4751-b0e6-a2a4b8eb4901" else stmt.getText(13),
                            oneDriveRefreshToken = if (stmt.isNull(14)) null else stmt.getText(14),
                            oneDriveAccountEmail = if (stmt.isNull(15)) null else stmt.getText(15),
                            oneDriveAccountName = if (stmt.isNull(16)) null else stmt.getText(16),
                            oneDriveDefaultFolder = if (stmt.isNull(17)) "/LojinhaBackups" else stmt.getText(17),
                            oneDriveTenant = if (stmt.isNull(18)) "common" else stmt.getText(18),
                            supportEmail = if (stmt.isNull(19)) null else stmt.getText(19),
                            autoUpdateExchangeRates = if (stmt.isNull(20)) true else stmt.getLong(20) != 0L,
                            lastExchangeRateUpdateTimestamp = if (stmt.isNull(21)) null else stmt.getLong(21),
                            yellowBalanceWarningThresholdCents = if (stmt.isNull(22)) 300_00L else stmt.getLong(22),
                            redBalanceWarningThresholdCents = if (stmt.isNull(23)) 0L else stmt.getLong(23),
                            veggieAutoOpenEnabled = if (stmt.isNull(24)) false else stmt.getLong(24) != 0L,
                            veggieAutoOpenDayOfWeek = if (stmt.isNull(25)) 1 else stmt.getLong(25).toInt(),
                            veggieAutoOpenTime = if (stmt.isNull(26)) "08:00" else stmt.getText(26),
                            defaultVeggieBuyerFeeCents = if (stmt.isNull(27)) 0L else stmt.getLong(27),
                            defaultVeggieTransportFeeCents = if (stmt.isNull(28)) 0L else stmt.getLong(28),
                            buyerPasswordHash = if (stmt.isNull(29)) "" else stmt.getText(29),
                            buyerLoginName = if (stmt.isNull(30)) SystemSettings.DEFAULT_BUYER_LOGIN_NAME else stmt.getText(30).trim().ifBlank { SystemSettings.DEFAULT_BUYER_LOGIN_NAME },
                            diningHallPasswordHash = if (stmt.isNull(31)) "" else stmt.getText(31),
                            diningHallLoginName = if (stmt.isNull(32)) SystemSettings.DEFAULT_DINING_HALL_LOGIN_NAME else stmt.getText(32).trim().ifBlank { SystemSettings.DEFAULT_DINING_HALL_LOGIN_NAME }
                        )
                    }
                } finally {
                    stmt.close()
                }
            }

            // Read backup_routines
            if (tableNames.contains("backup_routines")) {
                val routineColumns = getTableColumns(connection, "backup_routines")

                val hasWriteMode = routineColumns.contains("writemode")
                val routineQuery = buildString {
                    append("SELECT id, name, isEnabled, type, fileType, scheduleConfig, backupLocationPath, lastBackupTimestamp")
                    if (hasWriteMode) append(", writeMode") else append(", 'CREATE_NEW_FILE'")
                    append(" FROM backup_routines")
                }

                val stmt = connection.prepare(routineQuery)
                try {
                    while (stmt.step()) {
                        val cfgStr = if (stmt.isNull(5)) "" else stmt.getText(5)
                        val lastTs = if (stmt.isNull(7)) null else stmt.getLong(7)
                        val writeModeStr = if (stmt.isNull(8)) "CREATE_NEW_FILE" else stmt.getText(8)
                        val b = BackupEntity(
                            id = stmt.getText(0),
                            name = stmt.getText(1),
                            isEnabled = stmt.getLong(2) != 0L,
                            type = stmt.getText(3),
                            fileType = stmt.getText(4),
                            writeMode = writeModeStr,
                            scheduleConfig = converters.toBackupScheduleConfig(cfgStr),
                            backupLocationPath = stmt.getText(6),
                            lastBackupTimestamp = lastTs
                        )
                        backupRoutines.add(b)
                    }
                } finally {
                    stmt.close()
                }
            }

            // Read billing_lists
            if (tableNames.contains("billing_lists")) {
                val listCols = getTableColumns(connection, "billing_lists")

                val hasComment = listCols.contains("comment")
                val hasIsDeleted = listCols.contains("isdeleted")
                val hasLastExecution = listCols.contains("lastexecutiontime")
                val listQuery = buildString {
                    append("SELECT id, name, type, basePrice")
                    if (hasComment) append(", comment") else append(", NULL")
                    if (hasIsDeleted) append(", isDeleted") else append(", 0")
                    if (hasLastExecution) append(", lastExecutionTime") else append(", NULL")
                    append(" FROM billing_lists")
                }

                val stmt = connection.prepare(listQuery)
                try {
                    while (stmt.step()) {
                        val basePrice = if (stmt.isNull(3)) null else stmt.getLong(3)
                        val comment = if (stmt.isNull(4)) null else stmt.getText(4)
                        val isDel = stmt.getLong(5) != 0L
                        val lastExecution = if (stmt.isNull(6)) null else stmt.getLong(6)
                        val bl = BillingListEntity(
                            id = stmt.getText(0),
                            name = stmt.getText(1),
                            type = stmt.getText(2),
                            basePrice = basePrice,
                            comment = comment,
                            isDeleted = isDel,
                            lastExecutionTime = lastExecution
                        )
                        backupBillingLists.add(bl)
                    }
                } finally {
                    stmt.close()
                }
            }

            // Read billing_list_users
            if (tableNames.contains("billing_list_users")) {
                val stmt = connection.prepare("SELECT id, listId, userId, quantity FROM billing_list_users")
                try {
                    while (stmt.step()) {
                        val blu = BillingListUserEntity(
                            id = stmt.getText(0),
                            listId = stmt.getText(1),
                            userId = stmt.getText(2),
                            quantity = stmt.getLong(3).toInt()
                        )
                        backupBillingListUsers.add(blu)
                    }
                } finally {
                    stmt.close()
                }
            }
            // Read admin_notes
            if (tableNames.contains("admin_notes")) {
                val stmt = connection.prepare("SELECT id, message, userId, userNameSnapshot, timestamp FROM admin_notes")
                try {
                    while (stmt.step()) {
                        val note = AdminNoteEntity(
                            id = stmt.getText(0),
                            message = stmt.getText(1),
                            userId = stmt.getText(2),
                            userNameSnapshot = stmt.getText(3),
                            timestamp = stmt.getLong(4)
                        )
                        backupNotes.add(note)
                    }
                } finally {
                    stmt.close()
                }
            }

            // Read product_stock_adjustments
            if (tableNames.contains("product_stock_adjustments")) {
                val stmt = connection.prepare("SELECT id, productId, timestamp, deltaQuantity, resultingQuantity, note FROM product_stock_adjustments")
                try {
                    while (stmt.step()) {
                        val adj = de.joelneumann.lojinha.data.entity.ProductStockAdjustmentEntity(
                            id = stmt.getText(0),
                            productId = stmt.getText(1),
                            timestamp = stmt.getLong(2),
                            deltaQuantity = stmt.getLong(3),
                            resultingQuantity = if (stmt.isNull(4)) null else stmt.getLong(4),
                            note = if (stmt.isNull(5)) null else stmt.getText(5)
                        )
                        backupStockAdjustments.add(adj)
                    }
                } finally {
                    stmt.close()
                }
            }

            // Read shopping_list_items
            if (tableNames.contains("shopping_list_items")) {
                val slColumns = getTableColumns(connection, "shopping_list_items")
                val hasSource = slColumns.contains("source")
                val hasCategory = slColumns.contains("category")
                val slQuery = buildString {
                    append("SELECT id, productId, name, quantity, sortOrder, createdAt, lastExportedName, lastExportedQuantity, isConfirmedForCurrentExport")
                    append(if (hasSource) ", source" else ", 'LOJINHA'")
                    append(if (hasCategory) ", category" else ", NULL")
                    append(" FROM shopping_list_items")
                }
                val stmt = connection.prepare(slQuery)
                try {
                    while (stmt.step()) {
                        backupShoppingListItems.add(
                            ShoppingListItemEntity(
                                id = stmt.getText(0),
                                productId = if (stmt.isNull(1)) null else stmt.getText(1),
                                name = stmt.getText(2),
                                quantity = stmt.getText(3),
                                source = if (stmt.isNull(9)) "LOJINHA" else stmt.getText(9),
                                category = if (stmt.isNull(10)) null else stmt.getText(10),
                                sortOrder = stmt.getLong(4).toInt(),
                                createdAt = stmt.getLong(5),
                                lastExportedName = if (stmt.isNull(6)) null else stmt.getText(6),
                                lastExportedQuantity = if (stmt.isNull(7)) null else stmt.getText(7),
                                isConfirmedForCurrentExport = stmt.getLong(8) != 0L
                            )
                        )
                    }
                } finally {
                    stmt.close()
                }
            }

            // Read dining_hall_categories
            if (tableNames.contains("dining_hall_categories")) {
                val stmt = connection.prepare("SELECT id, name, sortOrder, createdAt FROM dining_hall_categories")
                try {
                    while (stmt.step()) {
                        backupDiningHallCategories.add(
                            DiningHallCategoryEntity(
                                id = stmt.getText(0),
                                name = stmt.getText(1),
                                sortOrder = stmt.getLong(2).toInt(),
                                createdAt = stmt.getLong(3)
                            )
                        )
                    }
                } finally {
                    stmt.close()
                }
            }

            // Read dining_hall_master_items
            if (tableNames.contains("dining_hall_master_items")) {
                val stmt = connection.prepare("SELECT id, name, category, sortOrder, createdAt FROM dining_hall_master_items")
                try {
                    while (stmt.step()) {
                        backupDiningHallMasterItems.add(
                            DiningHallMasterItemEntity(
                                id = stmt.getText(0),
                                name = stmt.getText(1),
                                category = if (stmt.isNull(2)) null else stmt.getText(2),
                                sortOrder = stmt.getLong(3).toInt(),
                                createdAt = stmt.getLong(4)
                            )
                        )
                    }
                } finally {
                    stmt.close()
                }
            }

            // Read veggie_unit_types
            if (tableNames.contains("veggie_unit_types")) {
                val stmt = connection.prepare("SELECT id, name, allowDecimals, isActive, updatedAt FROM veggie_unit_types")
                try {
                    while (stmt.step()) {
                        backupVeggieUnitTypes.add(
                            VeggieUnitTypeEntity(
                                id = stmt.getText(0),
                                name = stmt.getText(1),
                                allowDecimals = stmt.getLong(2) != 0L,
                                isActive = stmt.getLong(3) != 0L,
                                updatedAt = stmt.getLong(4)
                            )
                        )
                    }
                } finally {
                    stmt.close()
                }
            }

            // Read veggie_products
            if (tableNames.contains("veggie_products")) {
                val vpCols = getTableColumns(connection, "veggie_products")
                val hasDeliveryUnit = vpCols.contains("deliveryunittypeid")
                val hasExcludeFromBuyerPdf = vpCols.contains("excludefrombuyerpdf")
                val hasSeparateBuyerPdfPacking = vpCols.contains("separatebuyerpdfpacking")
                val stmt = connection.prepare(
                    "SELECT id, name, description, estimatedPriceCents, unitTypeId, " +
                        (if (hasDeliveryUnit) "deliveryUnitTypeId" else "NULL") +
                        ", imageFileName, " +
                        (if (hasExcludeFromBuyerPdf) "excludeFromBuyerPdf" else "0") +
                        ", " +
                        (if (hasSeparateBuyerPdfPacking) "separateBuyerPdfPacking" else "0") +
                        ", isActive, isDeleted, updatedAt FROM veggie_products"
                )
                try {
                    while (stmt.step()) {
                        backupVeggieProducts.add(
                            VeggieProductEntity(
                                id = stmt.getText(0),
                                name = stmt.getText(1),
                                description = if (stmt.isNull(2)) null else stmt.getText(2),
                                estimatedPriceCents = if (stmt.isNull(3)) null else stmt.getLong(3),
                                unitTypeId = stmt.getText(4),
                                deliveryUnitTypeId = if (stmt.isNull(5)) null else stmt.getText(5),
                                imageFileName = if (stmt.isNull(6)) null else stmt.getText(6),
                                excludeFromBuyerPdf = stmt.getLong(7) != 0L,
                                separateBuyerPdfPacking = stmt.getLong(8) != 0L,
                                isActive = stmt.getLong(9) != 0L,
                                isDeleted = stmt.getLong(10) != 0L,
                                updatedAt = stmt.getLong(11)
                            )
                        )
                    }
                } finally {
                    stmt.close()
                }
            }

            // Read veggie_order_rounds
            if (tableNames.contains("veggie_order_rounds")) {
                val roundCols = getTableColumns(connection, "veggie_order_rounds")
                val hasBuyerPdf = roundCols.contains("buyerpdfexportedat")
                val hasBuyerPortalPdf = roundCols.contains("buyerportalpdfexportedat")
                val hasWorkerPdf = roundCols.contains("workerpdfexportedat")
                val hasOrdersUpdatedAt = roundCols.contains("ordersupdatedat")
                val stmt = connection.prepare(
                    "SELECT id, openedAt, closedAt, settledAt, status, buyerOperationFeeCents, transportFeeCents, transporterUserId, " +
                        (if (hasBuyerPdf) "buyerPdfExportedAt" else "NULL") + ", " +
                        (if (hasWorkerPdf) "workerPdfExportedAt" else "NULL") +
                        ", updatedAt, " +
                        (if (hasBuyerPortalPdf) "buyerPortalPdfExportedAt" else "NULL") + ", " +
                        (if (hasOrdersUpdatedAt) "ordersUpdatedAt" else "0") +
                        " FROM veggie_order_rounds"
                )
                try {
                    while (stmt.step()) {
                        backupVeggieRounds.add(
                            VeggieOrderRoundEntity(
                                id = stmt.getText(0),
                                openedAt = stmt.getLong(1),
                                closedAt = if (stmt.isNull(2)) null else stmt.getLong(2),
                                settledAt = if (stmt.isNull(3)) null else stmt.getLong(3),
                                status = stmt.getText(4),
                                buyerOperationFeeCents = stmt.getLong(5),
                                transportFeeCents = stmt.getLong(6),
                                transporterUserId = if (stmt.isNull(7)) null else stmt.getText(7),
                                buyerPdfExportedAt = if (stmt.isNull(8)) null else stmt.getLong(8),
                                workerPdfExportedAt = if (stmt.isNull(9)) null else stmt.getLong(9),
                                updatedAt = stmt.getLong(10),
                                buyerPortalPdfExportedAt = if (stmt.isNull(11)) null else stmt.getLong(11),
                                ordersUpdatedAt = if (stmt.isNull(12)) 0L else stmt.getLong(12)
                            )
                        )
                    }
                } finally {
                    stmt.close()
                }
            }

            // Read veggie_round_product_settlements
            if (tableNames.contains("veggie_round_product_settlements")) {
                val stmt = connection.prepare(
                    "SELECT roundId, veggieProductId, marketUnitPriceCents, totalSpentCents, updatedAt FROM veggie_round_product_settlements"
                )
                try {
                    while (stmt.step()) {
                        backupVeggieSettlements.add(
                            VeggieRoundProductSettlementEntity(
                                roundId = stmt.getText(0),
                                veggieProductId = stmt.getText(1),
                                marketUnitPriceCents = if (stmt.isNull(2)) null else stmt.getLong(2),
                                totalSpentCents = if (stmt.isNull(3)) null else stmt.getLong(3),
                                updatedAt = stmt.getLong(4)
                            )
                        )
                    }
                } finally {
                    stmt.close()
                }
            }

            // Read veggie_order_entries
            if (tableNames.contains("veggie_order_entries")) {
                val entryCols = getTableColumns(connection, "veggie_order_entries")
                val hasDelivUnit = entryCols.contains("deliveryunitnamesnapshot")
                val hasDelivDec = entryCols.contains("deliveryallowdecimalssnapshot")
                val stmt = connection.prepare(
                    "SELECT id, roundId, userId, userNameSnapshot, veggieProductId, veggieNameSnapshot, unitNameSnapshot, allowDecimalsSnapshot, " +
                        (if (hasDelivUnit) "deliveryUnitNameSnapshot" else "NULL") + ", " +
                        (if (hasDelivDec) "deliveryAllowDecimalsSnapshot" else "NULL") +
                        ", orderedQuantityScaled, actualQuantityScaled, effectiveUnitPriceCents, finalItemTotalCents, updatedAt FROM veggie_order_entries"
                )
                try {
                    while (stmt.step()) {
                        backupVeggieEntries.add(
                            VeggieOrderEntryEntity(
                                id = stmt.getText(0),
                                roundId = stmt.getText(1),
                                userId = stmt.getText(2),
                                userNameSnapshot = stmt.getText(3),
                                veggieProductId = stmt.getText(4),
                                veggieNameSnapshot = stmt.getText(5),
                                unitNameSnapshot = stmt.getText(6),
                                allowDecimalsSnapshot = stmt.getLong(7) != 0L,
                                deliveryUnitNameSnapshot = if (stmt.isNull(8)) null else stmt.getText(8),
                                deliveryAllowDecimalsSnapshot = if (stmt.isNull(9)) null else stmt.getLong(9) != 0L,
                                orderedQuantityScaled = stmt.getLong(10),
                                actualQuantityScaled = if (stmt.isNull(11)) null else stmt.getLong(11),
                                effectiveUnitPriceCents = if (stmt.isNull(12)) null else stmt.getLong(12),
                                finalItemTotalCents = if (stmt.isNull(13)) null else stmt.getLong(13),
                                updatedAt = stmt.getLong(14)
                            )
                        )
                    }
                } finally {
                    stmt.close()
                }
            }

            // Read veggie_user_favorites
            if (tableNames.contains("veggie_user_favorites")) {
                val stmt = connection.prepare("SELECT userId, veggieProductId, createdAt FROM veggie_user_favorites")
                try {
                    while (stmt.step()) {
                        backupVeggieFavorites.add(
                            VeggieUserFavoriteEntity(
                                userId = stmt.getText(0),
                                veggieProductId = stmt.getText(1),
                                createdAt = stmt.getLong(2)
                            )
                        )
                    }
                } finally {
                    stmt.close()
                }
            }
        } finally {
            connection.close()
            tempBackupCopy.delete()
            File("${tempBackupCopy.absolutePath}-wal").delete()
            File("${tempBackupCopy.absolutePath}-shm").delete()
        }

        // 2. Create pre-restore safety snapshot before touching active database
        val safetyFile = File(dbFile.parentFile ?: File(System.getProperty("user.home"), ".lojinha"), "lojinha_room_pre_restore_safety.db")
        if (dbFile.exists()) {
            performDbSnapshot(safetyFile)
        }

        // 3. Atomically clear and restore active database inside an immediate transaction
        val hasBackupRoutinesInBackup = tableNames.contains("backup_routines")
        val currentSettings = db.settingsDao().getSettings()
        withContext(NonCancellable) {
            db.useWriterConnection { transactor ->
                transactor.immediateTransaction {
                    // Clear tables in reverse dependency order (children first)
                    db.veggieOrderDao().deleteAllFavorites()
                    db.veggieOrderDao().deleteAllEntries()
                    db.veggieOrderDao().deleteAllProductSettlements()
                    db.veggieOrderDao().deleteAllRounds()
                    db.veggieOrderDao().deleteAllVeggieProducts()
                    db.veggieOrderDao().deleteAllUnitTypes()
                    db.productStockAdjustmentDao().deleteAllAdjustments()
                    db.adminNoteDao().deleteAllNotes()
                    db.shoppingListItemDao().deleteAllItems()
                    db.diningHallMasterItemDao().deleteAllItems()
                    db.diningHallCategoryDao().deleteAllCategories()
                    db.billingListDao().deleteAllBillingListUsers()
                    db.billingListDao().deleteAllBillingLists()
                    db.userDao().deleteAllUsers()
                    db.productDao().deleteAllProducts()
                    db.transactionDao().deleteAllTransactions()
                    if (hasBackupRoutinesInBackup && !preserveExistingRoutines) {
                        db.backupDao().deleteAllBackups()
                    }

                    // Insert extracted backup records (parents first)
                    backupUsers.forEach { db.userDao().insertOrUpdateUser(it) }
                    backupProducts.forEach { db.productDao().insertOrUpdateProduct(it) }
                    backupTransactions.forEach { db.transactionDao().insertTransaction(it) }
                    backupBillingLists.forEach { db.billingListDao().insertOrUpdateBillingList(it) }
                    val validUserIds = backupUsers.map { it.id }.toSet()
                    val validListIds = backupBillingLists.map { it.id }.toSet()
                    backupBillingListUsers
                        .filter { it.userId in validUserIds && it.listId in validListIds }
                        .distinctBy { it.listId to it.userId }
                        .forEach { db.billingListDao().insertBillingListUser(it) }
                    backupNotes.forEach { db.adminNoteDao().insertNote(it) }
                    backupStockAdjustments.forEach { db.productStockAdjustmentDao().insertAdjustment(it) }
                    backupShoppingListItems.forEach { db.shoppingListItemDao().insertItem(it) }
                    backupDiningHallCategories.forEach { db.diningHallCategoryDao().insertCategory(it) }
                    backupDiningHallMasterItems.forEach { db.diningHallMasterItemDao().insertItem(it) }

                    val unitsToInsert = if (backupVeggieUnitTypes.isNotEmpty()) {
                        backupVeggieUnitTypes
                    } else {
                        DatabaseFactory.defaultVeggieUnitTypes()
                    }
                    db.veggieOrderDao().insertOrUpdateUnitTypes(unitsToInsert)
                    if (backupVeggieProducts.isNotEmpty()) {
                        db.veggieOrderDao().insertOrUpdateVeggieProducts(backupVeggieProducts)
                    }
                    if (backupVeggieRounds.isNotEmpty()) {
                        db.veggieOrderDao().insertOrUpdateRounds(backupVeggieRounds)
                    }
                    if (backupVeggieSettlements.isNotEmpty()) {
                        db.veggieOrderDao().insertOrUpdateProductSettlements(backupVeggieSettlements)
                    }
                    if (backupVeggieEntries.isNotEmpty()) {
                        db.veggieOrderDao().insertOrUpdateEntries(backupVeggieEntries)
                    }
                    if (backupVeggieFavorites.isNotEmpty()) {
                        db.veggieOrderDao().insertFavorites(backupVeggieFavorites)
                    }

                    if (hasBackupRoutinesInBackup && !preserveExistingRoutines) {
                        backupRoutines.forEach { db.backupDao().insertOrUpdateBackup(it) }
                    }
                    if (backupSettings != null) {
                        val finalPassword = if (preserveCurrentAdminPassword && currentSettings != null) {
                            currentSettings.adminPasswordHash
                        } else {
                            backupSettings.adminPasswordHash
                        }
                        val finalBuyerPassword = if (preserveCurrentAdminPassword && currentSettings != null) {
                            currentSettings.buyerPasswordHash
                        } else {
                            backupSettings.buyerPasswordHash
                        }
                        val finalBuyerLoginName = if (preserveCurrentAdminPassword && currentSettings != null) {
                            currentSettings.buyerLoginName.trim().ifBlank { SystemSettings.DEFAULT_BUYER_LOGIN_NAME }
                        } else {
                            backupSettings.buyerLoginName.trim().ifBlank { SystemSettings.DEFAULT_BUYER_LOGIN_NAME }
                        }
                        val finalDiningHallPassword = if (preserveCurrentAdminPassword && currentSettings != null) {
                            currentSettings.diningHallPasswordHash
                        } else {
                            backupSettings.diningHallPasswordHash
                        }
                        val finalDiningHallLoginName = if (preserveCurrentAdminPassword && currentSettings != null) {
                            currentSettings.diningHallLoginName.trim().ifBlank { SystemSettings.DEFAULT_DINING_HALL_LOGIN_NAME }
                        } else {
                            backupSettings.diningHallLoginName.trim().ifBlank { SystemSettings.DEFAULT_DINING_HALL_LOGIN_NAME }
                        }
                        val finalSettings = if (preserveExistingRoutines && currentSettings != null) {
                            backupSettings.copy(
                                adminPasswordHash = finalPassword,
                                buyerPasswordHash = finalBuyerPassword,
                                buyerLoginName = finalBuyerLoginName,
                                diningHallPasswordHash = finalDiningHallPassword,
                                diningHallLoginName = finalDiningHallLoginName,
                                backupLocationPath = currentSettings.backupLocationPath,
                                autoBackupEnabled = currentSettings.autoBackupEnabled,
                                autoBackupFormat = currentSettings.autoBackupFormat,
                                autoBackupScheduleType = currentSettings.autoBackupScheduleType,
                                autoBackupTime = currentSettings.autoBackupTime,
                                autoBackupIntervalHours = currentSettings.autoBackupIntervalHours,
                                oneDriveClientId = currentSettings.oneDriveClientId,
                                oneDriveRefreshToken = currentSettings.oneDriveRefreshToken,
                                oneDriveAccountEmail = currentSettings.oneDriveAccountEmail,
                                oneDriveAccountName = currentSettings.oneDriveAccountName,
                                oneDriveDefaultFolder = currentSettings.oneDriveDefaultFolder,
                                oneDriveTenant = currentSettings.oneDriveTenant
                            )
                        } else {
                            backupSettings.copy(
                                adminPasswordHash = finalPassword,
                                buyerPasswordHash = finalBuyerPassword,
                                buyerLoginName = finalBuyerLoginName,
                                diningHallPasswordHash = finalDiningHallPassword,
                                diningHallLoginName = finalDiningHallLoginName
                            )
                        }
                        db.settingsDao().insertOrUpdateSettings(finalSettings)
                    }
                }
            }
        }
    }

    suspend fun wipeAllData(
        preserveBackupRoutines: Boolean = true,
        preserveAdminPassword: Boolean = true
    ) = withContext(Dispatchers.IO) {
        val safetyFile = File(dbFile.parentFile ?: File(System.getProperty("user.home"), ".lojinha"), "lojinha_room_pre_wipe_safety.db")
        if (dbFile.exists()) {
            performDbSnapshot(safetyFile)
        }

        val existingSettings = db.settingsDao().getSettings()
        val finalPasswordHash = if (preserveAdminPassword && existingSettings != null) {
            existingSettings.adminPasswordHash
        } else {
            de.joelneumann.lojinha.security.PasswordHasher.hash("admin")
        }

        withContext(NonCancellable) {
            db.useWriterConnection { transactor ->
                transactor.immediateTransaction {
                    db.veggieOrderDao().deleteAllFavorites()
                    db.veggieOrderDao().deleteAllEntries()
                    db.veggieOrderDao().deleteAllProductSettlements()
                    db.veggieOrderDao().deleteAllRounds()
                    db.veggieOrderDao().deleteAllVeggieProducts()
                    db.veggieOrderDao().deleteAllUnitTypes()
                    db.veggieOrderDao().insertOrUpdateUnitTypes(DatabaseFactory.defaultVeggieUnitTypes())
                    db.adminNoteDao().deleteAllNotes()
                    db.shoppingListItemDao().deleteAllItems()
                    db.diningHallMasterItemDao().deleteAllItems()
                    db.diningHallCategoryDao().deleteAllCategories()
                    db.billingListDao().deleteAllBillingListUsers()
                    db.billingListDao().deleteAllBillingLists()
                    db.productStockAdjustmentDao().deleteAllAdjustments()
                    db.userDao().deleteAllUsers()
                    db.productDao().deleteAllProducts()
                    db.transactionDao().deleteAllTransactions()

                    if (!preserveBackupRoutines) {
                        db.backupDao().deleteAllBackups()
                    }

                    // Reset settings to initial defaults
                    val defaultSettings = SettingsEntity(
                        id = 1,
                        adminPasswordHash = finalPasswordHash,
                        buyerPasswordHash = if (preserveAdminPassword) existingSettings?.buyerPasswordHash ?: "" else "",
                        buyerLoginName = if (preserveAdminPassword) {
                            existingSettings?.buyerLoginName?.trim()?.ifBlank { SystemSettings.DEFAULT_BUYER_LOGIN_NAME }
                                ?: SystemSettings.DEFAULT_BUYER_LOGIN_NAME
                        } else {
                            SystemSettings.DEFAULT_BUYER_LOGIN_NAME
                        },
                        diningHallPasswordHash = if (preserveAdminPassword) existingSettings?.diningHallPasswordHash ?: "" else "",
                        diningHallLoginName = if (preserveAdminPassword) {
                            existingSettings?.diningHallLoginName?.trim()?.ifBlank { SystemSettings.DEFAULT_DINING_HALL_LOGIN_NAME }
                                ?: SystemSettings.DEFAULT_DINING_HALL_LOGIN_NAME
                        } else {
                            SystemSettings.DEFAULT_DINING_HALL_LOGIN_NAME
                        },
                        globalMarkupPercent = 0.0,
                        usdExchangeRate = 0.18,
                        eurExchangeRate = 0.16,
                        inactivityTimeoutMinutes = 3,
                        autoUpdateExchangeRates = true,
                        lastExchangeRateUpdateTimestamp = null,
                        yellowBalanceWarningThresholdCents = 300_00L,
                        redBalanceWarningThresholdCents = 0L,
                        backupLocationPath = if (preserveBackupRoutines) existingSettings?.backupLocationPath ?: "" else "",
                        autoBackupEnabled = if (preserveBackupRoutines) existingSettings?.autoBackupEnabled ?: false else false,
                        autoBackupFormat = if (preserveBackupRoutines) existingSettings?.autoBackupFormat ?: "DB" else "DB",
                        autoBackupScheduleType = if (preserveBackupRoutines) existingSettings?.autoBackupScheduleType ?: "DAILY" else "DAILY",
                        autoBackupTime = if (preserveBackupRoutines) existingSettings?.autoBackupTime ?: "02:00" else "02:00",
                        autoBackupIntervalHours = if (preserveBackupRoutines) existingSettings?.autoBackupIntervalHours ?: 24 else 24,
                        oneDriveClientId = existingSettings?.oneDriveClientId ?: "202e1c94-b152-4751-b0e6-a2a4b8eb4901",
                        oneDriveRefreshToken = if (preserveBackupRoutines) existingSettings?.oneDriveRefreshToken else null,
                        oneDriveAccountEmail = if (preserveBackupRoutines) existingSettings?.oneDriveAccountEmail else null,
                        oneDriveAccountName = if (preserveBackupRoutines) existingSettings?.oneDriveAccountName else null,
                        oneDriveDefaultFolder = if (preserveBackupRoutines) existingSettings?.oneDriveDefaultFolder ?: "/LojinhaBackups" else "/LojinhaBackups",
                        oneDriveTenant = existingSettings?.oneDriveTenant ?: "common",
                        supportEmail = existingSettings?.supportEmail
                    )
                    db.settingsDao().insertOrUpdateSettings(defaultSettings)
                }
            }
            if (veggieImageDir.exists() && veggieImageDir.isDirectory) {
                veggieImageDir.listFiles()?.forEach { file ->
                    if (file.isFile) {
                        file.delete()
                    }
                }
            }
        }
    }

    suspend fun importProductsFromCsv(
        csvFile: File,
        dryRun: Boolean = false,
        language: Language = de.joelneumann.lojinha.ui.i18n.LanguageManager.currentLanguage
    ): CsvImportResult = withContext(Dispatchers.IO) {
        val strings = I18n.get(language)
        require(csvFile.exists() && csvFile.isFile) { "Product CSV file does not exist: ${csvFile.absolutePath}" }
        val records = parseCsvRecords(csvFile.readText())
        if (records.isEmpty()) {
            return@withContext CsvImportResult(0, 0, 0, 0, errors = listOf(strings.csvEmptyError))
        }

        val header = records[0].map { it.trim() }
        fun findHeaderIndex(vararg candidates: String): Int =
            header.indexOfFirst { col -> candidates.any { it.equals(col, ignoreCase = true) } }

        val idIdx = findHeaderIndex("id", "productId")
        val nameIdx = findHeaderIndex("name", "productName", "title")
        val barcodesIdx = findHeaderIndex("barcodes", "barcode")
        val priceIdx = findHeaderIndex("basePrice", "price", "base_price")
        val unitIdx = findHeaderIndex("unitType", "unit", "unit_type")
        val stockIdx = findHeaderIndex("stockQuantity", "stock", "quantity", "stock_quantity")
        val markupIdx = findHeaderIndex("customMarkupPercent", "markup", "custom_markup_percent")
        val activeIdx = findHeaderIndex("isActive", "active", "is_active")

        if (nameIdx == -1 || priceIdx == -1) {
            return@withContext CsvImportResult(0, 0, 0, 0, errors = listOf(strings.csvMissingHeadersError))
        }

        val existingProducts = db.productDao().getAllProducts().associateBy { it.id }
        val allExistingBarcodesMap = mutableMapOf<String, String>() // barcode string -> product ID
        existingProducts.values.forEach { ep ->
            ep.barcodes.forEach { b ->
                allExistingBarcodesMap[b.code] = ep.id
            }
        }

        var addedCount = 0
        var updatedCount = 0
        var strippedBarcodesCount = 0
        val warnings = mutableListOf<String>()
        val errors = mutableListOf<String>()
        val productsToInsert = mutableListOf<ProductEntity>()

        for (i in 1 until records.size) {
            val cols = records[i]
            if (cols.size <= maxOf(nameIdx, priceIdx)) {
                warnings.add("Row ${i + 1}: Skipped due to missing columns.")
                continue
            }

            val rawId = if (idIdx != -1 && idIdx < cols.size) cols[idIdx].trim() else ""
            val name = cols[nameIdx].trim()
            if (name.isBlank()) {
                warnings.add("Row ${i + 1}: Skipped product because name is blank.")
                continue
            }
            val priceStr = cols[priceIdx].trim()
            val parsedPrice = parseCurrencyToCents(priceStr)
            if (parsedPrice == null) {
                warnings.add("Row ${i + 1} ('$name'): Invalid price '$priceStr'. Row skipped.")
                continue
            }
            val price = if (parsedPrice < 0) {
                warnings.add("Row ${i + 1} ('$name'): Negative price '$priceStr' was adjusted to 0,00.")
                0L
            } else {
                parsedPrice
            }

            val productId = if (rawId.isNotEmpty()) rawId else "p-imp-${getTimestampString()}-$i"
            val existing = existingProducts[productId]
            val isExisting = existing != null

            val unitTypeStr = if (unitIdx != -1 && unitIdx < cols.size) cols[unitIdx].trim() else ""
            val matchedUnit = if (unitTypeStr.isNotEmpty()) {
                UnitType.entries.firstOrNull { it.name.equals(unitTypeStr, ignoreCase = true) }
                    ?: when (unitTypeStr.lowercase()) {
                        "kg", "g", "gram", "kilo", "weight" -> UnitType.WEIGHT
                        "un", "pc", "stk", "piece" -> UnitType.PIECE
                        else -> null
                    }
            } else {
                null
            }
            val unitType = matchedUnit ?: existing?.unitType?.let { runCatching { UnitType.valueOf(it) }.getOrNull() } ?: run {
                if (unitTypeStr.isNotEmpty()) {
                    warnings.add("Row ${i + 1} ('$name'): Unrecognized unit type '$unitTypeStr' defaulted to PIECE.")
                }
                UnitType.PIECE
            }

            val stockStr = if (stockIdx != -1 && stockIdx < cols.size) cols[stockIdx].trim() else ""
            val stock = if (stockStr.isNotEmpty()) {
                val parsedStock = stockStr.toLongOrNull()
                if (parsedStock != null && parsedStock < 0) {
                    warnings.add("Row ${i + 1} ('$name'): Negative stock '$stockStr' was adjusted to 0.")
                    0L
                } else {
                    parsedStock ?: existing?.stockQuantity ?: 0L
                }
            } else {
                existing?.stockQuantity ?: 0L
            }

            val markupStr = if (markupIdx != -1 && markupIdx < cols.size) cols[markupIdx].trim() else ""
            val parsedMarkup = if (markupStr.isNotEmpty()) Formatting.parsePercentageInput(markupStr) else null
            val markup = if (parsedMarkup != null && parsedMarkup in 0.0..1000.0) {
                parsedMarkup
            } else if (markupStr.isNotEmpty()) {
                warnings.add("Row ${i + 1} ('$name'): Invalid custom markup '$markupStr' ignored.")
                existing?.customMarkupPercent
            } else {
                existing?.customMarkupPercent
            }

            val activeStr = if (activeIdx != -1 && activeIdx < cols.size) cols[activeIdx].trim() else ""
            val isActive = if (activeStr.isNotEmpty()) {
                parseBooleanFlexible(activeStr) ?: existing?.isActive ?: true
            } else {
                existing?.isActive ?: true
            }

            // Parse Barcodes
            val rawBarcodesStr = if (barcodesIdx != -1 && barcodesIdx < cols.size) cols[barcodesIdx].trim() else ""
            val parsedBarcodes = mutableListOf<Barcode>()
            if (isExisting && barcodesIdx != -1) {
                // Evict previously assigned barcodes of this product so reassignment within this CSV works
                allExistingBarcodesMap.entries.removeAll { it.value == productId }
            }

            if (rawBarcodesStr.isNotEmpty()) {
                val parts = rawBarcodesStr.split("|")
                parts.forEach { part ->
                    val pair = part.split(":", limit = 2)
                    val code = pair[0].trim()
                    val label = if (pair.size > 1 && pair[1].trim().isNotEmpty()) pair[1].trim() else null

                    if (code.isNotEmpty()) {
                        val assignedProductId = allExistingBarcodesMap[code]
                        if (assignedProductId != null && assignedProductId != productId) {
                            strippedBarcodesCount++
                            warnings.add("Row ${i + 1} ('$name'): Barcode '$code' stripped because it is already assigned to product '$assignedProductId'.")
                        } else {
                            if (parsedBarcodes.none { it.code == code }) {
                                parsedBarcodes.add(Barcode(code, label))
                                allExistingBarcodesMap[code] = productId
                            }
                        }
                    }
                }
            } else if (isExisting && barcodesIdx == -1) {
                // If barcodes column was omitted from CSV, preserve existing barcodes
                parsedBarcodes.addAll(existing!!.barcodes)
            }

            val productEntity = ProductEntity(
                id = productId,
                name = name,
                barcodes = parsedBarcodes,
                basePrice = price,
                unitType = unitType.name,
                stockQuantity = stock,
                customMarkupPercent = markup,
                isActive = isActive
            )

            productsToInsert.add(productEntity)
            if (isExisting) updatedCount++ else addedCount++
        }

        if (!dryRun && productsToInsert.isNotEmpty()) {
            val safetyFile = File(dbFile.parentFile ?: File(System.getProperty("user.home"), ".lojinha"), "lojinha_room_pre_csv_import_safety.db")
            if (dbFile.exists()) {
                performDbSnapshot(safetyFile)
            }
            val now = de.joelneumann.lojinha.ui.utils.currentTimeMillis()
            db.useWriterConnection { transactor ->
                transactor.immediateTransaction {
                    productsToInsert.forEach { entity ->
                        val existing = existingProducts[entity.id]
                        db.productDao().insertOrUpdateProduct(entity)
                        if (existing == null) {
                            if (entity.stockQuantity >= 0L) {
                                db.productStockAdjustmentDao().insertAdjustment(
                                    ProductStockAdjustmentEntity(
                                        id = java.util.UUID.randomUUID().toString(),
                                        productId = entity.id,
                                        timestamp = now,
                                        deltaQuantity = entity.stockQuantity,
                                        resultingQuantity = entity.stockQuantity,
                                        note = "SYSNOTE|INITIAL_STOCK"
                                    )
                                )
                            }
                        } else {
                            val delta = entity.stockQuantity - existing.stockQuantity
                            if (delta != 0L) {
                                db.productStockAdjustmentDao().insertAdjustment(
                                    ProductStockAdjustmentEntity(
                                        id = java.util.UUID.randomUUID().toString(),
                                        productId = entity.id,
                                        timestamp = now,
                                        deltaQuantity = delta,
                                        resultingQuantity = entity.stockQuantity,
                                        note = null
                                    )
                                )
                            }
                        }
                    }
                }
            }
        }

        CsvImportResult(
            totalProcessed = addedCount + updatedCount,
            addedCount = addedCount,
            updatedCount = updatedCount,
            strippedBarcodesCount = strippedBarcodesCount,
            errors = errors,
            warnings = warnings
        )
    }

    suspend fun isDatabaseEmpty(): Boolean = withContext(Dispatchers.IO) {
        val activeUsers = db.userDao().getAllUsers().count { !it.isDeleted }
        val activeProducts = db.productDao().getAllProducts().count { it.isActive }
        val transactions = db.transactionDao().getAllTransactions().size
        val veggieProducts = db.veggieOrderDao().getAllVeggieProducts(includeDeleted = false).size
        val veggieRounds = db.veggieOrderDao().getAllRounds().size
        activeUsers == 0 && activeProducts == 0 && transactions == 0 && veggieProducts == 0 && veggieRounds == 0
    }

    fun parseCurrencyToCents(input: String): Long? {
        val trimmed = input.trim()
        if (trimmed.isEmpty()) return null

        var isNegative = false
        var s = trimmed
        if (s.startsWith("(") && s.endsWith(")")) {
            isNegative = true
            s = s.substring(1, s.length - 1).trim()
        }
        if (s.contains("-")) {
            isNegative = true
            s = s.replace("-", "").trim()
        }
        if (s.startsWith("+")) {
            s = s.removePrefix("+").trim()
        }

        s = s.replace("R$", "", ignoreCase = true)
            .replace("BRL", "", ignoreCase = true)
            .replace("$", "")
            .replace("€", "")
            .replace("\u00A0", " ")
            .replace(" ", "")

        if (s.isEmpty()) return null

        val lastDot = s.lastIndexOf('.')
        val lastComma = s.lastIndexOf(',')

        val normalized: String
        if (lastDot != -1 && lastComma != -1) {
            normalized = if (lastComma > lastDot) {
                s.replace(".", "").replace(",", ".")
            } else {
                s.replace(",", "")
            }
        } else if (lastComma != -1) {
            val commaCount = s.count { it == ',' }
            normalized = if (commaCount > 1) {
                s.replace(",", "")
            } else {
                s.replace(",", ".")
            }
        } else if (lastDot != -1) {
            val dotCount = s.count { it == '.' }
            normalized = if (dotCount > 1) {
                s.replace(".", "")
            } else {
                s
            }
        } else {
            normalized = s
        }

        val doubleVal = normalized.toDoubleOrNull() ?: return null
        if (!doubleVal.isFinite()) return null

        val cents = round(doubleVal * 100.0).toLong()
        return if (isNegative) -cents else cents
    }

    suspend fun importUsersFromCsv(
        csvFile: File,
        dryRun: Boolean = false,
        language: Language = de.joelneumann.lojinha.ui.i18n.LanguageManager.currentLanguage
    ): CsvImportResult = withContext(Dispatchers.IO) {
        val strings = I18n.get(language)
        require(csvFile.exists() && csvFile.isFile) { "User CSV file does not exist: ${csvFile.absolutePath}" }
        val records = parseCsvRecords(csvFile.readText())
        if (records.isEmpty()) {
            return@withContext CsvImportResult(0, 0, 0, 0, errors = listOf(strings.csvEmptyError))
        }

        val header = records[0].map { it.trim() }
        fun findHeaderIndex(vararg candidates: String): Int =
            header.indexOfFirst { col -> candidates.any { it.equals(col, ignoreCase = true) } }

        val idIdx = findHeaderIndex("id", "userId", "user_id")
        val nameIdx = findHeaderIndex("name", "userName", "user_name")
        val nicknameIdx = findHeaderIndex("nickname", "nick", "apelido", "spitzname")
        val balanceIdx = findHeaderIndex("balance", "kontostand", "saldo")
        val langIdx = findHeaderIndex("language", "lang", "sprache")
        val secCurrIdx = findHeaderIndex("secondaryCurrency", "secondary_currency", "secCurr")
        val pinIdx = findHeaderIndex("pin", "password")
        val userBarcodeIdx = findHeaderIndex("userBarcode", "user_barcode", "barcode")
        val userBarcodeNumberIdx = findHeaderIndex("userBarcodeNumber", "user_barcode_number", "barcodeNumber", "barcode_number")
        val activeIdx = findHeaderIndex("isActive", "active", "is_active")
        val isDeletedIdx = findHeaderIndex("isDeleted", "deleted", "is_deleted")
        val avatarTypeIdx = findHeaderIndex("avatarType", "avatar_type")
        val avatarEmojiIdx = findHeaderIndex("avatarEmoji", "avatar_emoji", "emoji")
        val avatarColorIdx = findHeaderIndex("avatarColor", "avatar_color", "color")
        val requirePinOnKioskIdx = findHeaderIndex("requirePinOnKiosk", "require_pin_on_kiosk")
        val barcodeBypassPinIdx = findHeaderIndex("barcodeBypassPin", "barcode_bypass_pin")
        val separateBuyerPdfPackingIdx = findHeaderIndex("separateBuyerPdfPacking", "separate_buyer_pdf_packing")

        if (nameIdx == -1) {
            return@withContext CsvImportResult(0, 0, 0, 0, errors = listOf(strings.csvMissingNameHeaderError))
        }

        val buyerLoginName = db.settingsDao().getSettings()?.toDomain()?.effectiveBuyerLoginName
            ?: SystemSettings.DEFAULT_BUYER_LOGIN_NAME
        val existingUsers = db.userDao().getAllUsers().associateBy { it.id }
        val allExistingUserBarcodesMap = mutableMapOf<String, String>() // barcode string -> userId
        val activeIdentifiersToUserId = mutableMapOf<String, String>() // normalized name/nickname -> userId
        existingUsers.values.forEach { eu ->
            eu.userBarcode?.let { if (it.isNotBlank()) allExistingUserBarcodesMap[it] = eu.id }
            eu.userBarcodeNumber?.let { if (it.isNotBlank()) allExistingUserBarcodesMap[it] = eu.id }
            if (!eu.isDeleted) {
                activeIdentifiersToUserId[eu.name.normalizeUserName()] = eu.id
                eu.nickname?.trim()?.takeIf { it.isNotEmpty() }?.let { nick ->
                    activeIdentifiersToUserId[nick.normalizeUserName()] = eu.id
                }
            }
        }

        var addedCount = 0
        var updatedCount = 0
        var strippedBarcodesCount = 0
        val warnings = mutableListOf<String>()
        val errors = mutableListOf<String>()
        val usersToInsert = mutableListOf<UserEntity>()
        val transactionsToInsert = mutableListOf<TransactionEntity>()
        val importTimestamp = System.currentTimeMillis()

        for (i in 1 until records.size) {
            val cols = records[i]
            if (cols.size <= nameIdx) {
                warnings.add("Row ${i + 1}: Skipped due to missing columns.")
                continue
            }

            val rawId = if (idIdx != -1 && idIdx < cols.size) cols[idIdx].trim() else ""
            val name = cols[nameIdx].trim()
            if (name.isBlank()) {
                warnings.add("Row ${i + 1}: Skipped user because name is blank.")
                continue
            }
            if (name.isReservedAdminName(buyerLoginName)) {
                warnings.add("Row ${i + 1} ('$name'): Skipped because name is reserved for system login.")
                continue
            }

            val userId = if (rawId.isNotEmpty()) rawId else "u-imp-${getTimestampString()}-$i"
            val existing = existingUsers[userId]
            val isExisting = existing != null

            // Balance parsing
            val balanceStr = if (balanceIdx != -1 && balanceIdx < cols.size) cols[balanceIdx].trim() else ""
            val targetBalance = if (balanceStr.isNotEmpty()) {
                val parsed = parseCurrencyToCents(balanceStr)
                if (parsed != null) {
                    parsed
                } else {
                    warnings.add("Row ${i + 1} ('$name'): Invalid balance '$balanceStr'. Kept existing balance or 0.")
                    existing?.balance ?: 0L
                }
            } else {
                existing?.balance ?: 0L
            }

            val balBefore = existing?.balance ?: 0L
            val delta = targetBalance - balBefore
            if (delta != 0L) {
                val isDeposit = delta > 0
                val txType = if (isDeposit) TransactionType.ADMIN_DEPOSIT else TransactionType.ADMIN_WITHDRAWAL
                val tx = TransactionEntity(
                    id = java.util.UUID.randomUUID().toString(),
                    userId = userId,
                    userNameSnapshot = name,
                    timestamp = importTimestamp + i,
                    type = txType.name,
                    referenceTransactionId = null,
                    note = if (isDeposit) "SYSNOTE|ADMIN_DEPOSIT" else "SYSNOTE|ADMIN_DEBIT",
                    totalAmount = delta,
                    items = emptyList(),
                    userBalanceBefore = balBefore,
                    userBalanceAfter = targetBalance
                )
                transactionsToInsert.add(tx)
            }

            val langStr = if (langIdx != -1 && langIdx < cols.size && cols[langIdx].trim().isNotEmpty()) {
                Language.fromCode(cols[langIdx].trim()).code
            } else {
                existing?.language ?: Language.DEFAULT.code
            }

            val secCurrStr = if (secCurrIdx != -1 && secCurrIdx < cols.size && cols[secCurrIdx].trim().isNotEmpty()) {
                val raw = cols[secCurrIdx].trim()
                SecondaryCurrency.entries.firstOrNull { it.name.equals(raw, ignoreCase = true) }?.name
                    ?: existing?.secondaryCurrency ?: SecondaryCurrency.NONE.name
            } else {
                existing?.secondaryCurrency ?: SecondaryCurrency.NONE.name
            }

            val rawPin = if (pinIdx != -1 && pinIdx < cols.size && cols[pinIdx].trim().isNotEmpty()) cols[pinIdx].trim() else null
            val pin = rawPin?.let {
                if (de.joelneumann.lojinha.security.PasswordHasher.isHash(it)) it else de.joelneumann.lojinha.security.PasswordHasher.hash(it)
            } ?: existing?.pin

            val activeStr = if (activeIdx != -1 && activeIdx < cols.size && cols[activeIdx].trim().isNotEmpty()) cols[activeIdx].trim() else ""
            val isActive = if (activeStr.isNotEmpty()) {
                parseBooleanFlexible(activeStr) ?: existing?.isActive ?: true
            } else {
                existing?.isActive ?: true
            }

            val isDeletedStr = if (isDeletedIdx != -1 && isDeletedIdx < cols.size && cols[isDeletedIdx].trim().isNotEmpty()) cols[isDeletedIdx].trim() else ""
            val isDeleted = if (isDeletedStr.isNotEmpty()) {
                parseBooleanFlexible(isDeletedStr) ?: existing?.isDeleted ?: false
            } else {
                existing?.isDeleted ?: false
            }

            val avatarTypeStr = if (avatarTypeIdx != -1 && avatarTypeIdx < cols.size && cols[avatarTypeIdx].trim().isNotEmpty()) {
                cols[avatarTypeIdx].trim()
            } else {
                existing?.avatarType ?: "INITIALS"
            }

            val avatarEmojiStr = if (avatarEmojiIdx != -1 && avatarEmojiIdx < cols.size && cols[avatarEmojiIdx].trim().isNotEmpty()) {
                cols[avatarEmojiIdx].trim()
            } else {
                existing?.avatarEmoji ?: "😀"
            }

            val avatarColorStr = if (avatarColorIdx != -1 && avatarColorIdx < cols.size && cols[avatarColorIdx].trim().isNotEmpty()) {
                cols[avatarColorIdx].trim()
            } else {
                existing?.avatarColor ?: "#1E293B"
            }

            val requirePinOnKioskStr = if (requirePinOnKioskIdx != -1 && requirePinOnKioskIdx < cols.size && cols[requirePinOnKioskIdx].trim().isNotEmpty()) {
                cols[requirePinOnKioskIdx].trim()
            } else {
                ""
            }
            val requirePinOnKiosk = if (requirePinOnKioskStr.isNotEmpty()) {
                parseBooleanFlexible(requirePinOnKioskStr) ?: existing?.requirePinOnKiosk ?: true
            } else {
                existing?.requirePinOnKiosk ?: true
            }

            val barcodeBypassPinStr = if (barcodeBypassPinIdx != -1 && barcodeBypassPinIdx < cols.size && cols[barcodeBypassPinIdx].trim().isNotEmpty()) {
                cols[barcodeBypassPinIdx].trim()
            } else {
                ""
            }
            val barcodeBypassPin = if (barcodeBypassPinStr.isNotEmpty()) {
                parseBooleanFlexible(barcodeBypassPinStr) ?: existing?.barcodeBypassPin ?: false
            } else {
                existing?.barcodeBypassPin ?: false
            }

            val separateBuyerPdfPackingStr = if (separateBuyerPdfPackingIdx != -1 && separateBuyerPdfPackingIdx < cols.size && cols[separateBuyerPdfPackingIdx].trim().isNotEmpty()) {
                cols[separateBuyerPdfPackingIdx].trim()
            } else {
                ""
            }
            val separateBuyerPdfPacking = if (separateBuyerPdfPackingStr.isNotEmpty()) {
                parseBooleanFlexible(separateBuyerPdfPackingStr) ?: existing?.separateBuyerPdfPacking ?: false
            } else {
                existing?.separateBuyerPdfPacking ?: false
            }

            val rawUserBarcode = if (userBarcodeIdx != -1 && userBarcodeIdx < cols.size) cols[userBarcodeIdx].trim() else ""
            val rawUserBarcodeNumber = if (userBarcodeNumberIdx != -1 && userBarcodeNumberIdx < cols.size) cols[userBarcodeNumberIdx].trim() else ""

            var finalUserBarcode: String? = null
            var finalUserBarcodeNumber: String? = null

            if (userBarcodeIdx == -1 && userBarcodeNumberIdx == -1 && isExisting) {
                // If barcode columns were omitted from CSV, preserve existing barcodes
                finalUserBarcode = existing?.userBarcode
                finalUserBarcodeNumber = existing?.userBarcodeNumber
            } else {
                if (isExisting) {
                    // Evict previously assigned barcodes of this user so reassignment within this CSV works
                    allExistingUserBarcodesMap.entries.removeAll { it.value == userId }
                }
                if (rawUserBarcode.isNotEmpty()) {
                    val assignedUserId = allExistingUserBarcodesMap[rawUserBarcode]
                    if (assignedUserId != null && assignedUserId != userId) {
                        strippedBarcodesCount++
                        warnings.add("Row ${i + 1} ('$name'): User barcode '$rawUserBarcode' stripped because it is already assigned to user '$assignedUserId'.")
                    } else {
                        finalUserBarcode = rawUserBarcode
                        allExistingUserBarcodesMap[rawUserBarcode] = userId
                    }
                }

                if (rawUserBarcodeNumber.isNotEmpty()) {
                    val assignedUserId = allExistingUserBarcodesMap[rawUserBarcodeNumber]
                    if (assignedUserId != null && assignedUserId != userId) {
                        strippedBarcodesCount++
                        warnings.add("Row ${i + 1} ('$name'): User barcode number '$rawUserBarcodeNumber' stripped because it is already assigned to user '$assignedUserId'.")
                    } else {
                        finalUserBarcodeNumber = rawUserBarcodeNumber
                        allExistingUserBarcodesMap[rawUserBarcodeNumber] = userId
                    }
                }

                // If one column was omitted from CSV, preserve existing value for that column if the other was provided
                if (isExisting) {
                    if (userBarcodeIdx == -1 && finalUserBarcodeNumber != null) {
                        finalUserBarcode = existing?.userBarcode
                    }
                    if (userBarcodeNumberIdx == -1 && finalUserBarcode != null) {
                        finalUserBarcodeNumber = existing?.userBarcodeNumber
                    }
                }
            }

            val effectiveBarcode = if (finalUserBarcode != null && finalUserBarcodeNumber != null) {
                finalUserBarcode to finalUserBarcodeNumber
            } else if (finalUserBarcode != null) {
                finalUserBarcode to finalUserBarcode
            } else if (finalUserBarcodeNumber != null) {
                finalUserBarcodeNumber to finalUserBarcodeNumber
            } else {
                null to null
            }

            // Resolve nickname (preserve existing nickname when column is omitted; validate reserved & collisions)
            val candidateNickname: String? = if (nicknameIdx != -1 && nicknameIdx < cols.size) {
                cols[nicknameIdx].trim().ifBlank { null }?.let { rawNick ->
                    if (rawNick.length > de.joelneumann.lojinha.domain.model.MAX_USER_NICKNAME_LENGTH) {
                        warnings.add("Row ${i + 1} ('$name'): Nickname '$rawNick' truncated to ${de.joelneumann.lojinha.domain.model.MAX_USER_NICKNAME_LENGTH} characters.")
                        rawNick.take(de.joelneumann.lojinha.domain.model.MAX_USER_NICKNAME_LENGTH)
                    } else {
                        rawNick
                    }
                }
            } else {
                existing?.nickname
            }
            var finalNickname = candidateNickname
            if (!isDeleted) {
                activeIdentifiersToUserId.entries.removeAll { it.value == userId }
                val normName = name.normalizeUserName()
                val nameOwner = activeIdentifiersToUserId[normName]
                if (nameOwner != null && nameOwner != userId) {
                    warnings.add("Row ${i + 1} ('$name'): Name collides with existing user '$nameOwner'.")
                } else {
                    activeIdentifiersToUserId[normName] = userId
                }

                if (finalNickname != null) {
                    val normNick = finalNickname.normalizeUserName()
                    if (finalNickname.isReservedAdminName(buyerLoginName)) {
                        warnings.add("Row ${i + 1} ('$name'): Reserved nickname '$finalNickname' cleared.")
                        finalNickname = null
                    } else {
                        val nickOwner = activeIdentifiersToUserId[normNick]
                        if (nickOwner != null && nickOwner != userId) {
                            warnings.add("Row ${i + 1} ('$name'): Duplicate nickname '$finalNickname' cleared.")
                            finalNickname = null
                        } else {
                            activeIdentifiersToUserId[normNick] = userId
                        }
                    }
                }
            }

            val userEntity = UserEntity(
                id = userId,
                name = name,
                nickname = finalNickname,
                balance = targetBalance,
                language = langStr,
                secondaryCurrency = secCurrStr,
                pin = pin,
                userBarcode = effectiveBarcode.first,
                userBarcodeNumber = effectiveBarcode.second,
                isActive = isActive,
                isDeleted = isDeleted,
                avatarType = avatarTypeStr,
                avatarEmoji = avatarEmojiStr,
                avatarColor = avatarColorStr,
                requirePinOnKiosk = requirePinOnKiosk,
                barcodeBypassPin = barcodeBypassPin,
                separateBuyerPdfPacking = separateBuyerPdfPacking
            )

            usersToInsert.add(userEntity)
            if (isExisting) updatedCount++ else addedCount++
        }

        if (!dryRun && (usersToInsert.isNotEmpty() || transactionsToInsert.isNotEmpty())) {
            val safetyFile = File(dbFile.parentFile ?: File(System.getProperty("user.home"), ".lojinha"), "lojinha_room_pre_csv_import_safety.db")
            if (dbFile.exists()) {
                performDbSnapshot(safetyFile)
            }
            db.useWriterConnection { transactor ->
                transactor.immediateTransaction {
                    usersToInsert.forEach { db.userDao().insertOrUpdateUser(it) }
                    transactionsToInsert.forEach { db.transactionDao().insertTransaction(it) }
                }
            }
        }

        CsvImportResult(
            totalProcessed = addedCount + updatedCount,
            addedCount = addedCount,
            updatedCount = updatedCount,
            strippedBarcodesCount = strippedBarcodesCount,
            errors = errors,
            warnings = warnings
        )
    }

    suspend fun importVeggieProductsFromCsv(
        csvFile: File,
        dryRun: Boolean = false,
        language: Language = de.joelneumann.lojinha.ui.i18n.LanguageManager.currentLanguage
    ): CsvImportResult = withContext(Dispatchers.IO) {
        val strings = I18n.get(language)
        require(csvFile.exists() && csvFile.isFile) { "Veggie Product CSV file does not exist: ${csvFile.absolutePath}" }
        val records = parseCsvRecords(csvFile.readText())
        if (records.isEmpty()) {
            return@withContext CsvImportResult(0, 0, 0, 0, errors = listOf(strings.csvEmptyError))
        }

        val header = records[0].map { it.trim() }
        fun findHeaderIndex(vararg candidates: String): Int =
            header.indexOfFirst { col -> candidates.any { it.equals(col, ignoreCase = true) } }

        val idIdx = findHeaderIndex("id", "veggieProductId", "productId", "veggie_product_id")
        val nameIdx = findHeaderIndex("name", "productName", "veggieName", "title")
        val descIdx = findHeaderIndex("description", "desc", "beschreibung")
        val priceIdx = findHeaderIndex("estimatedPrice", "price", "basePrice", "estimated_price", "estimatedPriceCents")
        val unitIdIdx = findHeaderIndex("unitTypeId", "unit_type_id")
        val deliveryUnitIdIdx = findHeaderIndex("deliveryUnitTypeId", "delivery_unit_type_id")
        val unitNameIdx = findHeaderIndex("unitTypeName", "unitType", "unit", "type", "unit_type", "unit_name")
        val allowDecimalsIdx = findHeaderIndex("allowDecimals", "allow_decimals", "decimals")
        val imageIdx = findHeaderIndex("imageFileName", "image", "image_file_name")
        val excludeBuyerPdfIdx = findHeaderIndex("excludeFromBuyerPdf", "exclude_from_buyer_pdf")
        val separateBuyerPdfPackingIdx = findHeaderIndex("separateBuyerPdfPacking", "separate_buyer_pdf_packing")
        val activeIdx = findHeaderIndex("isActive", "active", "is_active")
        val deletedIdx = findHeaderIndex("isDeleted", "deleted", "is_deleted")

        if (nameIdx == -1) {
            return@withContext CsvImportResult(0, 0, 0, 0, errors = listOf(strings.csvMissingNameHeaderError))
        }

        val importTimestamp = System.currentTimeMillis()
        val existingUnitsList = db.veggieOrderDao().getAllUnitTypes().toMutableList()
        if (existingUnitsList.isEmpty()) {
            existingUnitsList.addAll(DatabaseFactory.defaultVeggieUnitTypes(importTimestamp))
        }
        val unitsById = existingUnitsList.associateBy { it.id }.toMutableMap()
        val newUnitsToInsert = mutableListOf<VeggieUnitTypeEntity>()
        val warnings = mutableListOf<String>()
        val errors = mutableListOf<String>()

        fun ensureActiveUnit(unit: VeggieUnitTypeEntity): VeggieUnitTypeEntity {
            if (!unit.isActive) {
                val reactivated = unit.copy(isActive = true, updatedAt = importTimestamp)
                unitsById[reactivated.id] = reactivated
                newUnitsToInsert.removeAll { it.id == reactivated.id }
                newUnitsToInsert.add(reactivated)
                return reactivated
            }
            return unit
        }

        fun resolveUnitType(
            rowNum: Int,
            productName: String,
            rawUnitId: String,
            rawUnitName: String,
            rawAllowDecimals: Boolean?,
            existingUnitTypeId: String?
        ): VeggieUnitTypeEntity {
            if (rawUnitId.isNotEmpty()) {
                unitsById[rawUnitId]?.let { return ensureActiveUnit(it) }
            }
            if (rawUnitName.isNotEmpty()) {
                // Direct name match
                unitsById.values.firstOrNull { it.name.equals(rawUnitName, ignoreCase = true) }?.let { return ensureActiveUnit(it) }
                // Common alias match
                val aliasId = when (rawUnitName.lowercase()) {
                    "kg", "kilo", "kilogram", "weight", "g", "gram" -> "unit-kg"
                    "unit", "un", "pc", "pcs", "piece", "stk", "unidade" -> "unit-piece"
                    "pack", "pkg", "pacote", "packung" -> "unit-pack"
                    "bunch", "maço", "maco", "bund" -> "unit-bunch"
                    else -> null
                }
                if (aliasId != null) {
                    unitsById[aliasId]?.let { return ensureActiveUnit(it) }
                }
                // Auto-create new custom unit type
                val slug = rawUnitName.lowercase().replace(Regex("[^a-z0-9]+"), "-").trim('-')
                var newId = if (rawUnitId.isNotEmpty()) {
                    rawUnitId
                } else {
                    "unit-imp-${slug.ifEmpty { rawUnitName.hashCode().toUInt().toString(16) }}"
                }
                if (unitsById.containsKey(newId)) {
                    newId = "$newId-${UUID.randomUUID().toString().take(6)}"
                }
                val created = VeggieUnitTypeEntity(
                    id = newId,
                    name = rawUnitName,
                    allowDecimals = rawAllowDecimals ?: false,
                    isActive = true,
                    updatedAt = importTimestamp
                )
                unitsById[created.id] = created
                newUnitsToInsert.add(created)
                return created
            }
            if (rawUnitId.isNotEmpty()) {
                warnings.add("Row $rowNum ('$productName'): Unknown unitTypeId '$rawUnitId' with no unitTypeName; fell back to default unit.")
            }
            if (existingUnitTypeId != null) {
                unitsById[existingUnitTypeId]?.let { return ensureActiveUnit(it) }
            }
            val fallback = unitsById["unit-piece"] ?: existingUnitsList.first()
            return ensureActiveUnit(fallback)
        }

        val existingProductsList = db.veggieOrderDao().getAllVeggieProducts(includeDeleted = true)
        val existingById = existingProductsList.associateBy { it.id }.toMutableMap()
        val existingByNameLower = existingProductsList
            .sortedBy { !it.isDeleted } // Put active (!isDeleted) last so associateBy prefers active products
            .associateBy { it.name.trim().lowercase() }
            .toMutableMap()

        var addedCount = 0
        var updatedCount = 0
        val productsToInsertById = linkedMapOf<String, VeggieProductEntity>()
        val addedIdsInCsv = mutableSetOf<String>()
        val updatedIdsInCsv = mutableSetOf<String>()

        for (i in 1 until records.size) {
            val cols = records[i]
            if (cols.size <= nameIdx) {
                warnings.add("Row ${i + 1}: Skipped due to missing columns.")
                continue
            }
            fun col(idx: Int): String = if (idx != -1 && idx < cols.size) cols[idx].trim() else ""

            val rawId = col(idIdx)
            val name = cols[nameIdx].trim()
            if (name.isBlank()) {
                warnings.add("Row ${i + 1}: Skipped veggie product because name is blank.")
                continue
            }

            val existing = if (rawId.isNotEmpty()) {
                existingById[rawId]
            } else {
                existingByNameLower[name.lowercase()]
            }
            val isExisting = existing != null
            val productId = when {
                rawId.isNotEmpty() -> rawId
                existing != null -> existing.id
                else -> "vp-imp-${UUID.randomUUID()}"
            }

            val description = if (descIdx != -1 && descIdx < cols.size) {
                col(descIdx).takeIf { it.isNotEmpty() }
            } else {
                existing?.description
            }

            // Optional estimated price (null if blank and not existing)
            val priceStr = col(priceIdx)
            val estimatedPriceCents: Long? = if (priceStr.isNotEmpty()) {
                val parsed = parseCurrencyToCents(priceStr)
                if (parsed == null) {
                    val fallbackNote = if (existing?.estimatedPriceCents != null) "Kept existing price." else "Price left empty."
                    warnings.add("Row ${i + 1} ('$name'): Invalid price '$priceStr'. $fallbackNote")
                    existing?.estimatedPriceCents
                } else if (parsed < 0L) {
                    warnings.add("Row ${i + 1} ('$name'): Negative price '$priceStr' adjusted to 0,00.")
                    0L
                } else {
                    parsed
                }
            } else if (priceIdx != -1) {
                // Price column present in CSV but cell is intentionally blank -> unknown price (null)
                null
            } else {
                existing?.estimatedPriceCents
            }

            val rawUnitId = col(unitIdIdx)
            val rawUnitName = col(unitNameIdx)
            val rawAllowDecimals = col(allowDecimalsIdx).takeIf { it.isNotEmpty() }?.let { parseBooleanFlexible(it) }
            val resolvedUnit = resolveUnitType(i + 1, name, rawUnitId, rawUnitName, rawAllowDecimals, existing?.unitTypeId)

            val imageFileName = col(imageIdx).takeIf { it.isNotEmpty() } ?: existing?.imageFileName

            val isDeleted = col(deletedIdx).takeIf { it.isNotEmpty() }
                ?.let { parseBooleanFlexible(it) }
                ?: existing?.isDeleted
                ?: false

            val isActive = if (isDeleted) {
                false
            } else {
                col(activeIdx).takeIf { it.isNotEmpty() }
                    ?.let { parseBooleanFlexible(it) }
                    ?: existing?.isActive
                    ?: true
            }

            val deliveryUnitTypeId = if (deliveryUnitIdIdx != -1 && deliveryUnitIdIdx < cols.size) {
                val rawDeliveryUnitId = col(deliveryUnitIdIdx)
                if (rawDeliveryUnitId.isEmpty()) {
                    null
                } else {
                    val matched = unitsById[rawDeliveryUnitId]
                    if (matched != null) {
                        ensureActiveUnit(matched).id
                    } else {
                        warnings.add("Row ${i + 1} ('$name'): Unknown deliveryUnitTypeId '$rawDeliveryUnitId'. Kept existing delivery unit.")
                        existing?.deliveryUnitTypeId
                    }
                }
            } else {
                existing?.deliveryUnitTypeId
            }

            val excludeFromBuyerPdf = if (excludeBuyerPdfIdx != -1 && excludeBuyerPdfIdx < cols.size && col(excludeBuyerPdfIdx).isNotEmpty()) {
                parseBooleanFlexible(col(excludeBuyerPdfIdx)) ?: existing?.excludeFromBuyerPdf ?: false
            } else {
                existing?.excludeFromBuyerPdf ?: false
            }

            val separateBuyerPdfPacking = if (separateBuyerPdfPackingIdx != -1 && separateBuyerPdfPackingIdx < cols.size && col(separateBuyerPdfPackingIdx).isNotEmpty()) {
                parseBooleanFlexible(col(separateBuyerPdfPackingIdx)) ?: existing?.separateBuyerPdfPacking ?: false
            } else {
                existing?.separateBuyerPdfPacking ?: false
            }

            val entity = VeggieProductEntity(
                id = productId,
                name = name,
                description = description,
                estimatedPriceCents = estimatedPriceCents,
                unitTypeId = resolvedUnit.id,
                deliveryUnitTypeId = deliveryUnitTypeId,
                imageFileName = imageFileName,
                excludeFromBuyerPdf = excludeFromBuyerPdf,
                separateBuyerPdfPacking = separateBuyerPdfPacking,
                isActive = isActive,
                isDeleted = isDeleted,
                updatedAt = importTimestamp + i
            )
            if (productsToInsertById.containsKey(productId)) {
                warnings.add("Row ${i + 1} ('$name'): Duplicate product in CSV; overwriting earlier row.")
            } else if (isExisting) {
                if (updatedIdsInCsv.add(productId)) updatedCount++
            } else {
                if (addedIdsInCsv.add(productId)) addedCount++
            }
            productsToInsertById[productId] = entity
            existingById[productId] = entity
            existingByNameLower[name.lowercase()] = entity
        }
        val productsToInsert = productsToInsertById.values.toList()

        if (!dryRun && (productsToInsert.isNotEmpty() || newUnitsToInsert.isNotEmpty())) {
            val safetyFile = File(dbFile.parentFile ?: File(System.getProperty("user.home"), ".lojinha"), "lojinha_room_pre_csv_import_safety.db")
            if (dbFile.exists()) {
                performDbSnapshot(safetyFile)
            }
            db.useWriterConnection { transactor ->
                transactor.immediateTransaction {
                    if (db.veggieOrderDao().getAllUnitTypes().isEmpty()) {
                        db.veggieOrderDao().insertOrUpdateUnitTypes(DatabaseFactory.defaultVeggieUnitTypes(importTimestamp))
                    }
                    if (newUnitsToInsert.isNotEmpty()) {
                        db.veggieOrderDao().insertOrUpdateUnitTypes(newUnitsToInsert)
                    }
                    if (productsToInsert.isNotEmpty()) {
                        db.veggieOrderDao().insertOrUpdateVeggieProducts(productsToInsert)
                    }
                }
            }
        }

        CsvImportResult(
            totalProcessed = addedCount + updatedCount,
            addedCount = addedCount,
            updatedCount = updatedCount,
            strippedBarcodesCount = 0,
            errors = errors,
            warnings = warnings
        )
    }

    private fun writeCsvFile(file: File, lines: List<String>) {
        file.writeText(UTF8_BOM + lines.joinToString("\n"))
    }

    private fun escapeCsv(value: String): String {
        if (value.contains(",") || value.contains(";") || value.contains("\"") || value.contains("\n") || value.contains("\r")) {
            val escaped = value.replace("\"", "\"\"")
            return "\"$escaped\""
        }
        return value
    }

    private fun detectDelimiter(csvText: String): Char {
        val firstLine = csvText.lineSequence().firstOrNull { it.isNotBlank() } ?: return CSV_DELIMITER.first()
        var inQuotes = false
        var commaCount = 0
        var semicolonCount = 0
        for (c in firstLine) {
            if (c == '"') {
                inQuotes = !inQuotes
            } else if (!inQuotes) {
                if (c == ',') commaCount++
                else if (c == ';') semicolonCount++
            }
        }
        return if (semicolonCount > commaCount) ';' else if (commaCount > 0) ',' else CSV_DELIMITER.first()
    }

    fun parseCsvRecords(csvText: String): List<List<String>> {
        var cleanText = csvText.removePrefix(UTF8_BOM)
        if (cleanText.isBlank()) return emptyList()

        // Check for optional "sep=X" directive on the first line
        val firstLine = cleanText.lineSequence().firstOrNull { it.isNotBlank() }?.trim() ?: ""
        var explicitDelimiter: Char? = null
        if (firstLine.startsWith("sep=", ignoreCase = true) && firstLine.length == 5) {
            explicitDelimiter = firstLine[4]
            val newlineIndex = cleanText.indexOfAny(charArrayOf('\r', '\n'))
            cleanText = if (newlineIndex >= 0) {
                cleanText.substring(newlineIndex).trimStart('\r', '\n')
            } else {
                ""
            }
            if (cleanText.isBlank()) return emptyList()
        }

        val delimiter = explicitDelimiter ?: detectDelimiter(cleanText)
        val records = mutableListOf<List<String>>()
        val currentRecord = mutableListOf<String>()
        val currentField = StringBuilder()
        var inQuotes = false
        var i = 0
        val len = cleanText.length

        while (i < len) {
            val c = cleanText[i]
            when {
                c == '"' -> {
                    if (inQuotes && i + 1 < len && cleanText[i + 1] == '"') {
                        currentField.append('"')
                        i++
                    } else {
                        inQuotes = !inQuotes
                    }
                }
                c == delimiter && !inQuotes -> {
                    currentRecord.add(currentField.toString())
                    currentField.clear()
                }
                (c == '\r' || c == '\n') && !inQuotes -> {
                    if (c == '\r' && i + 1 < len && cleanText[i + 1] == '\n') {
                        i++
                    }
                    currentRecord.add(currentField.toString())
                    currentField.clear()
                    if (currentRecord.size > 1 || (currentRecord.isNotEmpty() && currentRecord[0].isNotEmpty())) {
                        records.add(currentRecord.toList())
                    }
                    currentRecord.clear()
                }
                else -> {
                    currentField.append(c)
                }
            }
            i++
        }
        if (currentField.isNotEmpty() || currentRecord.isNotEmpty()) {
            currentRecord.add(currentField.toString())
            if (currentRecord.size > 1 || (currentRecord.isNotEmpty() && currentRecord[0].isNotEmpty())) {
                records.add(currentRecord.toList())
            }
        }
        return records
    }

    companion object {
        const val CSV_DELIMITER = ";"
        const val UTF8_BOM = "\uFEFF"
    }
}
