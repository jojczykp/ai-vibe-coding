package org.alterbit.smarttasks.data.repository

import org.alterbit.smarttasks.data.table.UsersTable
import org.alterbit.smarttasks.domain.model.User
import org.alterbit.smarttasks.domain.repository.UserRepository
import org.jetbrains.exposed.sql.*
import org.jetbrains.exposed.sql.SqlExpressionBuilder.eq
import org.jetbrains.exposed.sql.transactions.experimental.newSuspendedTransaction
import java.time.Instant
import java.util.UUID

class ExposedUserRepository : UserRepository {

    override suspend fun findById(id: UUID): User? = newSuspendedTransaction {
        UsersTable.selectAll().where { UsersTable.id eq id }.singleOrNull()?.toUser()
    }

    override suspend fun findByEmail(email: String): User? = newSuspendedTransaction {
        UsersTable.selectAll().where { UsersTable.email eq email }.singleOrNull()?.toUser()
    }

    override suspend fun create(email: String, passwordHash: String, displayName: String): User = newSuspendedTransaction {
        val now = Instant.now()
        val newId = UUID.randomUUID()
        UsersTable.insert {
            it[id] = newId
            it[UsersTable.email] = email
            it[UsersTable.passwordHash] = passwordHash
            it[UsersTable.displayName] = displayName
            it[isActive] = true
            it[createdAt] = now
            it[updatedAt] = now
        }
        UsersTable.selectAll().where { UsersTable.id eq newId }.single().toUser()
    }

    override suspend fun update(id: UUID, displayName: String): User? = newSuspendedTransaction {
        val updated = UsersTable.update({ UsersTable.id eq id }) {
            it[UsersTable.displayName] = displayName
            it[updatedAt] = Instant.now()
        }
        if (updated == 0) null else UsersTable.selectAll().where { UsersTable.id eq id }.single().toUser()
    }

    override suspend fun delete(id: UUID): Boolean = newSuspendedTransaction {
        UsersTable.deleteWhere { UsersTable.id eq id } > 0
    }

    private fun ResultRow.toUser() = User(
        id = this[UsersTable.id],
        email = this[UsersTable.email],
        passwordHash = this[UsersTable.passwordHash],
        displayName = this[UsersTable.displayName],
        isActive = this[UsersTable.isActive],
        createdAt = this[UsersTable.createdAt],
        updatedAt = this[UsersTable.updatedAt],
    )
}

