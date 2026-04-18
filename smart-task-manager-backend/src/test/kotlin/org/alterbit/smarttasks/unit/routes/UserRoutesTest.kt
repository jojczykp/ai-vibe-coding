package org.alterbit.smarttasks.unit.routes

import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.shouldBe
import io.ktor.client.*
import io.ktor.client.request.*
import io.ktor.http.*
import io.mockk.coEvery
import io.mockk.mockk
import org.alterbit.smarttasks.domain.exception.InvalidInputException
import org.alterbit.smarttasks.domain.exception.UserNotFoundException
import org.alterbit.smarttasks.service.UserService
import org.alterbit.smarttasks.unit.aUser
import org.alterbit.smarttasks.unit.testToken
import org.alterbit.smarttasks.unit.withTestApp
import java.util.UUID

class UserRoutesTest : DescribeSpec({

    // ── Authentication guard ──────────────────────────────────────────────────

    describe("GET /users/me without JWT") {
        it("should return 401") {
            withTestApp { client ->
                val response = client.get("/users/me")
                response.status shouldBe HttpStatusCode.Unauthorized
            }
        }
    }

    // ── GET /users/me ─────────────────────────────────────────────────────────

    describe("GET /users/me with valid JWT") {
        it("should return 200 with user details when user exists") {
            val userId = UUID.randomUUID()
            val userService = mockk<UserService>()
            coEvery { userService.getById(userId) } returns aUser(id = userId)

            withTestApp(userService = userService) { client ->
                val response = client.get("/users/me") {
                    header(HttpHeaders.Authorization, "Bearer ${testToken(userId)}")
                }
                response.status shouldBe HttpStatusCode.OK
            }
        }

        it("should return 404 when authenticated user is not found") {
            val userId = UUID.randomUUID()
            val userService = mockk<UserService>()
            coEvery { userService.getById(userId) } returns null

            withTestApp(userService = userService) { client ->
                val response = client.get("/users/me") {
                    header(HttpHeaders.Authorization, "Bearer ${testToken(userId)}")
                }
                response.status shouldBe HttpStatusCode.NotFound
            }
        }

        it("should return 404 when UserNotFoundException is thrown") {
            val userId = UUID.randomUUID()
            val userService = mockk<UserService>()
            coEvery { userService.getById(userId) } throws UserNotFoundException()

            withTestApp(userService = userService) { client ->
                val response = client.get("/users/me") {
                    header(HttpHeaders.Authorization, "Bearer ${testToken(userId)}")
                }
                response.status shouldBe HttpStatusCode.NotFound
            }
        }
    }

    // ── PUT /users/me ─────────────────────────────────────────────────────────

    describe("PUT /users/me with valid JWT") {
        it("should return updated user when displayName is valid") {
            val userId = UUID.randomUUID()
            val userService = mockk<UserService>()
            coEvery { userService.update(userId, "New Name") } returns
                aUser(id = userId, displayName = "New Name")

            withTestApp(userService = userService) { client ->
                val response = client.put("/users/me") {
                    header(HttpHeaders.Authorization, "Bearer ${testToken(userId)}")
                    contentType(ContentType.Application.Json)
                    setBody("""{"displayName":"New Name"}""")
                }
                response.status shouldBe HttpStatusCode.OK
            }
        }

        it("should return 404 when user is not found during update") {
            val userId = UUID.randomUUID()
            val userService = mockk<UserService>()
            coEvery { userService.update(any(), any()) } returns null

            withTestApp(userService = userService) { client ->
                val response = client.put("/users/me") {
                    header(HttpHeaders.Authorization, "Bearer ${testToken(userId)}")
                    contentType(ContentType.Application.Json)
                    setBody("""{"displayName":"New Name"}""")
                }
                response.status shouldBe HttpStatusCode.NotFound
            }
        }

        it("should return 400 when display name is blank") {
            val userId = UUID.randomUUID()
            val userService = mockk<UserService>()
            coEvery { userService.update(any(), any()) } throws
                InvalidInputException("Display name must not be blank")

            withTestApp(userService = userService) { client ->
                val response = client.put("/users/me") {
                    header(HttpHeaders.Authorization, "Bearer ${testToken(userId)}")
                    contentType(ContentType.Application.Json)
                    setBody("""{"displayName":"  "}""")
                }
                response.status shouldBe HttpStatusCode.BadRequest
            }
        }
    }

    // ── DELETE /users/me ──────────────────────────────────────────────────────

    describe("DELETE /users/me with valid JWT") {
        it("should return 204 when user account is deleted") {
            val userId = UUID.randomUUID()
            val userService = mockk<UserService>()
            coEvery { userService.delete(userId) } returns true

            withTestApp(userService = userService) { client ->
                val response = client.delete("/users/me") {
                    header(HttpHeaders.Authorization, "Bearer ${testToken(userId)}")
                }
                response.status shouldBe HttpStatusCode.NoContent
            }
        }
    }
})
