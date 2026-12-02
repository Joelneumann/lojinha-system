package de.joelneumann.lojinha.data.repository

import de.joelneumann.lojinha.data.dao.DiningHallCategoryDao
import de.joelneumann.lojinha.data.entity.DiningHallCategoryEntity
import de.joelneumann.lojinha.domain.model.DiningHallCategory
import de.joelneumann.lojinha.domain.repository.DiningHallCategoryRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.UUID

class RoomDiningHallCategoryRepositoryImpl(
    private val dao: DiningHallCategoryDao,
    private val onDataChanged: (() -> Unit)? = null
) : DiningHallCategoryRepository {

    private val writeMutex = Mutex()

    override fun getCategoriesFlow(): Flow<List<DiningHallCategory>> {
        return dao.getAllCategoriesFlow().map { entities ->
            entities.map { it.toDomain() }
        }
    }

    override suspend fun getAllCategories(): List<DiningHallCategory> {
        return dao.getAllCategories().map { it.toDomain() }
    }

    override suspend fun addCategory(category: DiningHallCategory) {
        writeMutex.withLock {
            val cleanName = category.name.trim()
            if (cleanName.isBlank()) return@withLock
            val all = dao.getAllCategories()
            val existing = all.find { it.name.equals(cleanName, ignoreCase = true) }
            if (existing != null) return@withLock
            val nextOrder = (all.maxOfOrNull { it.sortOrder } ?: -1) + 1
            val entity = DiningHallCategoryEntity(
                id = if (category.id.isBlank()) UUID.randomUUID().toString() else category.id,
                name = cleanName,
                sortOrder = nextOrder,
                createdAt = if (category.createdAt <= 0L) System.currentTimeMillis() else category.createdAt
            )
            dao.insertCategory(entity)
            onDataChanged?.invoke()
        }
    }

    override suspend fun renameCategory(id: String, newName: String) {
        writeMutex.withLock {
            val cleanNew = newName.trim()
            if (cleanNew.isBlank()) return@withLock
            val all = dao.getAllCategories()
            val existing = all.find { it.id == id } ?: return@withLock
            val conflict = all.find { it.id != id && it.name.equals(cleanNew, ignoreCase = true) }
            if (conflict != null) return@withLock
            val oldName = existing.name
            dao.updateCategory(existing.copy(name = cleanNew))
            if (!oldName.equals(cleanNew, ignoreCase = false)) {
                dao.renameCategoryInMasterItems(oldName, cleanNew)
                dao.renameCategoryInShoppingItems(oldName, cleanNew)
            }
            onDataChanged?.invoke()
        }
    }

    override suspend fun updateCategoriesOrder(categories: List<DiningHallCategory>) {
        writeMutex.withLock {
            val existingMap = dao.getAllCategories().associateBy { it.id }
            val updated = categories.mapIndexedNotNull { index, cat ->
                existingMap[cat.id]?.copy(sortOrder = index)
            }
            if (updated.isNotEmpty()) {
                dao.updateCategories(updated)
                onDataChanged?.invoke()
            }
        }
    }

    override suspend fun deleteCategory(id: String) {
        writeMutex.withLock {
            val existing = dao.getAllCategories().find { it.id == id } ?: return@withLock
            dao.deleteCategoryById(id)
            dao.clearCategoryInMasterItems(existing.name)
            dao.clearCategoryInShoppingItems(existing.name)
            onDataChanged?.invoke()
        }
    }
}
