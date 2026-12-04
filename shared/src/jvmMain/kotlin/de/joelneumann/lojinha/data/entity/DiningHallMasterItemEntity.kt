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
    val name: String,
    val category: String? = null,
    val sortOrder: Int,
    val createdAt: Long
) {
    fun toDomain(): DiningHallMasterItem = DiningHallMasterItem(
        id = id,
        name = name,
        category = category,
        sortOrder = sortOrder,
        createdAt = createdAt
    )

    companion object {
        fun fromDomain(item: DiningHallMasterItem): DiningHallMasterItemEntity = DiningHallMasterItemEntity(
            id = item.id,
            name = item.name,
            category = item.category?.trim()?.ifBlank { null },
            sortOrder = item.sortOrder,
            createdAt = item.createdAt
        )
    }
}
