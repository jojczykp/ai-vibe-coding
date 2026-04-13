package org.alterbit.smarttasks.service

import org.alterbit.smarttasks.domain.model.TaskCategory
import org.alterbit.smarttasks.domain.repository.CategoryRepository
import java.util.UUID

class CategoryService(private val categoryRepository: CategoryRepository) {

    suspend fun listByUser(userId: UUID): List<TaskCategory> =
        categoryRepository.findAllByUserId(userId)

    suspend fun getById(id: UUID, userId: UUID): TaskCategory? =
        categoryRepository.findById(id, userId)

    suspend fun create(userId: UUID, name: String, colorHex: String?): TaskCategory {
        require(name.isNotBlank()) { "Category name must not be blank" }
        colorHex?.let { require(it.matches(Regex("^#[0-9A-Fa-f]{6}$"))) { "Invalid color hex format" } }
        check(!categoryRepository.existsByNameAndUserId(name, userId)) { "Category name already exists" }
        return categoryRepository.create(userId, name, colorHex)
    }

    suspend fun update(id: UUID, userId: UUID, name: String, colorHex: String?): TaskCategory? {
        require(name.isNotBlank()) { "Category name must not be blank" }
        colorHex?.let { require(it.matches(Regex("^#[0-9A-Fa-f]{6}$"))) { "Invalid color hex format" } }
        check(!categoryRepository.existsByNameAndUserId(name, userId, excludeId = id)) { "Category name already exists" }
        return categoryRepository.update(id, userId, name, colorHex)
    }

    suspend fun delete(id: UUID, userId: UUID): Boolean =
        categoryRepository.delete(id, userId)
}

