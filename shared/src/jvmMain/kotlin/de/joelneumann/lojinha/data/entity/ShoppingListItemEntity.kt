package de.joelneumann.lojinha.data.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import de.joelneumann.lojinha.domain.model.ShoppingListItem
import de.joelneumann.lojinha.domain.model.ShoppingListSource

@Entity(
    tableName = "shopping_list_items",
    indices = [
        Index(value = ["sortOrder"])
    ]
)
data class ShoppingListItemEntity(
    @PrimaryKey val id: String,
    val productId: String?,
    val name: String,
    val quantity: String,
    @ColumnInfo(defaultValue = "'LOJINHA'") val source: String = ShoppingListSource.LOJINHA.name,
    @ColumnInfo(defaultValue = "NULL") val category: String? = null,
    @ColumnInfo(defaultValue = "NULL") val estimatedPriceCents: Long? = null,
    val sortOrder: Int,
    val createdAt: Long,
    val lastExportedName: String?,
    val lastExportedQuantity: String?,
    val isConfirmedForCurrentExport: Boolean
) {
    fun toDomain(): ShoppingListItem {
        val parsedSource = runCatching { ShoppingListSource.valueOf(source) }.getOrDefault(ShoppingListSource.LOJINHA)
        return ShoppingListItem(
            id = id,
            productId = productId,
            name = name,
            quantity = quantity,
            source = parsedSource,
            category = category,
            estimatedPriceCents = estimatedPriceCents,
            sortOrder = sortOrder,
            createdAt = createdAt,
            lastExportedName = lastExportedName,
            lastExportedQuantity = lastExportedQuantity,
            isConfirmedForCurrentExport = isConfirmedForCurrentExport
        )
    }

    companion object {
        fun fromDomain(item: ShoppingListItem): ShoppingListItemEntity = ShoppingListItemEntity(
            id = item.id,
            productId = item.productId,
            name = item.name,
            quantity = item.quantity,
            source = item.source.name,
            category = item.category?.trim()?.ifBlank { null },
            estimatedPriceCents = item.estimatedPriceCents,
            sortOrder = item.sortOrder,
            createdAt = item.createdAt,
            lastExportedName = item.lastExportedName,
            lastExportedQuantity = item.lastExportedQuantity,
            isConfirmedForCurrentExport = item.isConfirmedForCurrentExport
        )
    }
}
