package org.alterbit.smarttasks.unit.service

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import io.mockk.*
import org.alterbit.smarttasks.domain.repository.UserRepository
import org.alterbit.smarttasks.service.UserService
import java.time.Instant
import java.util.UUID

class UserServiceTest : DescribeSpec({

    val userRepository = mockk<UserRepository>()
    val service = UserService(userRepository)

    val userId = UUID.randomUUID()

    fun fakeUser() = org.alterbit.smarttasks.domain.model.User(
        id = userId,
        email = "test@example.com",
        passwordHash = "\$2a\$12\$fakehash",
        displayName = "Test User",
        isActive = true,
        createdAt = Instant.now(),
        updatedAt = Instant.now(),
    )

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
    }

    describe("authenticate") {
        it("returns null when user does not exist") {
            coEvery { userRepository.findByEmail(any()) } returns null

            service.authenticate("unknown@example.com", "password") shouldBe null
        }
    }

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
})

