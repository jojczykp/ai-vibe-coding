package org.alterbit.smarttasks.dto

import kotlinx.serialization.Serializable

@Serializable
data class CategoryResponse(
    val id: String,
    val name: String,
    val colorHex: String?,
    val createdAt: String,
)

@Serializable
data class CategoryListResponse(val data: List<CategoryResponse>, val total: Long)

@Serializable
data class CreateCategoryRequest(val name: String, val colorHex: String? = null)

@Serializable
data class UpdateCategoryRequest(val name: String, val colorHex: String? = null)
