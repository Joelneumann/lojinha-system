package de.joelneumann.lojinha.domain.repository

import de.joelneumann.lojinha.domain.model.DiningHallCategory
import kotlinx.coroutines.flow.Flow

interface DiningHallCategoryRepository {
    fun getCategoriesFlow(): Flow<List<DiningHallCategory>>
    suspend fun getAllCategories(): List<DiningHallCategory>
    suspend fun addCategory(category: DiningHallCategory)
    suspend fun renameCategory(id: String, newName: String)
    suspend fun updateCategoriesOrder(categories: List<DiningHallCategory>)
    suspend fun deleteCategory(id: String)
}
