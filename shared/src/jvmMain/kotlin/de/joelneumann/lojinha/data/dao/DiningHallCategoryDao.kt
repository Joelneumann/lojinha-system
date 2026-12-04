package de.joelneumann.lojinha.data.dao

import androidx.room.*
import de.joelneumann.lojinha.data.entity.DiningHallCategoryEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface DiningHallCategoryDao {
    @Query("SELECT * FROM dining_hall_categories ORDER BY sortOrder ASC, createdAt ASC")
    fun getAllCategoriesFlow(): Flow<List<DiningHallCategoryEntity>>

    @Query("SELECT * FROM dining_hall_categories ORDER BY sortOrder ASC, createdAt ASC")
    suspend fun getAllCategories(): List<DiningHallCategoryEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCategory(category: DiningHallCategoryEntity)

    @Update
    suspend fun updateCategory(category: DiningHallCategoryEntity)

    @Update
    suspend fun updateCategories(categories: List<DiningHallCategoryEntity>)

    @Query("DELETE FROM dining_hall_categories WHERE id = :id")
    suspend fun deleteCategoryById(id: String)

    @Query("UPDATE dining_hall_master_items SET category = :newName WHERE LOWER(TRIM(category)) = LOWER(TRIM(:oldName))")
    suspend fun renameCategoryInMasterItems(oldName: String, newName: String)

    @Query("UPDATE shopping_list_items SET category = :newName WHERE source = 'DINING_HALL' AND LOWER(TRIM(category)) = LOWER(TRIM(:oldName))")
    suspend fun renameCategoryInShoppingItems(oldName: String, newName: String)

    @Query("UPDATE dining_hall_master_items SET category = NULL WHERE LOWER(TRIM(category)) = LOWER(TRIM(:categoryName))")
    suspend fun clearCategoryInMasterItems(categoryName: String)

    @Query("UPDATE shopping_list_items SET category = NULL WHERE source = 'DINING_HALL' AND LOWER(TRIM(category)) = LOWER(TRIM(:categoryName))")
    suspend fun clearCategoryInShoppingItems(categoryName: String)

    @Query("DELETE FROM dining_hall_categories")
    suspend fun deleteAllCategories()

    @Transaction
    suspend fun renameCategoryAtomically(
        updatedCategory: DiningHallCategoryEntity,
        oldName: String,
        newName: String
    ) {
        updateCategory(updatedCategory)
        if (!oldName.equals(newName, ignoreCase = false)) {
            renameCategoryInMasterItems(oldName, newName)
            renameCategoryInShoppingItems(oldName, newName)
        }
    }

    @Transaction
    suspend fun deleteCategoryAtomically(id: String, categoryName: String) {
        deleteCategoryById(id)
        clearCategoryInMasterItems(categoryName)
        clearCategoryInShoppingItems(categoryName)
    }
}
