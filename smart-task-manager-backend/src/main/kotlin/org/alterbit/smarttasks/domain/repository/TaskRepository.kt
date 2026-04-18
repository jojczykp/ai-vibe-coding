package org.alterbit.smarttasks.domain.repository

import org.alterbit.smarttasks.domain.model.Task
import org.alterbit.smarttasks.domain.model.TaskPriority
import org.alterbit.smarttasks.domain.model.TaskStatus
import java.time.LocalDate
import java.util.UUID

data class TaskFilter(
    val status: TaskStatus? = null,
    val categoryId: UUID? = null,
    val dueBefore: LocalDate? = null,
    val dueAfter: LocalDate? = null,
    val hasAiScore: Boolean? = null,
)

data class TaskSort(
    val field: TaskSortField = TaskSortField.CREATED_AT,
    val ascending: Boolean = false,
)

enum class TaskSortField { CREATED_AT, DUE_DATE, AI_PRIORITY_SCORE, PRIORITY }

data class PageRequest(val page: Int = 1, val limit: Int = 20)
data class Page<T>(val data: List<T>, val page: Int, val limit: Int, val total: Long)

interface TaskRepository {
    suspend fun findAll(userId: UUID, filter: TaskFilter, sort: TaskSort, pageRequest: PageRequest): Page<Task>
    suspend fun findById(id: UUID, userId: UUID): Task?
    suspend fun findAllNonArchived(userId: UUID): List<Task>
    suspend fun create(
        userId: UUID, categoryId: UUID?, title: String, description: String?,
        priority: TaskPriority, dueDate: LocalDate?,
    ): Task
    suspend fun update(
        id: UUID, userId: UUID, categoryId: UUID?, title: String?, description: String?,
        status: TaskStatus?, priority: TaskPriority?, dueDate: LocalDate?,
    ): Task?
    suspend fun updateAiScore(id: UUID, userId: UUID, score: Double): Boolean
    suspend fun delete(id: UUID, userId: UUID): Boolean
}

