package org.alterbit.smarttasks.service

import org.alterbit.smarttasks.domain.exception.CategoryAlreadyExistsException
import org.alterbit.smarttasks.domain.exception.InvalidInputException
import org.alterbit.smarttasks.domain.model.TaskCategory
import org.alterbit.smarttasks.domain.repository.CategoryRepository
import java.util.UUID

private const val MAX_CATEGORY_NAME_LENGTH = 100

class CategoryService(private val categoryRepository: CategoryRepository) {

    suspend fun listByUser(userId: UUID): List<TaskCategory> =
        categoryRepository.findAllByUserId(userId)

    suspend fun getById(id: UUID, userId: UUID): TaskCategory? =
        categoryRepository.findById(id, userId)

    suspend fun create(userId: UUID, name: String, colorHex: String?): TaskCategory {
        if (name.isBlank()) throw InvalidInputException("Category name must not be blank")
        if (name.length > MAX_CATEGORY_NAME_LENGTH) {
            throw InvalidInputException("Category name must not exceed $MAX_CATEGORY_NAME_LENGTH characters")
        }
        colorHex?.let {
            if (!it.matches(Regex("^#[0-9A-Fa-f]{6}$"))) {
                throw InvalidInputException("Invalid color hex format")
            }
        }
        if (categoryRepository.existsByNameAndUserId(name, userId)) {
            throw CategoryAlreadyExistsException()
        }
        return categoryRepository.create(userId, name, colorHex)
    }

    suspend fun update(id: UUID, userId: UUID, name: String, colorHex: String?): TaskCategory? {
        if (name.isBlank()) throw InvalidInputException("Category name must not be blank")
        if (name.length > MAX_CATEGORY_NAME_LENGTH) {
            throw InvalidInputException("Category name must not exceed $MAX_CATEGORY_NAME_LENGTH characters")
        }
        colorHex?.let {
            if (!it.matches(Regex("^#[0-9A-Fa-f]{6}$"))) {
                throw InvalidInputException("Invalid color hex format")
            }
        }
        if (categoryRepository.existsByNameAndUserId(name, userId, excludeId = id)) {
            throw CategoryAlreadyExistsException()
        }
        return categoryRepository.update(id, userId, name, colorHex)
    }

    suspend fun delete(id: UUID, userId: UUID): Boolean =
        categoryRepository.delete(id, userId)
}

