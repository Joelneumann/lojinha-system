package de.joelneumann.lojinha.domain.model

import kotlinx.serialization.Serializable

@Serializable
data class DiningHallCategory(
    val id: String = "",
    val name: String,
    val sortOrder: Int = 0,
    val createdAt: Long = 0L
)
