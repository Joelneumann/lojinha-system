package de.joelneumann.lojinha.data.database

import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.immediateTransaction
import androidx.room.migration.Migration
import androidx.room.useWriterConnection
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import de.joelneumann.lojinha.data.entity.ProductStockAdjustmentEntity
import de.joelneumann.lojinha.data.entity.SettingsEntity
import de.joelneumann.lojinha.data.entity.VeggieUnitTypeEntity
import de.joelneumann.lojinha.domain.model.TransactionType
import de.joelneumann.lojinha.util.AppLogger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.runBlocking
import java.io.File

object DatabaseFactory {
    private const val TAG = "DatabaseFactory"

    private fun loggedMigration(
        startVersion: Int,
        endVersion: Int,
        description: String,
        block: (SQLiteConnection) -> Unit
    ): Migration = object : Migration(startVersion, endVersion) {
        override fun migrate(connection: SQLiteConnection) {
            AppLogger.info(TAG, "Starting database migration: v$startVersion -> v$endVersion ($description)...")
            try {
                block(connection)
                AppLogger.info(TAG, "Database migration v$startVersion -> v$endVersion completed successfully.")
            } catch (e: Exception) {
                AppLogger.error(TAG, "Database migration v$startVersion -> v$endVersion failed: ${e.message}", e)
                throw e
            }
        }
    }

    private val MIGRATION_7_8 = loggedMigration(7, 8, "adding balance tracking to transactions") { connection ->
        connection.execSQL("ALTER TABLE transactions ADD COLUMN userBalanceBefore INTEGER DEFAULT NULL")
        connection.execSQL("ALTER TABLE transactions ADD COLUMN userBalanceAfter INTEGER DEFAULT NULL")
        connection.execSQL("CREATE INDEX IF NOT EXISTS index_transactions_referenceTransactionId ON transactions(referenceTransactionId)")
        connection.execSQL("CREATE INDEX IF NOT EXISTS index_transactions_userId ON transactions(userId)")
        connection.execSQL("CREATE INDEX IF NOT EXISTS index_transactions_timestamp ON transactions(timestamp)")
        connection.execSQL("CREATE INDEX IF NOT EXISTS index_transactions_type ON transactions(type)")
    }

    private val MIGRATION_8_9 = loggedMigration(8, 9, "creating billing_lists tables") { connection ->
        connection.execSQL("CREATE TABLE IF NOT EXISTS `billing_lists` (`id` TEXT NOT NULL, `name` TEXT NOT NULL, `type` TEXT NOT NULL, `basePrice` INTEGER, `isDeleted` INTEGER NOT NULL, PRIMARY KEY(`id`))")
        connection.execSQL("CREATE TABLE IF NOT EXISTS `billing_list_users` (`id` TEXT NOT NULL, `listId` TEXT NOT NULL, `userId` TEXT NOT NULL, `quantity` INTEGER NOT NULL, PRIMARY KEY(`id`), FOREIGN KEY(`listId`) REFERENCES `billing_lists`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE , FOREIGN KEY(`userId`) REFERENCES `users`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )")
        connection.execSQL("CREATE INDEX IF NOT EXISTS `index_billing_list_users_listId` ON `billing_list_users` (`listId`)")
        connection.execSQL("CREATE INDEX IF NOT EXISTS `index_billing_list_users_userId` ON `billing_list_users` (`userId`)")
    }

    private val MIGRATION_9_10 = loggedMigration(9, 10, "adding comment column to billing_lists") { connection ->
        connection.execSQL("ALTER TABLE `billing_lists` ADD COLUMN `comment` TEXT")
    }

    private val MIGRATION_10_11 = loggedMigration(10, 11, "adding supportEmail to settings") { connection ->
        connection.execSQL("ALTER TABLE settings ADD COLUMN supportEmail TEXT DEFAULT NULL")
    }

    private val MIGRATION_11_12 = loggedMigration(11, 12, "adding lastExecutionTime to billing_lists") { connection ->
        connection.execSQL("ALTER TABLE billing_lists ADD COLUMN lastExecutionTime INTEGER DEFAULT NULL")
    }

