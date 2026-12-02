package de.joelneumann.lojinha.data.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import de.joelneumann.lojinha.domain.model.DiningHallCategory

@Entity(
    tableName = "dining_hall_categories",
    indices = [
        Index(value = ["sortOrder"])
    ]
)
data class DiningHallCategoryEntity(
    @PrimaryKey val id: String,
    val name: String,
    val sortOrder: Int,
    val createdAt: Long
) {
    fun toDomain(): DiningHallCategory = DiningHallCategory(
        id = id,
        name = name,
        sortOrder = sortOrder,
        createdAt = createdAt
    )

    companion object {
        fun fromDomain(category: DiningHallCategory): DiningHallCategoryEntity = DiningHallCategoryEntity(
            id = category.id,
            name = category.name.trim(),
            sortOrder = category.sortOrder,
            createdAt = category.createdAt
        )
    }
}
