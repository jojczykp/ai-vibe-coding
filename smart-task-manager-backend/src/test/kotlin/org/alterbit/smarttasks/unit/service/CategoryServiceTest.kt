package org.alterbit.smarttasks.unit.service

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import io.mockk.*
import org.alterbit.smarttasks.domain.exception.InvalidInputException
import org.alterbit.smarttasks.domain.model.TaskCategory
import org.alterbit.smarttasks.domain.repository.CategoryRepository
import org.alterbit.smarttasks.service.CategoryService
import java.time.Instant
import java.util.UUID

class CategoryServiceTest : DescribeSpec({

    val categoryRepository = mockk<CategoryRepository>()
    val service = CategoryService(categoryRepository)

    val userId = UUID.randomUUID()
    val categoryId = UUID.randomUUID()

    fun fakeCategory(id: UUID = categoryId) = TaskCategory(
        id = id,
        userId = userId,
        name = "Work",
        colorHex = "#3498DB",
        createdAt = Instant.now(),
    )

    describe("create") {
        it("creates category with valid inputs") {
            coEvery { categoryRepository.existsByNameAndUserId("Work", userId) } returns false
            coEvery { categoryRepository.create(userId, "Work", "#3498DB") } returns fakeCategory()

            val result = service.create(userId, "Work", "#3498DB")

            result shouldNotBe null
            result.name shouldBe "Work"
        }

        it("throws IllegalStateException when name already exists for user") {
            coEvery { categoryRepository.existsByNameAndUserId("Work", userId) } returns true

            shouldThrow<IllegalStateException> {
                service.create(userId, "Work", null)
            }
        }

        it("throws IllegalArgumentException when name is blank") {
            shouldThrow<IllegalArgumentException> {
                service.create(userId, "  ", null)
            }
        }

        it("throws IllegalArgumentException when colorHex format is invalid") {
            shouldThrow<IllegalArgumentException> {
                service.create(userId, "Work", "not-a-color")
            }
        }
    }

    describe("listByUser") {
        it("returns all categories for user") {
            val categories = listOf(fakeCategory(), fakeCategory(UUID.randomUUID()))
            coEvery { categoryRepository.findAllByUserId(userId) } returns categories

            service.listByUser(userId).size shouldBe 2
        }

        it("returns empty list when user has no categories") {
            coEvery { categoryRepository.findAllByUserId(userId) } returns emptyList()

            service.listByUser(userId) shouldBe emptyList()
        }
    }

    describe("getById") {
        it("returns category when it exists") {
            coEvery { categoryRepository.findById(categoryId, userId) } returns fakeCategory()

            service.getById(categoryId, userId) shouldNotBe null
        }

        it("returns null when category does not exist") {
            coEvery { categoryRepository.findById(categoryId, userId) } returns null

            service.getById(categoryId, userId) shouldBe null
        }
    }

    describe("delete") {
        it("returns true when category is deleted") {
            coEvery { categoryRepository.delete(categoryId, userId) } returns true

            service.delete(categoryId, userId) shouldBe true
        }

        it("returns false when category does not exist") {
            coEvery { categoryRepository.delete(categoryId, userId) } returns false

            service.delete(categoryId, userId) shouldBe false
        }
    }

    // ── update ────────────────────────────────────────────────────────────────

    describe("update") {
        it("should return updated category when inputs are valid") {
            val updated = fakeCategory().copy(name = "Personal", colorHex = "#FF5733")
            coEvery { categoryRepository.existsByNameAndUserId("Personal", userId, excludeId = categoryId) } returns false
            coEvery { categoryRepository.update(categoryId, userId, "Personal", "#FF5733") } returns updated

            val result = service.update(categoryId, userId, "Personal", "#FF5733")

            result shouldNotBe null
            result!!.name shouldBe "Personal"
            result.colorHex shouldBe "#FF5733"
            coVerify { categoryRepository.update(categoryId, userId, "Personal", "#FF5733") }
        }

        it("should throw CategoryAlreadyExistsException when name is a duplicate for the user") {
            coEvery { categoryRepository.existsByNameAndUserId("Work", userId, excludeId = categoryId) } returns true

            shouldThrow<IllegalStateException> {
                service.update(categoryId, userId, "Work", null)
            }
        }

        it("should return null when category does not exist") {
            val unknownId = UUID.randomUUID()
            coEvery { categoryRepository.existsByNameAndUserId("Work", userId, excludeId = unknownId) } returns false
            coEvery { categoryRepository.update(unknownId, userId, "Work", null) } returns null

            val result = service.update(unknownId, userId, "Work", null)

            result shouldBe null
        }

        it("should throw InvalidInputException when colorHex format is invalid") {
            shouldThrow<IllegalArgumentException> {
                service.update(categoryId, userId, "Work", "not-a-color")
            }
        }

        it("should throw InvalidInputException when name is blank") {
            shouldThrow<IllegalArgumentException> {
                service.update(categoryId, userId, "   ", null)
            }
        }
    }
})

