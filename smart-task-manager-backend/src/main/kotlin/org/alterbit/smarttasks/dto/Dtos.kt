package org.alterbit.smarttasks.dto

import kotlinx.serialization.Serializable

// ---- Auth ----

@Serializable
data class RegisterRequest(val email: String, val password: String, val displayName: String)

@Serializable
data class LoginRequest(val email: String, val password: String)

@Serializable
data class LoginResponse(val token: String, val expiresAt: String)

// ---- Users ----

@Serializable
data class UserResponse(
    val id: String,
    val email: String,
    val displayName: String,
    val isActive: Boolean,
    val createdAt: String,
    val updatedAt: String,
)

@Serializable
data class UpdateUserRequest(val displayName: String)

// ---- Categories ----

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

// ---- Tasks ----

@Serializable
data class TaskResponse(
    val id: String,
    val title: String,
    val description: String?,
    val status: String,
    val priority: String,
    val aiPriorityScore: Double?,
    val categoryId: String?,
    val dueDate: String?,
    val createdAt: String,
    val updatedAt: String,
)

@Serializable
data class TaskListResponse(
    val data: List<TaskResponse>,
    val page: Int,
    val limit: Int,
    val total: Long,
)

@Serializable
data class CreateTaskRequest(
    val title: String,
    val description: String? = null,
    val priority: String = "MEDIUM",
    val categoryId: String? = null,
    val dueDate: String? = null,
)

@Serializable
data class UpdateTaskRequest(
    val title: String? = null,
    val description: String? = null,
    val status: String? = null,
    val priority: String? = null,
    val categoryId: String? = null,
    val dueDate: String? = null,
)

@Serializable
data class PrioritizeResponse(val message: String, val taskId: String)

@Serializable
data class PrioritizeAllResponse(val message: String, val taskCount: Int)

// ---- Health ----

@Serializable
data class HealthResponse(val status: String)

@Serializable
data class ReadyResponse(val status: String, val database: String)

// ---- Error ----

@Serializable
data class ErrorResponse(val error: String, val message: String, val timestamp: String)

