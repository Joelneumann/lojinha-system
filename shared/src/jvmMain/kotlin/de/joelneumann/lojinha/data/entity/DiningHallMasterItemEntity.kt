package de.joelneumann.lojinha.data.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import de.joelneumann.lojinha.domain.model.DiningHallMasterItem

@Entity(
    tableName = "dining_hall_master_items",
    indices = [
        Index(value = ["sortOrder"])
    ]
)
data class DiningHallMasterItemEntity(
    @PrimaryKey val id: String,
    val productId: String?,
    val name: String,
    val defaultQuantity: String,
    val category: String? = null,
    val estimatedPriceCents: Long? = null,
    val sortOrder: Int,
    val createdAt: Long
) {
    fun toDomain(): DiningHallMasterItem = DiningHallMasterItem(
        id = id,
        productId = productId,
        name = name,
        defaultQuantity = defaultQuantity,
        category = category,
        estimatedPriceCents = estimatedPriceCents,
        sortOrder = sortOrder,
        createdAt = createdAt
    )

    companion object {
        fun fromDomain(item: DiningHallMasterItem): DiningHallMasterItemEntity = DiningHallMasterItemEntity(
            id = item.id,
            productId = item.productId,
            name = item.name,
            defaultQuantity = item.defaultQuantity,
            category = item.category?.trim()?.ifBlank { null },
            estimatedPriceCents = item.estimatedPriceCents,
            sortOrder = item.sortOrder,
            createdAt = item.createdAt
        )
    }
}
