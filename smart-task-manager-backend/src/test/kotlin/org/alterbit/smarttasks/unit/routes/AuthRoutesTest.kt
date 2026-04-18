package org.alterbit.smarttasks.unit.routes

import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.shouldBe
import io.ktor.client.*
import io.ktor.client.request.*
import io.ktor.http.*
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import org.alterbit.smarttasks.domain.exception.EmailAlreadyRegisteredException
import org.alterbit.smarttasks.domain.exception.InvalidInputException
import org.alterbit.smarttasks.service.AuthService
import org.alterbit.smarttasks.service.UserService
import org.alterbit.smarttasks.unit.aUser
import org.alterbit.smarttasks.unit.withTestApp
import java.time.Instant

class AuthRoutesTest : DescribeSpec({

    // ── POST /auth/register ───────────────────────────────────────────────────

    describe("POST /auth/register") {

        it("should return 201 when registration is successful") {
            val userService = mockk<UserService>()
            coEvery { userService.register(any(), any(), any()) } returns aUser()

            withTestApp(userService = userService) { client ->
                val response = client.post("/auth/register") {
                    contentType(ContentType.Application.Json)
                    setBody("""{"email":"new@example.com","password":"password123","displayName":"New User"}""")
                }
                response.status shouldBe HttpStatusCode.Created
            }
        }

        it("should return 400 when email is invalid") {
            val userService = mockk<UserService>()
            coEvery { userService.register(any(), any(), any()) } throws
                InvalidInputException("Invalid email address")

            withTestApp(userService = userService) { client ->
                val response = client.post("/auth/register") {
                    contentType(ContentType.Application.Json)
                    setBody("""{"email":"not-an-email","password":"password123","displayName":"User"}""")
                }
                response.status shouldBe HttpStatusCode.BadRequest
            }
        }

        it("should return 400 when password is too short") {
            val userService = mockk<UserService>()
            coEvery { userService.register(any(), any(), any()) } throws
                InvalidInputException("Password must be at least 8 characters")

            withTestApp(userService = userService) { client ->
                val response = client.post("/auth/register") {
                    contentType(ContentType.Application.Json)
                    setBody("""{"email":"user@example.com","password":"short","displayName":"User"}""")
                }
                response.status shouldBe HttpStatusCode.BadRequest
            }
        }

        it("should return 409 when email is already registered") {
            val userService = mockk<UserService>()
            coEvery { userService.register(any(), any(), any()) } throws
                EmailAlreadyRegisteredException()

            withTestApp(userService = userService) { client ->
                val response = client.post("/auth/register") {
                    contentType(ContentType.Application.Json)
                    setBody("""{"email":"taken@example.com","password":"password123","displayName":"User"}""")
                }
                response.status shouldBe HttpStatusCode.Conflict
            }
        }
    }

    // ── POST /auth/login ──────────────────────────────────────────────────────

    describe("POST /auth/login") {

        it("should return 200 with token when credentials are valid") {
            val userService = mockk<UserService>()
            val authService = mockk<AuthService>()
            val user = aUser()

            coEvery { userService.authenticate(any(), any()) } returns user
            every { authService.createToken(user) } returns "signed.jwt.token"
            every { authService.tokenExpiresAt() } returns Instant.now().plusSeconds(86400)

            withTestApp(userService = userService, authService = authService) { client ->
                val response = client.post("/auth/login") {
                    contentType(ContentType.Application.Json)
                    setBody("""{"email":"user@example.com","password":"password123"}""")
                }
                response.status shouldBe HttpStatusCode.OK
            }
        }

        it("should return 401 when user is not found") {
            val userService = mockk<UserService>()
            coEvery { userService.authenticate(any(), any()) } returns null

            withTestApp(userService = userService) { client ->
                val response = client.post("/auth/login") {
                    contentType(ContentType.Application.Json)
                    setBody("""{"email":"unknown@example.com","password":"password123"}""")
                }
                response.status shouldBe HttpStatusCode.Unauthorized
            }
        }

        it("should return 401 when password is wrong") {
            val userService = mockk<UserService>()
            coEvery { userService.authenticate(any(), any()) } returns null

            withTestApp(userService = userService) { client ->
                val response = client.post("/auth/login") {
                    contentType(ContentType.Application.Json)
                    setBody("""{"email":"user@example.com","password":"wrongpass"}""")
                }
                response.status shouldBe HttpStatusCode.Unauthorized
            }
        }
    }
})
