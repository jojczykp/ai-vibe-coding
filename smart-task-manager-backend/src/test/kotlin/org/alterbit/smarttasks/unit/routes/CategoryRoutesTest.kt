package org.alterbit.smarttasks.unit.routes

import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.shouldBe
import io.ktor.client.*
import io.ktor.client.request.*
import io.ktor.http.*
import io.mockk.coEvery
import io.mockk.mockk
import org.alterbit.smarttasks.domain.exception.CategoryAlreadyExistsException
import org.alterbit.smarttasks.domain.exception.CategoryNotFoundException
import org.alterbit.smarttasks.domain.exception.InvalidInputException
import org.alterbit.smarttasks.service.CategoryService
import org.alterbit.smarttasks.unit.aCategory
import org.alterbit.smarttasks.unit.testToken
import org.alterbit.smarttasks.unit.withTestApp
import java.util.UUID

class CategoryRoutesTest : DescribeSpec({

    // ── Authentication guard ──────────────────────────────────────────────────

    describe("GET /categories without JWT") {
        it("should return 401") {
            withTestApp { client ->
                val response = client.get("/categories")
                response.status shouldBe HttpStatusCode.Unauthorized
            }
        }
    }

    // ── GET /categories ───────────────────────────────────────────────────────

    describe("GET /categories with valid JWT") {
        it("should return 200 with empty list when user has no categories") {
            val userId = UUID.randomUUID()
            val categoryService = mockk<CategoryService>()
            coEvery { categoryService.listByUser(userId) } returns emptyList()

            withTestApp(categoryService = categoryService) { client ->
                val response = client.get("/categories") {
                    header(HttpHeaders.Authorization, "Bearer ${testToken(userId)}")
                }
                response.status shouldBe HttpStatusCode.OK
            }
        }

        it("should return 200 with categories when user has categories") {
            val userId = UUID.randomUUID()
            val categoryService = mockk<CategoryService>()
            coEvery { categoryService.listByUser(userId) } returns listOf(
                aCategory(userId = userId, name = "Work"),
                aCategory(userId = userId, name = "Personal"),
            )

            withTestApp(categoryService = categoryService) { client ->
                val response = client.get("/categories") {
                    header(HttpHeaders.Authorization, "Bearer ${testToken(userId)}")
                }
                response.status shouldBe HttpStatusCode.OK
            }
        }
    }

    // ── GET /categories/{id} ──────────────────────────────────────────────────

    describe("GET /categories/{id} with valid JWT") {
        it("should return category when it belongs to the authenticated user") {
            val userId = UUID.randomUUID()
            val categoryId = UUID.randomUUID()
            val categoryService = mockk<CategoryService>()
            coEvery { categoryService.getById(categoryId, userId) } returns
                aCategory(id = categoryId, userId = userId)

            withTestApp(categoryService = categoryService) { client ->
                val response = client.get("/categories/$categoryId") {
                    header(HttpHeaders.Authorization, "Bearer ${testToken(userId)}")
                }
                response.status shouldBe HttpStatusCode.OK
            }
        }

        it("should return 404 when category does not exist") {
            val userId = UUID.randomUUID()
            val categoryId = UUID.randomUUID()
            val categoryService = mockk<CategoryService>()
            coEvery { categoryService.getById(categoryId, userId) } returns null

            withTestApp(categoryService = categoryService) { client ->
                val response = client.get("/categories/$categoryId") {
                    header(HttpHeaders.Authorization, "Bearer ${testToken(userId)}")
                }
                response.status shouldBe HttpStatusCode.NotFound
            }
        }

        it("should return 400 when category id is not a valid UUID") {
            val userId = UUID.randomUUID()
            withTestApp { client ->
                val response = client.get("/categories/not-a-uuid") {
                    header(HttpHeaders.Authorization, "Bearer ${testToken(userId)}")
                }
                response.status shouldBe HttpStatusCode.BadRequest
            }
        }

        it("should not return category when it belongs to a different user") {
            val userId = UUID.randomUUID()
            val categoryId = UUID.randomUUID()
            val categoryService = mockk<CategoryService>()
            // Service enforces ownership — returns null for other owners
            coEvery { categoryService.getById(categoryId, userId) } returns null

            withTestApp(categoryService = categoryService) { client ->
                val response = client.get("/categories/$categoryId") {
                    header(HttpHeaders.Authorization, "Bearer ${testToken(userId)}")
                }
                response.status shouldBe HttpStatusCode.NotFound
            }
        }
    }

    // ── POST /categories ──────────────────────────────────────────────────────

    describe("POST /categories with valid JWT") {
        it("should return 201 when category is created successfully") {
            val userId = UUID.randomUUID()
            val categoryService = mockk<CategoryService>()
            coEvery { categoryService.create(any(), any(), any()) } returns
                aCategory(userId = userId, name = "Work")

            withTestApp(categoryService = categoryService) { client ->
                val response = client.post("/categories") {
                    header(HttpHeaders.Authorization, "Bearer ${testToken(userId)}")
                    contentType(ContentType.Application.Json)
                    setBody("""{"name":"Work","colorHex":"#3498DB"}""")
                }
                response.status shouldBe HttpStatusCode.Created
            }
        }

        it("should return 409 when category name already exists for the user") {
            val userId = UUID.randomUUID()
            val categoryService = mockk<CategoryService>()
            coEvery { categoryService.create(any(), any(), any()) } throws
                CategoryAlreadyExistsException()

            withTestApp(categoryService = categoryService) { client ->
                val response = client.post("/categories") {
                    header(HttpHeaders.Authorization, "Bearer ${testToken(userId)}")
                    contentType(ContentType.Application.Json)
                    setBody("""{"name":"Work"}""")
                }
                response.status shouldBe HttpStatusCode.Conflict
            }
        }

        it("should return 400 when category name is blank") {
            val userId = UUID.randomUUID()
            val categoryService = mockk<CategoryService>()
            coEvery { categoryService.create(any(), any(), any()) } throws
                InvalidInputException("Category name must not be blank")

            withTestApp(categoryService = categoryService) { client ->
                val response = client.post("/categories") {
                    header(HttpHeaders.Authorization, "Bearer ${testToken(userId)}")
                    contentType(ContentType.Application.Json)
                    setBody("""{"name":"  "}""")
                }
                response.status shouldBe HttpStatusCode.BadRequest
            }
        }
    }

    // ── PUT /categories/{id} ──────────────────────────────────────────────────

    describe("PUT /categories/{id} with valid JWT") {
        it("should return updated category when inputs are valid") {
            val userId = UUID.randomUUID()
            val categoryId = UUID.randomUUID()
            val categoryService = mockk<CategoryService>()
            coEvery { categoryService.update(any(), any(), any(), any()) } returns
                aCategory(id = categoryId, userId = userId, name = "Updated")

            withTestApp(categoryService = categoryService) { client ->
                val response = client.put("/categories/$categoryId") {
                    header(HttpHeaders.Authorization, "Bearer ${testToken(userId)}")
                    contentType(ContentType.Application.Json)
                    setBody("""{"name":"Updated"}""")
                }
                response.status shouldBe HttpStatusCode.OK
            }
        }

        it("should return 404 when category does not exist") {
            val userId = UUID.randomUUID()
            val categoryId = UUID.randomUUID()
            val categoryService = mockk<CategoryService>()
            coEvery { categoryService.update(any(), any(), any(), any()) } returns null

            withTestApp(categoryService = categoryService) { client ->
                val response = client.put("/categories/$categoryId") {
                    header(HttpHeaders.Authorization, "Bearer ${testToken(userId)}")
                    contentType(ContentType.Application.Json)
                    setBody("""{"name":"Updated"}""")
                }
                response.status shouldBe HttpStatusCode.NotFound
            }
        }

        it("should return 409 when updated name conflicts with an existing category") {
            val userId = UUID.randomUUID()
            val categoryId = UUID.randomUUID()
            val categoryService = mockk<CategoryService>()
            coEvery { categoryService.update(any(), any(), any(), any()) } throws
                CategoryAlreadyExistsException()

            withTestApp(categoryService = categoryService) { client ->
                val response = client.put("/categories/$categoryId") {
                    header(HttpHeaders.Authorization, "Bearer ${testToken(userId)}")
                    contentType(ContentType.Application.Json)
                    setBody("""{"name":"Work"}""")
                }
                response.status shouldBe HttpStatusCode.Conflict
            }
        }
    }

    // ── DELETE /categories/{id} ───────────────────────────────────────────────

    describe("DELETE /categories/{id} with valid JWT") {
        it("should return 204 when category is deleted successfully") {
            val userId = UUID.randomUUID()
            val categoryId = UUID.randomUUID()
            val categoryService = mockk<CategoryService>()
            coEvery { categoryService.delete(categoryId, userId) } returns true

            withTestApp(categoryService = categoryService) { client ->
                val response = client.delete("/categories/$categoryId") {
                    header(HttpHeaders.Authorization, "Bearer ${testToken(userId)}")
                }
                response.status shouldBe HttpStatusCode.NoContent
            }
        }

        it("should return 404 when category does not exist") {
            val userId = UUID.randomUUID()
            val categoryId = UUID.randomUUID()
            val categoryService = mockk<CategoryService>()
            coEvery { categoryService.delete(categoryId, userId) } returns false

            withTestApp(categoryService = categoryService) { client ->
                val response = client.delete("/categories/$categoryId") {
                    header(HttpHeaders.Authorization, "Bearer ${testToken(userId)}")
                }
                response.status shouldBe HttpStatusCode.NotFound
            }
        }
    }

    // ── StatusPages — extra exception coverage ────────────────────────────────

    describe("Category route exception mapping") {
        it("should return 404 when CategoryNotFoundException is thrown by service") {
            val userId = UUID.randomUUID()
            val categoryId = UUID.randomUUID()
            val categoryService = mockk<CategoryService>()
            coEvery { categoryService.getById(any(), any()) } throws CategoryNotFoundException()

            withTestApp(categoryService = categoryService) { client ->
                val response = client.get("/categories/$categoryId") {
                    header(HttpHeaders.Authorization, "Bearer ${testToken(userId)}")
                }
                response.status shouldBe HttpStatusCode.NotFound
            }
        }
    }
})