    private val MIGRATION_12_13 = loggedMigration(12, 13, "deduplicating members and adding indices") { connection ->
        // Deduplicate any historical duplicate members before enforcing uniqueness
        connection.execSQL("DELETE FROM billing_list_users WHERE id NOT IN (SELECT MIN(id) FROM billing_list_users GROUP BY listId, userId);")
        // Ensure no rogue partial cancellation index exists that would fail Room's TableInfo validation
        connection.execSQL("DROP INDEX IF EXISTS index_transactions_unique_cancellation")
        // Drop old listId index superseded by composite (listId, userId) index
        connection.execSQL("DROP INDEX IF EXISTS index_billing_list_users_listId")
        // 1. Composite unique index on billing_list_users to prevent duplicate member entries
        connection.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_billing_list_users_listId_userId ON billing_list_users(listId, userId)")
        // 2. User table indices for fast name sorting and barcode scanning
        connection.execSQL("CREATE INDEX IF NOT EXISTS index_users_name ON users(name)")
        connection.execSQL("CREATE INDEX IF NOT EXISTS index_users_userBarcode ON users(userBarcode)")
        connection.execSQL("CREATE INDEX IF NOT EXISTS index_users_userBarcodeNumber ON users(userBarcodeNumber)")
    }

    private val MIGRATION_13_14 = loggedMigration(13, 14, "adding autoUpdateExchangeRates and lastExchangeRateUpdateTimestamp to settings") { connection ->
        connection.execSQL("ALTER TABLE settings ADD COLUMN autoUpdateExchangeRates INTEGER NOT NULL DEFAULT 1")
        connection.execSQL("ALTER TABLE settings ADD COLUMN lastExchangeRateUpdateTimestamp INTEGER DEFAULT NULL")
    }

    private val MIGRATION_14_15 = loggedMigration(14, 15, "creating admin_notes table") { connection ->
        connection.execSQL("CREATE TABLE IF NOT EXISTS `admin_notes` (`id` TEXT NOT NULL, `message` TEXT NOT NULL, `userId` TEXT NOT NULL, `userNameSnapshot` TEXT NOT NULL, `timestamp` INTEGER NOT NULL, PRIMARY KEY(`id`))")
        connection.execSQL("CREATE INDEX IF NOT EXISTS `index_admin_notes_timestamp` ON `admin_notes` (`timestamp`)")
    }

    private val MIGRATION_15_16 = loggedMigration(15, 16, "adding balance warning thresholds to settings") { connection ->
        connection.execSQL("ALTER TABLE settings ADD COLUMN yellowBalanceWarningThresholdCents INTEGER NOT NULL DEFAULT 30000")
        connection.execSQL("ALTER TABLE settings ADD COLUMN redBalanceWarningThresholdCents INTEGER NOT NULL DEFAULT 0")
    }

    private val MIGRATION_16_17 = loggedMigration(16, 17, "creating product_stock_adjustments table") { connection ->
        connection.execSQL("CREATE TABLE IF NOT EXISTS `product_stock_adjustments` (`id` TEXT NOT NULL, `productId` TEXT NOT NULL, `timestamp` INTEGER NOT NULL, `deltaQuantity` INTEGER NOT NULL, `resultingQuantity` INTEGER, `note` TEXT, PRIMARY KEY(`id`))")
        connection.execSQL("CREATE INDEX IF NOT EXISTS `index_product_stock_adjustments_productId` ON `product_stock_adjustments` (`productId`)")
        connection.execSQL("CREATE INDEX IF NOT EXISTS `index_product_stock_adjustments_timestamp` ON `product_stock_adjustments` (`timestamp`)")
    }

    internal val MIGRATION_17_18 = loggedMigration(17, 18, "creating shopping_list_items table") { connection ->
        connection.execSQL("CREATE TABLE IF NOT EXISTS `shopping_list_items` (`id` TEXT NOT NULL, `productId` TEXT, `name` TEXT NOT NULL, `quantity` TEXT NOT NULL, `sortOrder` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL, `lastExportedName` TEXT, `lastExportedQuantity` TEXT, `isConfirmedForCurrentExport` INTEGER NOT NULL, PRIMARY KEY(`id`))")
        connection.execSQL("CREATE INDEX IF NOT EXISTS `index_shopping_list_items_sortOrder` ON `shopping_list_items` (`sortOrder`)")
    }

