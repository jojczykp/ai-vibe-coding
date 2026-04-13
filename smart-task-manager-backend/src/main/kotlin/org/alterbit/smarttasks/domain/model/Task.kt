package org.alterbit.smarttasks.domain.model

import java.time.Instant
import java.time.LocalDate
import java.util.UUID

enum class TaskStatus { TODO, IN_PROGRESS, DONE, ARCHIVED }
enum class TaskPriority { LOW, MEDIUM, HIGH, CRITICAL }

data class Task(
    val id: UUID,
    val userId: UUID,
    val categoryId: UUID?,
    val title: String,
    val description: String?,
    val status: TaskStatus,
    val priority: TaskPriority,
    val aiPriorityScore: Double?,
    val dueDate: LocalDate?,
    val createdAt: Instant,
    val updatedAt: Instant,
)

