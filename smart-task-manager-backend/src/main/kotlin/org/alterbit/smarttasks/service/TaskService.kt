package org.alterbit.smarttasks.service

import org.alterbit.smarttasks.domain.exception.CategoryNotOwnedException
import org.alterbit.smarttasks.domain.exception.InvalidInputException
import org.alterbit.smarttasks.domain.model.Task
import org.alterbit.smarttasks.domain.model.TaskPriority
import org.alterbit.smarttasks.domain.model.TaskStatus
import org.alterbit.smarttasks.domain.repository.*
import java.time.LocalDate
import java.util.UUID

private const val MAX_TASK_TITLE_LENGTH = 255

class TaskService(
    private val taskRepository: TaskRepository,
    private val categoryRepository: CategoryRepository,
) {

    suspend fun list(userId: UUID, filter: TaskFilter, sort: TaskSort, pageRequest: PageRequest): Page<Task> =
        taskRepository.findAll(userId, filter, sort, pageRequest)

    suspend fun getById(id: UUID, userId: UUID): Task? =
        taskRepository.findById(id, userId)

    suspend fun create(
        userId: UUID,
        title: String,
        description: String?,
        priority: TaskPriority,
        categoryId: UUID?,
        dueDate: LocalDate?,
    ): Task {
        if (title.isBlank()) throw InvalidInputException("Task title must not be blank")
        if (title.length > MAX_TASK_TITLE_LENGTH) {
            throw InvalidInputException("Task title must not exceed $MAX_TASK_TITLE_LENGTH characters")
        }
        if (categoryId != null) {
            if (categoryRepository.findById(categoryId, userId) == null) {
                throw CategoryNotOwnedException("Category not found or not owned by user")
            }
        }
        return taskRepository.create(userId, categoryId, title, description, priority, dueDate)
    }

    suspend fun update(
        id: UUID,
        userId: UUID,
        title: String?,
        description: String?,
        status: TaskStatus?,
        priority: TaskPriority?,
        categoryId: UUID?,
        dueDate: LocalDate?,
    ): Task? {
        if (title != null) {
            if (title.isBlank()) throw InvalidInputException("Task title must not be blank")
            if (title.length > MAX_TASK_TITLE_LENGTH) {
                throw InvalidInputException("Task title must not exceed $MAX_TASK_TITLE_LENGTH characters")
            }
        }
        return taskRepository.update(id, userId, categoryId, title, description, status, priority, dueDate)
    }

    suspend fun delete(id: UUID, userId: UUID): Boolean =
        taskRepository.delete(id, userId)

    suspend fun findAllNonArchived(userId: UUID): List<Task> =
        taskRepository.findAllNonArchived(userId)
}

