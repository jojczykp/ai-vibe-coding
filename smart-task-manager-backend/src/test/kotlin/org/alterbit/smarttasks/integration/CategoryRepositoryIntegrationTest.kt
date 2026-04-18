package org.alterbit.smarttasks.integration

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import kotlinx.coroutines.supervisorScope
import org.alterbit.smarttasks.config.DatabaseConfig
import org.alterbit.smarttasks.config.DatabaseFactory
import org.alterbit.smarttasks.data.repository.ExposedCategoryRepository
import org.alterbit.smarttasks.data.repository.ExposedUserRepository
import org.jetbrains.exposed.exceptions.ExposedSQLException
import java.util.UUID

class CategoryRepositoryIntegrationTest : DescribeSpec({

    val container = PostgresTestContainer.container

    beforeSpec {
        DatabaseFactory.init(
            DatabaseConfig(
                url = container.jdbcUrl,
                user = container.username,
                password = container.password,
                poolMinSize = 1,
                poolMaxSize = 5,
            )
        )
    }

    val userRepository = ExposedUserRepository()
    val categoryRepository = ExposedCategoryRepository()

    // ── create ────────────────────────────────────────────────────────────────

    describe("create") {
        it("should persist category and return it with a generated id") {
            val user = userRepository.create("${UUID.randomUUID()}@example.com", "hash", "User")

            val category = categoryRepository.create(user.id, "Work", "#3498DB")

            category.id shouldNotBe null
            category.userId shouldBe user.id
            category.name shouldBe "Work"
            category.colorHex shouldBe "#3498DB"
        }

        it("should persist category without a color") {
            val user = userRepository.create("${UUID.randomUUID()}@example.com", "hash", "User")

            val category = categoryRepository.create(user.id, "Personal", null)

            category.colorHex shouldBe null
        }

        it("should throw when name is duplicate for the same user (unique constraint)") {
            val user = userRepository.create("${UUID.randomUUID()}@example.com", "hash", "User")
            categoryRepository.create(user.id, "Duplicate", null)

            // supervisorScope prevents Kotest's TimeoutJob from being cancelled when Exposed's
            // internal async{} child fails — making the ExposedSQLException surface via await()
            // where shouldThrow's inline try-catch can reliably capture it.
            shouldThrow<ExposedSQLException> {
                supervisorScope {
                    categoryRepository.create(user.id, "Duplicate", null)
                }
            }
        }
    }

    // ── findById ──────────────────────────────────────────────────────────────

    describe("findById") {
        it("should return category when found for the correct userId") {
            val user = userRepository.create("${UUID.randomUUID()}@example.com", "hash", "User")
            val created = categoryRepository.create(user.id, "Finance", null)

            val found = categoryRepository.findById(created.id, user.id)

            found shouldNotBe null
            found!!.id shouldBe created.id
        }

        it("should return null when userId does not match (user isolation)") {
            val owner = userRepository.create("${UUID.randomUUID()}@example.com", "hash", "Owner")
            val created = categoryRepository.create(owner.id, "Private", null)
            val other = userRepository.create("${UUID.randomUUID()}@example.com", "hash", "Other")

            val found = categoryRepository.findById(created.id, other.id)

            found shouldBe null
        }

        it("should return null for unknown categoryId") {
            val user = userRepository.create("${UUID.randomUUID()}@example.com", "hash", "User")

            val found = categoryRepository.findById(UUID.randomUUID(), user.id)

            found shouldBe null
        }
    }

    // ── findAllByUserId ───────────────────────────────────────────────────────

    describe("findAllByUserId") {
        it("should return only categories belonging to the given userId") {
            val userA = userRepository.create("${UUID.randomUUID()}@example.com", "hash", "UserA")
            val userB = userRepository.create("${UUID.randomUUID()}@example.com", "hash", "UserB")

            categoryRepository.create(userA.id, "Cat-A1", null)
            categoryRepository.create(userA.id, "Cat-A2", null)
            categoryRepository.create(userB.id, "Cat-B1", null)

            val categoriesA = categoryRepository.findAllByUserId(userA.id)
            val categoriesB = categoryRepository.findAllByUserId(userB.id)

            // userA should see exactly their 2 categories
            categoriesA.all { it.userId == userA.id } shouldBe true
            categoriesA shouldHaveSize 2

            // userB should see exactly their 1 category
            categoriesB.all { it.userId == userB.id } shouldBe true
            categoriesB shouldHaveSize 1
        }

        it("should return an empty list when user has no categories") {
            val user = userRepository.create("${UUID.randomUUID()}@example.com", "hash", "Empty User")

            val categories = categoryRepository.findAllByUserId(user.id)

            categories shouldBe emptyList()
        }
    }

    // ── update ────────────────────────────────────────────────────────────────

    describe("update") {
        it("should update name and colorHex and return the updated category") {
            val user = userRepository.create("${UUID.randomUUID()}@example.com", "hash", "User")
            val created = categoryRepository.create(user.id, "OldName", "#000000")

            val updated = categoryRepository.update(created.id, user.id, "NewName", "#FFFFFF")

            updated shouldNotBe null
            updated!!.name shouldBe "NewName"
            updated.colorHex shouldBe "#FFFFFF"
        }

        it("should return null when userId does not match") {
            val owner = userRepository.create("${UUID.randomUUID()}@example.com", "hash", "Owner")
            val created = categoryRepository.create(owner.id, "MyCategory", null)
            val other = userRepository.create("${UUID.randomUUID()}@example.com", "hash", "Other")

            val result = categoryRepository.update(created.id, other.id, "HackedName", null)

            result shouldBe null
            // original should be unchanged
            categoryRepository.findById(created.id, owner.id)!!.name shouldBe "MyCategory"
        }
    }

    // ── delete ────────────────────────────────────────────────────────────────

    describe("delete") {
        it("should return true and remove the category when it exists") {
            val user = userRepository.create("${UUID.randomUUID()}@example.com", "hash", "User")
            val created = categoryRepository.create(user.id, "ToDelete", null)

            val deleted = categoryRepository.delete(created.id, user.id)

            deleted shouldBe true
            categoryRepository.findById(created.id, user.id) shouldBe null
        }

        it("should return false for an unknown categoryId") {
            val user = userRepository.create("${UUID.randomUUID()}@example.com", "hash", "User")

            val result = categoryRepository.delete(UUID.randomUUID(), user.id)

            result shouldBe false
        }
    }

    // ── existsByNameAndUserId ─────────────────────────────────────────────────

    describe("existsByNameAndUserId") {
        it("should return true when name exists for the given userId") {
            val user = userRepository.create("${UUID.randomUUID()}@example.com", "hash", "User")
            categoryRepository.create(user.id, "Exists", null)

            val exists = categoryRepository.existsByNameAndUserId("Exists", user.id)

            exists shouldBe true
        }

        it("should return false when name exists for a different user") {
            val owner = userRepository.create("${UUID.randomUUID()}@example.com", "hash", "Owner")
            val other = userRepository.create("${UUID.randomUUID()}@example.com", "hash", "Other")
            categoryRepository.create(owner.id, "SharedName", null)

            val exists = categoryRepository.existsByNameAndUserId("SharedName", other.id)

            exists shouldBe false
        }

        it("should return false when name does not exist for the userId") {
            val user = userRepository.create("${UUID.randomUUID()}@example.com", "hash", "User")

            val exists = categoryRepository.existsByNameAndUserId("NonExistent", user.id)

            exists shouldBe false
        }

        it("should return false when the only matching entry is excluded via excludeId") {
            val user = userRepository.create("${UUID.randomUUID()}@example.com", "hash", "User")
            val category = categoryRepository.create(user.id, "SameName", null)

            // excludeId = the category itself: the query should find no other match
            val exists = categoryRepository.existsByNameAndUserId("SameName", user.id, excludeId = category.id)

            exists shouldBe false
        }
    }
})