    internal val MIGRATION_18_19 = loggedMigration(18, 19, "creating Veggie Order System tables and settings") { connection ->
        // 1. Add requirePinOnKiosk to users
        connection.execSQL("ALTER TABLE `users` ADD COLUMN `requirePinOnKiosk` INTEGER NOT NULL DEFAULT 1")

        // 2. Add Veggie settings columns to settings
        connection.execSQL("ALTER TABLE `settings` ADD COLUMN `veggieAutoOpenEnabled` INTEGER NOT NULL DEFAULT 0")
        connection.execSQL("ALTER TABLE `settings` ADD COLUMN `veggieAutoOpenDayOfWeek` INTEGER NOT NULL DEFAULT 1")
        connection.execSQL("ALTER TABLE `settings` ADD COLUMN `veggieAutoOpenTime` TEXT NOT NULL DEFAULT '08:00'")
        connection.execSQL("ALTER TABLE `settings` ADD COLUMN `defaultVeggieBuyerFeeCents` INTEGER NOT NULL DEFAULT 0")
        connection.execSQL("ALTER TABLE `settings` ADD COLUMN `defaultVeggieTransportFeeCents` INTEGER NOT NULL DEFAULT 0")

        // 3. Create veggie_unit_types
        connection.execSQL("CREATE TABLE IF NOT EXISTS `veggie_unit_types` (`id` TEXT NOT NULL, `name` TEXT NOT NULL, `allowDecimals` INTEGER NOT NULL, `isActive` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`id`))")
        connection.execSQL("CREATE INDEX IF NOT EXISTS `index_veggie_unit_types_name` ON `veggie_unit_types` (`name`)")

        // 4. Create veggie_products (including deliveryUnitTypeId)
        connection.execSQL("CREATE TABLE IF NOT EXISTS `veggie_products` (`id` TEXT NOT NULL, `name` TEXT NOT NULL, `description` TEXT, `estimatedPriceCents` INTEGER, `unitTypeId` TEXT NOT NULL, `deliveryUnitTypeId` TEXT DEFAULT NULL, `imageFileName` TEXT, `isActive` INTEGER NOT NULL, `isDeleted` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`id`))")
        connection.execSQL("CREATE INDEX IF NOT EXISTS `index_veggie_products_name` ON `veggie_products` (`name`)")
        connection.execSQL("CREATE INDEX IF NOT EXISTS `index_veggie_products_unitTypeId` ON `veggie_products` (`unitTypeId`)")

        // 5. Create veggie_order_rounds (including PDF export timestamps)
        connection.execSQL("CREATE TABLE IF NOT EXISTS `veggie_order_rounds` (`id` TEXT NOT NULL, `openedAt` INTEGER NOT NULL, `closedAt` INTEGER, `settledAt` INTEGER, `status` TEXT NOT NULL, `buyerOperationFeeCents` INTEGER NOT NULL, `transportFeeCents` INTEGER NOT NULL, `transporterUserId` TEXT, `buyerPdfExportedAt` INTEGER DEFAULT NULL, `workerPdfExportedAt` INTEGER DEFAULT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`id`))")
        connection.execSQL("CREATE INDEX IF NOT EXISTS `index_veggie_order_rounds_status` ON `veggie_order_rounds` (`status`)")
        connection.execSQL("CREATE INDEX IF NOT EXISTS `index_veggie_order_rounds_openedAt` ON `veggie_order_rounds` (`openedAt`)")

        // 6. Create veggie_round_product_settlements
        connection.execSQL("CREATE TABLE IF NOT EXISTS `veggie_round_product_settlements` (`roundId` TEXT NOT NULL, `veggieProductId` TEXT NOT NULL, `marketUnitPriceCents` INTEGER, `totalSpentCents` INTEGER, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`roundId`, `veggieProductId`))")
        connection.execSQL("CREATE INDEX IF NOT EXISTS `index_veggie_round_product_settlements_roundId` ON `veggie_round_product_settlements` (`roundId`)")

        // 7. Create veggie_order_entries (including delivery unit snapshot fields)
        connection.execSQL("CREATE TABLE IF NOT EXISTS `veggie_order_entries` (`id` TEXT NOT NULL, `roundId` TEXT NOT NULL, `userId` TEXT NOT NULL, `userNameSnapshot` TEXT NOT NULL, `veggieProductId` TEXT NOT NULL, `veggieNameSnapshot` TEXT NOT NULL, `unitNameSnapshot` TEXT NOT NULL, `allowDecimalsSnapshot` INTEGER NOT NULL, `deliveryUnitNameSnapshot` TEXT DEFAULT NULL, `deliveryAllowDecimalsSnapshot` INTEGER DEFAULT NULL, `orderedQuantityScaled` INTEGER NOT NULL, `actualQuantityScaled` INTEGER, `effectiveUnitPriceCents` INTEGER, `finalItemTotalCents` INTEGER, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`id`))")
        connection.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_veggie_order_entries_roundId_userId_veggieProductId` ON `veggie_order_entries` (`roundId`, `userId`, `veggieProductId`)")
        connection.execSQL("CREATE INDEX IF NOT EXISTS `index_veggie_order_entries_roundId` ON `veggie_order_entries` (`roundId`)")
        connection.execSQL("CREATE INDEX IF NOT EXISTS `index_veggie_order_entries_userId` ON `veggie_order_entries` (`userId`)")
        connection.execSQL("CREATE INDEX IF NOT EXISTS `index_veggie_order_entries_veggieProductId` ON `veggie_order_entries` (`veggieProductId`)")

        // 8. Create veggie_user_favorites
        connection.execSQL("CREATE TABLE IF NOT EXISTS `veggie_user_favorites` (`userId` TEXT NOT NULL, `veggieProductId` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, PRIMARY KEY(`userId`, `veggieProductId`))")
        connection.execSQL("CREATE INDEX IF NOT EXISTS `index_veggie_user_favorites_userId` ON `veggie_user_favorites` (`userId`)")
        connection.execSQL("CREATE INDEX IF NOT EXISTS `index_veggie_user_favorites_veggieProductId` ON `veggie_user_favorites` (`veggieProductId`)")

        // 9. Seed default Veggie Unit Types
        val now = System.currentTimeMillis()
        connection.execSQL("INSERT OR IGNORE INTO `veggie_unit_types` (`id`, `name`, `allowDecimals`, `isActive`, `updatedAt`) VALUES ('unit-kg', 'kg', 1, 1, $now)")
        connection.execSQL("INSERT OR IGNORE INTO `veggie_unit_types` (`id`, `name`, `allowDecimals`, `isActive`, `updatedAt`) VALUES ('unit-piece', 'Unit', 0, 1, $now)")
        connection.execSQL("INSERT OR IGNORE INTO `veggie_unit_types` (`id`, `name`, `allowDecimals`, `isActive`, `updatedAt`) VALUES ('unit-pack', 'Pack', 0, 1, $now)")
        connection.execSQL("INSERT OR IGNORE INTO `veggie_unit_types` (`id`, `name`, `allowDecimals`, `isActive`, `updatedAt`) VALUES ('unit-bunch', 'Bunch', 0, 1, $now)")
    }

    internal val MIGRATION_19_20 = loggedMigration(19, 20, "adding user nickname and veggie product excludeFromBuyerPdf") { connection ->
        connection.execSQL("ALTER TABLE `users` ADD COLUMN `nickname` TEXT DEFAULT NULL")
        connection.execSQL("CREATE INDEX IF NOT EXISTS `index_users_nickname` ON `users` (`nickname`)")
        connection.execSQL("ALTER TABLE `veggie_products` ADD COLUMN `excludeFromBuyerPdf` INTEGER NOT NULL DEFAULT 0")
    }

    internal val MIGRATION_20_21 = loggedMigration(20, 21, "adding buyerPasswordHash to settings") { connection ->
        connection.execSQL("ALTER TABLE `settings` ADD COLUMN `buyerPasswordHash` TEXT NOT NULL DEFAULT ''")
    }

    internal val MIGRATION_21_22 = loggedMigration(21, 22, "adding buyerPortalPdfExportedAt and ordersUpdatedAt to veggie_order_rounds") { connection ->
        connection.execSQL("ALTER TABLE `veggie_order_rounds` ADD COLUMN `buyerPortalPdfExportedAt` INTEGER DEFAULT NULL")
        connection.execSQL("ALTER TABLE `veggie_order_rounds` ADD COLUMN `ordersUpdatedAt` INTEGER NOT NULL DEFAULT 0")
    }

    internal val MIGRATION_22_23 = loggedMigration(22, 23, "adding buyerLoginName to settings") { connection ->
        connection.execSQL("ALTER TABLE `settings` ADD COLUMN `buyerLoginName` TEXT NOT NULL DEFAULT 'Buyer'")
    }

    internal val MIGRATION_23_24 = loggedMigration(23, 24, "adding barcodeBypassPin to users") { connection ->
        connection.execSQL("ALTER TABLE `users` ADD COLUMN `barcodeBypassPin` INTEGER NOT NULL DEFAULT 0")
    }

    internal val MIGRATION_24_25 = loggedMigration(24, 25, "adding separateBuyerPdfPacking to users and veggie_products") { connection ->
        connection.execSQL("ALTER TABLE `users` ADD COLUMN `separateBuyerPdfPacking` INTEGER NOT NULL DEFAULT 0")
        connection.execSQL("ALTER TABLE `veggie_products` ADD COLUMN `separateBuyerPdfPacking` INTEGER NOT NULL DEFAULT 0")
    }

    internal val MIGRATION_25_26 = loggedMigration(25, 26, "adding dining hall shopping list source, categories, master list, and login settings") { connection ->
        connection.execSQL("ALTER TABLE `shopping_list_items` ADD COLUMN `source` TEXT NOT NULL DEFAULT 'LOJINHA'")
        connection.execSQL("ALTER TABLE `shopping_list_items` ADD COLUMN `category` TEXT DEFAULT NULL")
        connection.execSQL("ALTER TABLE `settings` ADD COLUMN `diningHallPasswordHash` TEXT NOT NULL DEFAULT ''")
        connection.execSQL("ALTER TABLE `settings` ADD COLUMN `diningHallLoginName` TEXT NOT NULL DEFAULT 'DiningHall'")
        connection.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `dining_hall_master_items` (
                `id` TEXT NOT NULL,
                `name` TEXT NOT NULL,
                `category` TEXT,
                `sortOrder` INTEGER NOT NULL,
                `createdAt` INTEGER NOT NULL,
                PRIMARY KEY(`id`)
            )
            """.trimIndent()
        )
        connection.execSQL("CREATE INDEX IF NOT EXISTS `index_dining_hall_master_items_sortOrder` ON `dining_hall_master_items` (`sortOrder`)")
        connection.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `dining_hall_categories` (
                `id` TEXT NOT NULL,
                `name` TEXT NOT NULL,
                `sortOrder` INTEGER NOT NULL,
                `createdAt` INTEGER NOT NULL,
                PRIMARY KEY(`id`)
            )
            """.trimIndent()
        )
        connection.execSQL("CREATE INDEX IF NOT EXISTS `index_dining_hall_categories_sortOrder` ON `dining_hall_categories` (`sortOrder`)")
    }

    fun defaultVeggieUnitTypes(timestamp: Long = System.currentTimeMillis()): List<VeggieUnitTypeEntity> = listOf(
        VeggieUnitTypeEntity(id = "unit-kg", name = "kg", allowDecimals = true, isActive = true, updatedAt = timestamp),
        VeggieUnitTypeEntity(id = "unit-piece", name = "Unit", allowDecimals = false, isActive = true, updatedAt = timestamp),
        VeggieUnitTypeEntity(id = "unit-pack", name = "Pack", allowDecimals = false, isActive = true, updatedAt = timestamp),
        VeggieUnitTypeEntity(id = "unit-bunch", name = "Bunch", allowDecimals = false, isActive = true, updatedAt = timestamp)
    )

    @Volatile
    private var instance: AppDatabase? = null

    fun getDatabaseFile(): File = File(System.getProperty("user.home"), ".lojinha/lojinha_room.db")

    suspend fun runImmediateTransaction(db: AppDatabase, block: suspend () -> Unit) {
        db.useWriterConnection { transactor ->
            transactor.immediateTransaction { block() }
        }
    }

    fun createDatabase(): AppDatabase {
        return instance ?: synchronized(this) {
            instance ?: buildDatabase().also {
                instance = it
                AppLogger.info(TAG, "Database initialized and ready.")
            }
        }
    }

    private fun buildDatabase(): AppDatabase {
        val dbFile = getDatabaseFile()
        dbFile.parentFile?.mkdirs()

        // 1. Safety snapshot before Room initializes to guard against unexpected migration issues
        if (dbFile.exists()) {
            try {
                val startupBackup = File(dbFile.parentFile, "lojinha_room.db.startup_backup")
                dbFile.copyTo(startupBackup, overwrite = true)

                // Copy companion WAL and SHM files if active to ensure a complete, consistent snapshot
                val walFile = File("${dbFile.absolutePath}-wal")
                val shmFile = File("${dbFile.absolutePath}-shm")
                val backupWal = File("${startupBackup.absolutePath}-wal")
                val backupShm = File("${startupBackup.absolutePath}-shm")

                if (walFile.exists()) {
                    walFile.copyTo(backupWal, overwrite = true)
                } else if (backupWal.exists()) {
                    backupWal.delete()
                }

                if (shmFile.exists()) {
                    shmFile.copyTo(backupShm, overwrite = true)
                } else if (backupShm.exists()) {
                    backupShm.delete()
                }

                AppLogger.info(TAG, "Created pre-startup safety backup at ${startupBackup.absolutePath}")
            } catch (e: Exception) {
                AppLogger.warn(TAG, "Could not create pre-startup DB backup: ${e.message}", e)
            }
        }

        val builder = Room.databaseBuilder<AppDatabase>(
            name = dbFile.absolutePath,
            factory = { AppDatabase_Impl() }
        )
        builder.setDriver(BundledSQLiteDriver())
        builder.setQueryCoroutineContext(Dispatchers.IO)
        builder.addMigrations(MIGRATION_7_8, MIGRATION_8_9, MIGRATION_9_10, MIGRATION_10_11, MIGRATION_11_12, MIGRATION_12_13, MIGRATION_13_14, MIGRATION_14_15, MIGRATION_15_16, MIGRATION_16_17, MIGRATION_17_18, MIGRATION_18_19, MIGRATION_19_20, MIGRATION_20_21, MIGRATION_21_22, MIGRATION_22_23, MIGRATION_23_24, MIGRATION_24_25, MIGRATION_25_26)
        builder.addCallback(object : RoomDatabase.Callback() {
            override fun onCreate(connection: SQLiteConnection) {
                AppLogger.info(TAG, "Room onCreate: Fresh database created from scratch (initial install).")
            }

            override fun onOpen(connection: SQLiteConnection) {
                connection.execSQL("PRAGMA busy_timeout = 5000;")
                connection.execSQL("PRAGMA journal_mode = WAL;")
                connection.execSQL("PRAGMA foreign_keys = ON;")
                connection.execSQL("PRAGMA synchronous = NORMAL;")
                try {
                    connection.execSQL("UPDATE products SET stockQuantity = 0 WHERE stockQuantity < 0;")
                    connection.execSQL("DROP INDEX IF EXISTS index_transactions_unique_cancellation;")
                    connection.execSQL("DROP INDEX IF EXISTS index_billing_list_users_listId;")
                    connection.execSQL("DELETE FROM billing_list_users WHERE userId NOT IN (SELECT id FROM users WHERE isDeleted = 0);")
                } catch (_: Exception) {}
                val version = try {
                    val stmt = connection.prepare("PRAGMA user_version;")
                    try {
                        if (stmt.step()) stmt.getLong(0).toInt() else -1
                    } finally {
                        stmt.close()
                    }
                } catch (_: Exception) {
                    -1
                }
                AppLogger.info(TAG, "Room onOpen: Database opened successfully (schema version: $version).")
            }

            override fun onDestructiveMigration(connection: SQLiteConnection) {
                AppLogger.warn(TAG, "Room onDestructiveMigration: Database destructive migration was executed.")
            }
        })
        // Strictly disable destructive migration in production to prevent data loss
        builder.fallbackToDestructiveMigration(false)
        val db = builder.build()

        runBlocking(Dispatchers.IO) {
            seedInitialData(db)
        }

        return db
    }

    private suspend fun seedInitialData(db: AppDatabase) {
        val settingsDao = db.settingsDao()
        val currentSettings = settingsDao.getSettings()
        if (currentSettings == null) {
            settingsDao.insertOrUpdateSettings(
                SettingsEntity(
                    id = 1,
                    adminPasswordHash = de.joelneumann.lojinha.security.PasswordHasher.hash("admin"),
                    globalMarkupPercent = 0.0,
                    usdExchangeRate = 0.18,
                    eurExchangeRate = 0.16,
                    inactivityTimeoutMinutes = 3,
                    autoUpdateExchangeRates = true,
                    lastExchangeRateUpdateTimestamp = null
                )
            )
        } else {
            // Migrate legacy plain-text admin password if not already a 64-char hash
            if (!de.joelneumann.lojinha.security.PasswordHasher.isHash(currentSettings.adminPasswordHash)) {
                val migratedSettings = currentSettings.copy(
                    adminPasswordHash = de.joelneumann.lojinha.security.PasswordHasher.hash(currentSettings.adminPasswordHash)
                )
                settingsDao.insertOrUpdateSettings(migratedSettings)
            }
        }

        // Migrate any existing users with legacy plain-text PINs
        val userDao = db.userDao()
        val users = userDao.getAllUsers()
        users.forEach { user ->
            val rawPin = user.pin
            if (!rawPin.isNullOrBlank() && !de.joelneumann.lojinha.security.PasswordHasher.isHash(rawPin)) {
                userDao.updateUserProfile(
                    id = user.id,
                    name = user.name,
                    language = user.language,
                    secondaryCurrency = user.secondaryCurrency,
                    pin = de.joelneumann.lojinha.security.PasswordHasher.hash(rawPin.trim()),
                    userBarcode = user.userBarcode,
                    userBarcodeNumber = user.userBarcodeNumber,
                    isActive = user.isActive,
                    isDeleted = user.isDeleted,
                    avatarType = user.avatarType,
                    avatarEmoji = user.avatarEmoji,
                    avatarColor = user.avatarColor,
                    requirePinOnKiosk = user.requirePinOnKiosk,
                    barcodeBypassPin = user.barcodeBypassPin,
                    separateBuyerPdfPacking = user.separateBuyerPdfPacking,
                    nickname = user.nickname
                )
            }
        }

        // Seed default Veggie Unit Types if none exist (e.g. fresh v18 database install)
        try {
            val veggieDao = db.veggieOrderDao()
            if (veggieDao.getAllUnitTypes().isEmpty()) {
                veggieDao.insertOrUpdateUnitTypes(defaultVeggieUnitTypes())
                AppLogger.info(TAG, "Seeded default Veggie Unit Types (kg, Unit, Pack, Bunch).")
            }
            // Ensure any unit type in active use by catalog products is active
            val usedUnitIds = veggieDao.getAllVeggieProducts(includeDeleted = false)
                .flatMap { listOfNotNull(it.unitTypeId, it.deliveryUnitTypeId) }
                .toSet()
            if (usedUnitIds.isNotEmpty()) {
                val allUnits = veggieDao.getAllUnitTypes()
                val unitsToReactivate = allUnits.filter { it.id in usedUnitIds && !it.isActive }
                if (unitsToReactivate.isNotEmpty()) {
                    veggieDao.insertOrUpdateUnitTypes(unitsToReactivate.map { it.copy(isActive = true, updatedAt = System.currentTimeMillis()) })
                    AppLogger.info(TAG, "Reactivated unit types in use by catalog products: ${unitsToReactivate.map { it.name }}")
                }
            }
        } catch (e: Exception) {
            AppLogger.warn(TAG, "Failed to seed or heal default Veggie Unit Types: ${e.message}", e)
        }

        // Seed a default automated local backup routine if no routines currently exist
        try {
            val backupDao = db.backupDao()
            val existingRoutines = backupDao.getAllBackups()
            if (existingRoutines.isEmpty()) {
                val defaultBackupDir = File(System.getProperty("user.home"), ".lojinha/backups")
                if (!defaultBackupDir.exists()) {
                    defaultBackupDir.mkdirs()
                }
                val defaultRoutine = de.joelneumann.lojinha.data.entity.BackupEntity(
                    id = java.util.UUID.randomUUID().toString(),
                    name = "Default Daily Local Backup",
                    isEnabled = true,
                    type = de.joelneumann.lojinha.domain.model.BackupType.LOCAL.name,
                    fileType = de.joelneumann.lojinha.domain.model.BackupFileType.DB.name,
                    writeMode = de.joelneumann.lojinha.domain.model.BackupWriteMode.CREATE_NEW_FILE.name,
                    scheduleConfig = de.joelneumann.lojinha.domain.model.BackupScheduleConfig.Timed(timeOfDay = "02:00"),
                    backupLocationPath = defaultBackupDir.absolutePath,
                    lastBackupTimestamp = null
                )
                backupDao.insertOrUpdateBackup(defaultRoutine)
                AppLogger.info(TAG, "Seeded default automated local backup routine to ${defaultBackupDir.absolutePath}")
            }
        } catch (e: Exception) {
            AppLogger.warn(TAG, "Failed to seed default backup routine: ${e.message}", e)
        }

        // Seed initial stock baseline for existing products that lack stock adjustment records
        try {
            val productDao = db.productDao()
            val productStockAdjustmentDao = db.productStockAdjustmentDao()
            val transactionDao = db.transactionDao()
            val allProducts = productDao.getAllProducts()

            for (product in allProducts) {
                val existingAdjustments = productStockAdjustmentDao.getAdjustmentsByProductId(product.id)
                if (existingAdjustments.isEmpty()) {
                    val transactions = transactionDao.getTransactionsForProduct(product.id)
                    val directCancellations = transactions
                        .filter { it.type == TransactionType.CANCELLATION.name && it.referenceTransactionId != null }
                        .mapNotNull { it.referenceTransactionId }
                        .toSet()

                    val purchases = transactions.filter { it.type == TransactionType.PURCHASE.name }
                    val purchaseIds = purchases.map { it.id }
                    val additionalCancellations = if (purchaseIds.isNotEmpty()) {
                        transactionDao.getTransactionsByReferenceIds(purchaseIds)
                            .filter { it.type == TransactionType.CANCELLATION.name && it.referenceTransactionId != null }
                            .mapNotNull { it.referenceTransactionId }
                            .toSet()
                    } else {
                        emptySet()
                    }
                    val allCancelledTxIds = directCancellations + additionalCancellations

                    val activePurchases = purchases.filter { !allCancelledTxIds.contains(it.id) }
                    val totalPurchased = activePurchases.sumOf { tx ->
                        tx.items.filter { it.productId == product.id }.sumOf { it.quantity }
                    }

                    val corrections = transactions.filter { it.type == TransactionType.CORRECTION.name }
                    var totalCorrectionDelta = 0L
                    for (tx in corrections) {
                        for (item in tx.items.filter { it.productId == product.id }) {
                            val prev = item.previousQuantity ?: continue
                            totalCorrectionDelta += -(item.quantity - prev)
                        }
                    }

                    val initialStock = product.stockQuantity + totalPurchased - totalCorrectionDelta
                    val earliestTxTimestamp = transactions.minOfOrNull { it.timestamp }
                    val initialTimestamp = if (earliestTxTimestamp != null && earliestTxTimestamp > 1000L) {
                        earliestTxTimestamp - 1000L
                    } else {
                        de.joelneumann.lojinha.ui.utils.currentTimeMillis()
                    }

                    val initialAdjustment = ProductStockAdjustmentEntity(
                        id = java.util.UUID.randomUUID().toString(),
                        productId = product.id,
                        timestamp = initialTimestamp,
                        deltaQuantity = initialStock,
                        resultingQuantity = initialStock,
                        note = "SYSNOTE|INITIAL_STOCK"
                    )
                    productStockAdjustmentDao.insertAdjustment(initialAdjustment)
                    AppLogger.info(TAG, "Seeded initial stock baseline for product '${product.name}' (${product.id}): $initialStock (current: ${product.stockQuantity}, purchased: $totalPurchased)")
                }
            }
        } catch (e: Exception) {
            AppLogger.warn(TAG, "Failed to seed initial product stock baselines: ${e.message}", e)
        }
    }
}
