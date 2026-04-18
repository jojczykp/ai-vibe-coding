package org.alterbit.smarttasks.integration

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import kotlinx.coroutines.supervisorScope
import org.alterbit.smarttasks.config.DatabaseConfig
import org.alterbit.smarttasks.config.DatabaseFactory
import org.alterbit.smarttasks.data.repository.ExposedUserRepository
import org.jetbrains.exposed.exceptions.ExposedSQLException
import java.util.UUID

class UserRepositoryIntegrationTest : DescribeSpec({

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

    // ── create ────────────────────────────────────────────────────────────────

    describe("create") {
        it("should persist user and return it with a generated id") {
            val email = "${UUID.randomUUID()}@example.com"

            val user = userRepository.create(email, "hashed_pw", "Alice")

            user.id shouldNotBe null
            user.email shouldBe email
            user.displayName shouldBe "Alice"
            user.passwordHash shouldBe "hashed_pw"
            user.isActive shouldBe true
        }

        it("should throw when email is already registered (unique constraint)") {
            val email = "${UUID.randomUUID()}@example.com"
            userRepository.create(email, "hash1", "First")

            // supervisorScope prevents Kotest's TimeoutJob from being cancelled when Exposed's
            // internal async{} child fails — making the ExposedSQLException surface via await()
            // where shouldThrow's inline try-catch can reliably capture it.
            shouldThrow<ExposedSQLException> {
                supervisorScope {
                    userRepository.create(email, "hash2", "Second")
                }
            }
        }
    }

    // ── findById ──────────────────────────────────────────────────────────────

    describe("findById") {
        it("should return user when found") {
            val email = "${UUID.randomUUID()}@example.com"
            val created = userRepository.create(email, "hash", "Bob")

            val found = userRepository.findById(created.id)

            found shouldNotBe null
            found!!.id shouldBe created.id
            found.email shouldBe email
        }

        it("should return null for an unknown id") {
            val found = userRepository.findById(UUID.randomUUID())

            found shouldBe null
        }
    }

    // ── findByEmail ───────────────────────────────────────────────────────────

    describe("findByEmail") {
        it("should return user when email is found") {
            val email = "${UUID.randomUUID()}@example.com"
            val created = userRepository.create(email, "hash", "Carol")

            val found = userRepository.findByEmail(email)

            found shouldNotBe null
            found!!.id shouldBe created.id
        }

        it("should return null for an unknown email") {
            val found = userRepository.findByEmail("nobody-${UUID.randomUUID()}@example.com")

            found shouldBe null
        }
    }

    // ── update ────────────────────────────────────────────────────────────────

    describe("update") {
        it("should update displayName and return the updated user") {
            val email = "${UUID.randomUUID()}@example.com"
            val created = userRepository.create(email, "hash", "Dave")

            val updated = userRepository.update(created.id, "David Updated")

            updated shouldNotBe null
            updated!!.displayName shouldBe "David Updated"
            updated.id shouldBe created.id
        }

        it("should return null when userId does not exist") {
            val result = userRepository.update(UUID.randomUUID(), "Ghost")

            result shouldBe null
        }
    }

    // ── delete ────────────────────────────────────────────────────────────────

    describe("delete") {
        it("should return true and remove the user when user exists") {
            val email = "${UUID.randomUUID()}@example.com"
            val created = userRepository.create(email, "hash", "Eve")

            val deleted = userRepository.delete(created.id)

            deleted shouldBe true
            userRepository.findById(created.id) shouldBe null
        }

        it("should return false when userId does not exist") {
            val result = userRepository.delete(UUID.randomUUID())

            result shouldBe false
        }
    }
})
