package org.alterbit.smarttasks.domain.repository

import org.alterbit.smarttasks.domain.model.User
import java.util.UUID

interface UserRepository {
    suspend fun findById(id: UUID): User?
    suspend fun findByEmail(email: String): User?
    suspend fun create(email: String, passwordHash: String, displayName: String): User
    suspend fun update(id: UUID, displayName: String): User?
    suspend fun delete(id: UUID): Boolean
}

