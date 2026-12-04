package de.joelneumann.lojinha.domain.repository

import de.joelneumann.lojinha.domain.model.DiningHallMasterItem
import kotlinx.coroutines.flow.Flow

interface DiningHallMasterRepository {
    fun getItemsFlow(): Flow<List<DiningHallMasterItem>>
    suspend fun getAllItems(): List<DiningHallMasterItem>
    suspend fun addOrUpdateItem(item: DiningHallMasterItem)
    suspend fun updateItem(item: DiningHallMasterItem)
    suspend fun updateItemsOrder(items: List<DiningHallMasterItem>)
    suspend fun deleteItem(id: String)
}
