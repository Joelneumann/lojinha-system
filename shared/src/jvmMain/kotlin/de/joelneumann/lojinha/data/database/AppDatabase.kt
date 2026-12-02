package de.joelneumann.lojinha.data.database

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import de.joelneumann.lojinha.data.dao.*
import de.joelneumann.lojinha.data.entity.*

@Database(
    entities = [
        UserEntity::class, 
        ProductEntity::class, 
        TransactionEntity::class, 
        SettingsEntity::class, 
        BackupEntity::class,
        BillingListEntity::class,
        BillingListUserEntity::class,
        AdminNoteEntity::class,
        ProductStockAdjustmentEntity::class,
        ShoppingListItemEntity::class,
        DiningHallMasterItemEntity::class,
        DiningHallCategoryEntity::class,
        VeggieUnitTypeEntity::class,
        VeggieProductEntity::class,
        VeggieOrderRoundEntity::class,
        VeggieRoundProductSettlementEntity::class,
        VeggieOrderEntryEntity::class,
        VeggieUserFavoriteEntity::class
    ],
    version = 25,
    exportSchema = true
)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun userDao(): UserDao
    abstract fun productDao(): ProductDao
    abstract fun transactionDao(): TransactionDao
    abstract fun settingsDao(): SettingsDao
    abstract fun backupDao(): BackupDao
    abstract fun billingListDao(): BillingListDao
    abstract fun adminNoteDao(): AdminNoteDao
    abstract fun productStockAdjustmentDao(): ProductStockAdjustmentDao
    abstract fun shoppingListItemDao(): ShoppingListItemDao
    abstract fun diningHallMasterItemDao(): DiningHallMasterItemDao
    abstract fun diningHallCategoryDao(): DiningHallCategoryDao
    abstract fun veggieOrderDao(): VeggieOrderDao
}
