package org.alterbit.smarttasks.data.repository

import org.alterbit.smarttasks.data.table.TasksTable
import org.alterbit.smarttasks.domain.model.Task
import org.alterbit.smarttasks.domain.model.TaskPriority
import org.alterbit.smarttasks.domain.model.TaskStatus
import org.alterbit.smarttasks.domain.repository.*
import org.jetbrains.exposed.sql.*
import org.jetbrains.exposed.sql.SqlExpressionBuilder.eq
import org.jetbrains.exposed.sql.transactions.experimental.newSuspendedTransaction
import java.time.Instant
import java.time.LocalDate
import java.util.UUID

class ExposedTaskRepository : TaskRepository {

    override suspend fun findAll(
        userId: UUID, filter: TaskFilter, sort: TaskSort, pageRequest: PageRequest,
    ): Page<Task> = newSuspendedTransaction {
        var query = TasksTable.selectAll().where { TasksTable.userId eq userId }

        filter.status?.let { query = query.andWhere { TasksTable.status eq it } }
        filter.categoryId?.let { query = query.andWhere { TasksTable.categoryId eq it } }
        filter.dueBefore?.let { query = query.andWhere { TasksTable.dueDate lessEq it } }
        filter.dueAfter?.let { query = query.andWhere { TasksTable.dueDate greaterEq it } }
        filter.hasAiScore?.let {
            query = if (it) query.andWhere { TasksTable.aiPriorityScore.isNotNull() }
            else query.andWhere { TasksTable.aiPriorityScore.isNull() }
        }

        val total = query.count()

        val sortColumn: Expression<*> = when (sort.field) {
            TaskSortField.CREATED_AT -> TasksTable.createdAt
            TaskSortField.DUE_DATE -> TasksTable.dueDate
            TaskSortField.AI_PRIORITY_SCORE -> TasksTable.aiPriorityScore
            TaskSortField.PRIORITY -> TasksTable.priority
        }
        val sortOrder = if (sort.ascending) SortOrder.ASC_NULLS_LAST else SortOrder.DESC_NULLS_LAST
        query = query.orderBy(sortColumn, sortOrder)

        val offset = ((pageRequest.page - 1) * pageRequest.limit).toLong()
        val data = query.limit(pageRequest.limit).offset(offset).map { it.toTask() }

        Page(data = data, page = pageRequest.page, limit = pageRequest.limit, total = total)
    }

    override suspend fun findById(id: UUID, userId: UUID): Task? = newSuspendedTransaction {
        TasksTable.selectAll()
            .where { (TasksTable.id eq id) and (TasksTable.userId eq userId) }
            .singleOrNull()?.toTask()
    }

    override suspend fun findAllNonArchived(userId: UUID): List<Task> = newSuspendedTransaction {
        TasksTable.selectAll()
            .where { (TasksTable.userId eq userId) and (TasksTable.status neq TaskStatus.ARCHIVED) }
            .map { it.toTask() }
    }

    override suspend fun create(
        userId: UUID, categoryId: UUID?, title: String, description: String?,
        priority: TaskPriority, dueDate: LocalDate?,
    ): Task = newSuspendedTransaction {
        val now = Instant.now()
        val newId = UUID.randomUUID()
        TasksTable.insert {
            it[TasksTable.id] = newId
            it[TasksTable.userId] = userId
            it[TasksTable.categoryId] = categoryId
            it[TasksTable.title] = title
            it[TasksTable.description] = description
            it[status] = TaskStatus.TODO
            it[TasksTable.priority] = priority
            it[TasksTable.dueDate] = dueDate
            it[createdAt] = now
            it[updatedAt] = now
        }
        TasksTable.selectAll().where { TasksTable.id eq newId }.single().toTask()
    }

    override suspend fun update(
        id: UUID, userId: UUID, categoryId: UUID?, title: String?, description: String?,
        status: TaskStatus?, priority: TaskPriority?, dueDate: LocalDate?,
    ): Task? = newSuspendedTransaction {
        val updated = TasksTable.update({ (TasksTable.id eq id) and (TasksTable.userId eq userId) }) {
            categoryId?.let { v -> it[TasksTable.categoryId] = v }
            title?.let { v -> it[TasksTable.title] = v }
            description?.let { v -> it[TasksTable.description] = v }
            status?.let { v -> it[TasksTable.status] = v }
            priority?.let { v -> it[TasksTable.priority] = v }
            dueDate?.let { v -> it[TasksTable.dueDate] = v }
            it[updatedAt] = Instant.now()
        }
        if (updated == 0) null else TasksTable.selectAll().where { TasksTable.id eq id }.single().toTask()
    }

    override suspend fun updateAiScore(id: UUID, userId: UUID, score: Double): Boolean = newSuspendedTransaction {
        TasksTable.update({ (TasksTable.id eq id) and (TasksTable.userId eq userId) }) {
            it[aiPriorityScore] = score
            it[updatedAt] = Instant.now()
        } > 0
    }

    override suspend fun delete(id: UUID, userId: UUID): Boolean = newSuspendedTransaction {
        TasksTable.deleteWhere { (TasksTable.id eq id) and (TasksTable.userId eq userId) } > 0
    }

    private fun ResultRow.toTask() = Task(
        id = this[TasksTable.id],
        userId = this[TasksTable.userId],
        categoryId = this[TasksTable.categoryId],
        title = this[TasksTable.title],
        description = this[TasksTable.description],
        status = this[TasksTable.status],
        priority = this[TasksTable.priority],
        aiPriorityScore = this[TasksTable.aiPriorityScore],
        dueDate = this[TasksTable.dueDate],
        createdAt = this[TasksTable.createdAt],
        updatedAt = this[TasksTable.updatedAt],
    )
}
