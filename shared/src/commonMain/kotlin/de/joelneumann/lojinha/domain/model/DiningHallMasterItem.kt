package de.joelneumann.lojinha.domain.model

import kotlinx.serialization.Serializable

@Serializable
data class DiningHallMasterItem(
    val id: String = "",
    val productId: String? = null,
    val name: String,
    val defaultQuantity: String = "1",
    val category: String? = null,
    val estimatedPriceCents: Long? = null,
    val sortOrder: Int = 0,
    val createdAt: Long = 0L
)
