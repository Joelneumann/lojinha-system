package de.joelneumann.lojinha.data.repository

import de.joelneumann.lojinha.data.dao.DiningHallMasterItemDao
import de.joelneumann.lojinha.data.entity.DiningHallMasterItemEntity
import de.joelneumann.lojinha.domain.model.DiningHallMasterItem
import de.joelneumann.lojinha.domain.repository.DiningHallMasterRepository
import de.joelneumann.lojinha.util.AppLogger
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.UUID

class RoomDiningHallMasterRepositoryImpl(
    private val dao: DiningHallMasterItemDao,
    private val onDataChanged: (() -> Unit)? = null
) : DiningHallMasterRepository {

    private companion object {
        const val TAG = "RoomDiningHallMasterRepository"
    }

    private val writeMutex = Mutex()

    override fun getItemsFlow(): Flow<List<DiningHallMasterItem>> {
        return dao.getAllItemsFlow().map { entities ->
            entities.map { it.toDomain() }
        }
    }

    override suspend fun getAllItems(): List<DiningHallMasterItem> {
        return dao.getAllItems().map { it.toDomain() }
    }

    override suspend fun addOrUpdateItem(item: DiningHallMasterItem) {
        writeMutex.withLock {
            val all = dao.getAllItems()
            val trimmedName = item.name.trim()
            val trimmedQty = item.defaultQuantity.trim().ifBlank { "1" }
            val cleanCategory = item.category?.trim()?.ifBlank { null }
            val existing = item.id.takeIf { it.isNotBlank() }?.let { id -> all.find { it.id == id } }
                ?: item.productId?.let { pid -> all.find { it.productId == pid } }
                ?: all.find { it.productId == null && it.name.equals(trimmedName, ignoreCase = true) }

            if (existing != null) {
                val updated = existing.copy(
                    productId = existing.productId ?: item.productId,
                    name = trimmedName,
                    defaultQuantity = trimmedQty,
                    category = cleanCategory ?: existing.category,
                    estimatedPriceCents = item.estimatedPriceCents ?: existing.estimatedPriceCents
                )
                dao.updateItem(updated)
            } else {
                val nextOrder = (all.maxOfOrNull { it.sortOrder } ?: -1) + 1
                val newEntity = DiningHallMasterItemEntity(
                    id = if (item.id.isBlank()) UUID.randomUUID().toString() else item.id,
                    productId = item.productId,
                    name = trimmedName,
                    defaultQuantity = trimmedQty,
                    category = cleanCategory,
                    estimatedPriceCents = item.estimatedPriceCents,
                    sortOrder = nextOrder,
                    createdAt = if (item.createdAt <= 0L) System.currentTimeMillis() else item.createdAt
                )
                dao.insertItem(newEntity)
            }
            onDataChanged?.invoke()
        }
    }

    override suspend fun updateItem(item: DiningHallMasterItem) {
        writeMutex.withLock {
            val all = dao.getAllItems()
            val existing = all.find { it.id == item.id } ?: run {
                AppLogger.warn(TAG, "Skipping updateItem: master item '${item.id}' not found")
                return@withLock
            }
            val updated = existing.copy(
                name = item.name.trim(),
                defaultQuantity = item.defaultQuantity.trim().ifBlank { "1" },
                category = item.category?.trim()?.ifBlank { null },
                estimatedPriceCents = item.estimatedPriceCents
            )
            dao.updateItem(updated)
            onDataChanged?.invoke()
        }
    }

    override suspend fun updateItemsOrder(items: List<DiningHallMasterItem>) {
        writeMutex.withLock {
            val existingMap = dao.getAllItems().associateBy { it.id }
            val updated = items.mapIndexedNotNull { index, item ->
                existingMap[item.id]?.copy(sortOrder = index)
            }
            if (updated.isNotEmpty()) {
                dao.updateItems(updated)
                onDataChanged?.invoke()
            }
        }
    }

    override suspend fun deleteItem(id: String) {
        writeMutex.withLock {
            dao.deleteItemById(id)
            onDataChanged?.invoke()
        }
    }
}
