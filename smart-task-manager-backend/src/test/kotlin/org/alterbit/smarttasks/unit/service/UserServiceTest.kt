package org.alterbit.smarttasks.unit.service

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import io.mockk.*
import org.alterbit.smarttasks.domain.exception.InvalidInputException
import org.alterbit.smarttasks.domain.model.User
import org.alterbit.smarttasks.domain.repository.UserRepository
import org.alterbit.smarttasks.service.UserService
import org.mindrot.jbcrypt.BCrypt
import java.time.Instant
import java.util.UUID

// ── Builders ──────────────────────────────────────────────────────────────────

private val TEST_PASSWORD = "password123"
// Work factor 4 is the BCrypt minimum — fast enough for unit tests
private val TEST_PASSWORD_HASH = BCrypt.hashpw(TEST_PASSWORD, BCrypt.gensalt(4))

private fun aUser(
    id: UUID = UUID.randomUUID(),
    email: String = "test@example.com",
    passwordHash: String = TEST_PASSWORD_HASH,
    displayName: String = "Test User",
) = User(
    id = id,
    email = email,
    passwordHash = passwordHash,
    displayName = displayName,
    isActive = true,
    createdAt = Instant.now(),
    updatedAt = Instant.now(),
)

// ── Tests ─────────────────────────────────────────────────────────────────────

class UserServiceTest : DescribeSpec({

    val userRepository = mockk<UserRepository>()
    val service = UserService(userRepository)

    val userId = UUID.randomUUID()

    /** Kept for backward-compat with the tests that were already here. */
    fun fakeUser() = aUser(id = userId, passwordHash = "\$2a\$12\$fakehash")

    // ── register ──────────────────────────────────────────────────────────────

    describe("register") {
        it("creates user when input is valid") {
            coEvery { userRepository.findByEmail(any()) } returns null
            coEvery { userRepository.create(any(), any(), any()) } returns fakeUser()

            val result = service.register("test@example.com", "password123", "Test User")

            result shouldNotBe null
            coVerify { userRepository.create("test@example.com", any(), "Test User") }
        }

        it("throws when email is invalid") {
            shouldThrow<IllegalArgumentException> {
                service.register("not-an-email", "password123", "Test User")
            }
        }

        it("throws when password is too short") {
            shouldThrow<IllegalArgumentException> {
                service.register("test@example.com", "short", "Test User")
            }
        }

        it("throws when email is already registered") {
            coEvery { userRepository.findByEmail("test@example.com") } returns fakeUser()

            shouldThrow<IllegalStateException> {
                service.register("test@example.com", "password123", "Test User")
            }
        }

        it("should throw InvalidInputException when displayName is blank") {
            shouldThrow<InvalidInputException> {
                service.register("new@example.com", "password123", "   ")
            }
        }

        it("should throw InvalidInputException when displayName exceeds 100 characters") {
            val longName = "A".repeat(101)
            shouldThrow<InvalidInputException> {
                service.register("new@example.com", "password123", longName)
            }
        }
    }

    // ── authenticate ──────────────────────────────────────────────────────────

    describe("authenticate") {
        it("returns null when user does not exist") {
            coEvery { userRepository.findByEmail(any()) } returns null

            service.authenticate("unknown@example.com", "password") shouldBe null
        }

        it("should return user when password is correct") {
            val user = aUser(email = "auth@example.com", passwordHash = TEST_PASSWORD_HASH)
            coEvery { userRepository.findByEmail(user.email) } returns user

            val result = service.authenticate(user.email, TEST_PASSWORD)

            result shouldBe user
        }

        it("should return null when password is incorrect") {
            val user = aUser(email = "auth2@example.com", passwordHash = TEST_PASSWORD_HASH)
            coEvery { userRepository.findByEmail(user.email) } returns user

            val result = service.authenticate(user.email, "wrongPassword!")

            result shouldBe null
        }
    }

    // ── getById ───────────────────────────────────────────────────────────────

    describe("getById") {
        it("returns user when found") {
            coEvery { userRepository.findById(userId) } returns fakeUser()

            service.getById(userId) shouldNotBe null
        }

        it("returns null when user not found") {
            coEvery { userRepository.findById(userId) } returns null

            service.getById(userId) shouldBe null
        }
    }

    // ── update ────────────────────────────────────────────────────────────────

    describe("update") {
        it("should return updated user when displayName is valid") {
            val updatedUser = aUser(id = userId, displayName = "New Name")
            coEvery { userRepository.update(userId, "New Name") } returns updatedUser

            val result = service.update(userId, "New Name")

            result shouldNotBe null
            result!!.displayName shouldBe "New Name"
            coVerify { userRepository.update(userId, "New Name") }
        }

        it("should throw InvalidInputException when displayName is blank") {
            shouldThrow<InvalidInputException> {
                service.update(userId, "   ")
            }
        }

        it("should throw InvalidInputException when displayName exceeds 100 characters") {
            val longName = "B".repeat(101)
            shouldThrow<InvalidInputException> {
                service.update(userId, longName)
            }
        }

        it("should return null when user does not exist") {
            val unknownId = UUID.randomUUID()
            coEvery { userRepository.update(unknownId, any()) } returns null

            val result = service.update(unknownId, "Some Name")

            result shouldBe null
        }
    }

    // ── delete ────────────────────────────────────────────────────────────────

    describe("delete") {
        it("should return true when user exists and is deleted") {
            coEvery { userRepository.delete(userId) } returns true

            service.delete(userId) shouldBe true
        }

        it("should return false when user does not exist") {
            val unknownId = UUID.randomUUID()
            coEvery { userRepository.delete(unknownId) } returns false

            service.delete(unknownId) shouldBe false
        }
    }
})

