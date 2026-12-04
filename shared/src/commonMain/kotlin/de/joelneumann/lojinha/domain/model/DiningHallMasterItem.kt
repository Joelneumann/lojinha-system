package de.joelneumann.lojinha.domain.model

import kotlinx.serialization.Serializable

@Serializable
data class DiningHallMasterItem(
    val id: String = "",
    val name: String,
    val category: String? = null,
    val sortOrder: Int = 0,
    val createdAt: Long = 0L
)
