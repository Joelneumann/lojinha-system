package de.joelneumann.lojinha.data.dao

import androidx.room.*
import de.joelneumann.lojinha.data.entity.DiningHallMasterItemEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface DiningHallMasterItemDao {
    @Query("SELECT * FROM dining_hall_master_items ORDER BY sortOrder ASC, createdAt ASC")
    fun getAllItemsFlow(): Flow<List<DiningHallMasterItemEntity>>

    @Query("SELECT * FROM dining_hall_master_items ORDER BY sortOrder ASC, createdAt ASC")
    suspend fun getAllItems(): List<DiningHallMasterItemEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertItem(item: DiningHallMasterItemEntity)

    @Update
    suspend fun updateItem(item: DiningHallMasterItemEntity)

    @Update
    suspend fun updateItems(items: List<DiningHallMasterItemEntity>)

    @Query("DELETE FROM dining_hall_master_items WHERE id = :id")
    suspend fun deleteItemById(id: String)

    @Query("DELETE FROM dining_hall_master_items")
    suspend fun deleteAllItems()
}
