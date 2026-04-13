package org.alterbit.smarttasks.data.repository

import org.alterbit.smarttasks.data.table.CategoriesTable
import org.alterbit.smarttasks.domain.model.TaskCategory
import org.alterbit.smarttasks.domain.repository.CategoryRepository
import org.jetbrains.exposed.sql.*
import org.jetbrains.exposed.sql.SqlExpressionBuilder.eq
import org.jetbrains.exposed.sql.transactions.experimental.newSuspendedTransaction
import java.time.Instant
import java.util.UUID

class ExposedCategoryRepository : CategoryRepository {

    override suspend fun findAllByUserId(userId: UUID): List<TaskCategory> = newSuspendedTransaction {
        CategoriesTable.selectAll()
            .where { CategoriesTable.userId eq userId }
            .orderBy(CategoriesTable.name, SortOrder.ASC)
            .map { it.toCategory() }
    }

    override suspend fun findById(id: UUID, userId: UUID): TaskCategory? = newSuspendedTransaction {
        CategoriesTable.selectAll()
            .where { (CategoriesTable.id eq id) and (CategoriesTable.userId eq userId) }
            .singleOrNull()?.toCategory()
    }

    override suspend fun create(userId: UUID, name: String, colorHex: String?): TaskCategory = newSuspendedTransaction {
        val now = Instant.now()
        val newId = UUID.randomUUID()
        CategoriesTable.insert {
            it[CategoriesTable.id] = newId
            it[CategoriesTable.userId] = userId
            it[CategoriesTable.name] = name
            it[CategoriesTable.colorHex] = colorHex
            it[createdAt] = now
        }
        CategoriesTable.selectAll().where { CategoriesTable.id eq newId }.single().toCategory()
    }

    override suspend fun update(id: UUID, userId: UUID, name: String, colorHex: String?): TaskCategory? = newSuspendedTransaction {
        val updated = CategoriesTable.update({ (CategoriesTable.id eq id) and (CategoriesTable.userId eq userId) }) {
            it[CategoriesTable.name] = name
            it[CategoriesTable.colorHex] = colorHex
        }
        if (updated == 0) null else CategoriesTable.selectAll().where { CategoriesTable.id eq id }.single().toCategory()
    }

    override suspend fun delete(id: UUID, userId: UUID): Boolean = newSuspendedTransaction {
        CategoriesTable.deleteWhere { (CategoriesTable.id eq id) and (CategoriesTable.userId eq userId) } > 0
    }

    override suspend fun existsByNameAndUserId(name: String, userId: UUID, excludeId: UUID?): Boolean = newSuspendedTransaction {
        var query = CategoriesTable.selectAll()
            .where { (CategoriesTable.name eq name) and (CategoriesTable.userId eq userId) }
        if (excludeId != null) {
            query = query.andWhere { CategoriesTable.id neq excludeId }
        }
        query.count() > 0
    }

    private fun ResultRow.toCategory() = TaskCategory(
        id = this[CategoriesTable.id],
        userId = this[CategoriesTable.userId],
        name = this[CategoriesTable.name],
        colorHex = this[CategoriesTable.colorHex],
        createdAt = this[CategoriesTable.createdAt],
    )
}

