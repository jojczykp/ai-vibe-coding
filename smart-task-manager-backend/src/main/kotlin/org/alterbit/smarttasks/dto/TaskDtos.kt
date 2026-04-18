package org.alterbit.smarttasks.dto

import kotlinx.serialization.Serializable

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
