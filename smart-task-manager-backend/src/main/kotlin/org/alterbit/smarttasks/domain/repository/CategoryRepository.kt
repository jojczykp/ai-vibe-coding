package org.alterbit.smarttasks.domain.repository

import org.alterbit.smarttasks.domain.model.TaskCategory
import java.util.UUID

interface CategoryRepository {
    suspend fun findAllByUserId(userId: UUID): List<TaskCategory>
    suspend fun findById(id: UUID, userId: UUID): TaskCategory?
    suspend fun create(userId: UUID, name: String, colorHex: String?): TaskCategory
    suspend fun update(id: UUID, userId: UUID, name: String, colorHex: String?): TaskCategory?
    suspend fun delete(id: UUID, userId: UUID): Boolean
    suspend fun existsByNameAndUserId(name: String, userId: UUID, excludeId: UUID? = null): Boolean
}

