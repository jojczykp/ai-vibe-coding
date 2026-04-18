package org.alterbit.smarttasks.unit.routes

import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.shouldBe
import io.ktor.client.*
import io.ktor.client.request.*
import io.ktor.http.*
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import org.alterbit.smarttasks.domain.exception.CategoryNotFoundException
import org.alterbit.smarttasks.domain.exception.InvalidInputException
import org.alterbit.smarttasks.domain.exception.TaskNotFoundException
import org.alterbit.smarttasks.domain.model.TaskStatus
import org.alterbit.smarttasks.domain.repository.Page
import org.alterbit.smarttasks.service.AiPrioritizationService
import org.alterbit.smarttasks.service.TaskService
import org.alterbit.smarttasks.unit.aTask
import org.alterbit.smarttasks.unit.testToken
import org.alterbit.smarttasks.unit.withTestApp
import java.util.UUID

class TaskRoutesTest : DescribeSpec({

    // ── Authentication guard ──────────────────────────────────────────────────

    describe("GET /tasks without JWT") {
        it("should return 401") {
            withTestApp { client ->
                val response = client.get("/tasks")
                response.status shouldBe HttpStatusCode.Unauthorized
            }
        }
    }

    describe("POST /tasks without JWT") {
        it("should return 401") {
            withTestApp { client ->
                val response = client.post("/tasks") {
                    contentType(ContentType.Application.Json)
                    setBody("""{"title":"My Task"}""")
                }
                response.status shouldBe HttpStatusCode.Unauthorized
            }
        }
    }

    // ── GET /tasks ────────────────────────────────────────────────────────────

    describe("GET /tasks with valid JWT") {
        it("should return 200 with empty task list") {
            val userId = UUID.randomUUID()
            val taskService = mockk<TaskService>()
            coEvery { taskService.list(any(), any(), any(), any()) } returns
                Page(emptyList(), 1, 20, 0L)

            withTestApp(taskService = taskService) { client ->
                val response = client.get("/tasks") {
                    header(HttpHeaders.Authorization, "Bearer ${testToken(userId)}")
                }
                response.status shouldBe HttpStatusCode.OK
            }
        }

        it("should return 200 with populated task list") {
            val userId = UUID.randomUUID()
            val taskService = mockk<TaskService>()
            val tasks = listOf(
                aTask(userId = userId, title = "Task One"),
                aTask(userId = userId, title = "Task Two"),
            )
            coEvery { taskService.list(any(), any(), any(), any()) } returns
                Page(tasks, 1, 20, 2L)

            withTestApp(taskService = taskService) { client ->
                val response = client.get("/tasks") {
                    header(HttpHeaders.Authorization, "Bearer ${testToken(userId)}")
                }
                response.status shouldBe HttpStatusCode.OK
            }
        }

        it("should return 200 when filtering and sorting query params are provided") {
            val userId = UUID.randomUUID()
            val taskService = mockk<TaskService>()
            coEvery { taskService.list(any(), any(), any(), any()) } returns
                Page(emptyList(), 1, 5, 0L)

            withTestApp(taskService = taskService) { client ->
                val response = client.get("/tasks?status=TODO&order=asc&sortBy=DUE_DATE&page=1&limit=5") {
                    header(HttpHeaders.Authorization, "Bearer ${testToken(userId)}")
                }
                response.status shouldBe HttpStatusCode.OK
            }
        }
    }

    // ── POST /tasks ───────────────────────────────────────────────────────────

    describe("POST /tasks with valid JWT") {
        it("should return 201 when task is created successfully") {
            val userId = UUID.randomUUID()
            val taskService = mockk<TaskService>()
            coEvery { taskService.create(any(), any(), any(), any(), any(), any()) } returns
                aTask(userId = userId, title = "New Task")

            withTestApp(taskService = taskService) { client ->
                val response = client.post("/tasks") {
                    header(HttpHeaders.Authorization, "Bearer ${testToken(userId)}")
                    contentType(ContentType.Application.Json)
                    setBody("""{"title":"New Task","priority":"HIGH"}""")
                }
                response.status shouldBe HttpStatusCode.Created
            }
        }

        it("should return 400 when title is blank") {
            val userId = UUID.randomUUID()
            val taskService = mockk<TaskService>()
            coEvery { taskService.create(any(), any(), any(), any(), any(), any()) } throws
                InvalidInputException("Task title must not be blank")

            withTestApp(taskService = taskService) { client ->
                val response = client.post("/tasks") {
                    header(HttpHeaders.Authorization, "Bearer ${testToken(userId)}")
                    contentType(ContentType.Application.Json)
                    setBody("""{"title":"   ","priority":"MEDIUM"}""")
                }
                response.status shouldBe HttpStatusCode.BadRequest
            }
        }

        it("should return 404 when category does not belong to the user") {
            val userId = UUID.randomUUID()
            val taskService = mockk<TaskService>()
            coEvery { taskService.create(any(), any(), any(), any(), any(), any()) } throws
                CategoryNotFoundException()

            withTestApp(taskService = taskService) { client ->
                val response = client.post("/tasks") {
                    header(HttpHeaders.Authorization, "Bearer ${testToken(userId)}")
                    contentType(ContentType.Application.Json)
                    setBody("""{"title":"Task","categoryId":"${UUID.randomUUID()}"}""")
                }
                response.status shouldBe HttpStatusCode.NotFound
            }
        }
    }

    // ── GET /tasks/{id} ───────────────────────────────────────────────────────

    describe("GET /tasks/{id} with valid JWT") {
        it("should return task when it belongs to the authenticated user") {
            val userId = UUID.randomUUID()
            val taskId = UUID.randomUUID()
            val taskService = mockk<TaskService>()
            coEvery { taskService.getById(taskId, userId) } returns aTask(id = taskId, userId = userId)

            withTestApp(taskService = taskService) { client ->
                val response = client.get("/tasks/$taskId") {
                    header(HttpHeaders.Authorization, "Bearer ${testToken(userId)}")
                }
                response.status shouldBe HttpStatusCode.OK
            }
        }

        it("should throw TaskNotFoundException when task does not exist") {
            val userId = UUID.randomUUID()
            val taskId = UUID.randomUUID()
            val taskService = mockk<TaskService>()
            coEvery { taskService.getById(taskId, userId) } returns null

            withTestApp(taskService = taskService) { client ->
                val response = client.get("/tasks/$taskId") {
                    header(HttpHeaders.Authorization, "Bearer ${testToken(userId)}")
                }
                response.status shouldBe HttpStatusCode.NotFound
            }
        }

        it("should return 400 when task id is not a valid UUID") {
            val userId = UUID.randomUUID()
            withTestApp { client ->
                val response = client.get("/tasks/not-a-uuid") {
                    header(HttpHeaders.Authorization, "Bearer ${testToken(userId)}")
                }
                response.status shouldBe HttpStatusCode.BadRequest
            }
        }

        it("should not return task when it belongs to a different user") {
            val userId = UUID.randomUUID()
            val taskId = UUID.randomUUID()
            val taskService = mockk<TaskService>()
            // Service enforces ownership — returns null for a different owner
            coEvery { taskService.getById(taskId, userId) } returns null

            withTestApp(taskService = taskService) { client ->
                val response = client.get("/tasks/$taskId") {
                    header(HttpHeaders.Authorization, "Bearer ${testToken(userId)}")
                }
                response.status shouldBe HttpStatusCode.NotFound
            }
        }
    }

    // ── PUT /tasks/{id} ───────────────────────────────────────────────────────

    describe("PUT /tasks/{id} with valid JWT") {
        it("should return updated task when inputs are valid") {
            val userId = UUID.randomUUID()
            val taskId = UUID.randomUUID()
            val taskService = mockk<TaskService>()
            coEvery { taskService.update(any(), any(), any(), any(), any(), any(), any(), any()) } returns
                aTask(id = taskId, userId = userId, title = "Updated", status = TaskStatus.IN_PROGRESS)

            withTestApp(taskService = taskService) { client ->
                val response = client.put("/tasks/$taskId") {
                    header(HttpHeaders.Authorization, "Bearer ${testToken(userId)}")
                    contentType(ContentType.Application.Json)
                    setBody("""{"title":"Updated","status":"IN_PROGRESS"}""")
                }
                response.status shouldBe HttpStatusCode.OK
            }
        }

        it("should throw TaskNotFoundException when task does not exist") {
            val userId = UUID.randomUUID()
            val taskId = UUID.randomUUID()
            val taskService = mockk<TaskService>()
            coEvery { taskService.update(any(), any(), any(), any(), any(), any(), any(), any()) } returns null

            withTestApp(taskService = taskService) { client ->
                val response = client.put("/tasks/$taskId") {
                    header(HttpHeaders.Authorization, "Bearer ${testToken(userId)}")
                    contentType(ContentType.Application.Json)
                    setBody("""{"title":"Updated"}""")
                }
                response.status shouldBe HttpStatusCode.NotFound
            }
        }

        it("should return 400 when title in update is blank") {
            val userId = UUID.randomUUID()
            val taskId = UUID.randomUUID()
            val taskService = mockk<TaskService>()
            coEvery { taskService.update(any(), any(), any(), any(), any(), any(), any(), any()) } throws
                InvalidInputException("Task title must not be blank")

            withTestApp(taskService = taskService) { client ->
                val response = client.put("/tasks/$taskId") {
                    header(HttpHeaders.Authorization, "Bearer ${testToken(userId)}")
                    contentType(ContentType.Application.Json)
                    setBody("""{"title":"   "}""")
                }
                response.status shouldBe HttpStatusCode.BadRequest
            }
        }
    }

    // ── DELETE /tasks/{id} ────────────────────────────────────────────────────

    describe("DELETE /tasks/{id} with valid JWT") {
        it("should return 204 when task is deleted successfully") {
            val userId = UUID.randomUUID()
            val taskId = UUID.randomUUID()
            val taskService = mockk<TaskService>()
            coEvery { taskService.delete(taskId, userId) } returns true

            withTestApp(taskService = taskService) { client ->
                val response = client.delete("/tasks/$taskId") {
                    header(HttpHeaders.Authorization, "Bearer ${testToken(userId)}")
                }
                response.status shouldBe HttpStatusCode.NoContent
            }
        }

        it("should throw TaskNotFoundException when task does not exist") {
            val userId = UUID.randomUUID()
            val taskId = UUID.randomUUID()
            val taskService = mockk<TaskService>()
            coEvery { taskService.delete(taskId, userId) } returns false

            withTestApp(taskService = taskService) { client ->
                val response = client.delete("/tasks/$taskId") {
                    header(HttpHeaders.Authorization, "Bearer ${testToken(userId)}")
                }
                response.status shouldBe HttpStatusCode.NotFound
            }
        }
    }

    // ── POST /tasks/{id}/prioritize ───────────────────────────────────────────

    describe("POST /tasks/{id}/prioritize with valid JWT") {
        it("should return 202 when task is queued for AI prioritization") {
            val userId = UUID.randomUUID()
            val taskId = UUID.randomUUID()
            val taskService = mockk<TaskService>()
            val aiService = mockk<AiPrioritizationService>(relaxed = true)
            coEvery { taskService.getById(taskId, userId) } returns aTask(id = taskId, userId = userId)
            every { aiService.enqueueTask(taskId, userId) } returns Unit

            withTestApp(taskService = taskService, aiService = aiService) { client ->
                val response = client.post("/tasks/$taskId/prioritize") {
                    header(HttpHeaders.Authorization, "Bearer ${testToken(userId)}")
                }
                response.status shouldBe HttpStatusCode.Accepted
            }
        }

        it("should throw TaskNotFoundException when task does not exist") {
            val userId = UUID.randomUUID()
            val taskId = UUID.randomUUID()
            val taskService = mockk<TaskService>()
            coEvery { taskService.getById(taskId, userId) } returns null

            withTestApp(taskService = taskService) { client ->
                val response = client.post("/tasks/$taskId/prioritize") {
                    header(HttpHeaders.Authorization, "Bearer ${testToken(userId)}")
                }
                response.status shouldBe HttpStatusCode.NotFound
            }
        }
    }

    // ── POST /tasks/prioritize-all ────────────────────────────────────────────

    describe("POST /tasks/prioritize-all with valid JWT") {
        it("should return 202 with count of queued tasks") {
            val userId = UUID.randomUUID()
            val taskService = mockk<TaskService>()
            val aiService = mockk<AiPrioritizationService>(relaxed = true)
            val tasks = listOf(aTask(userId = userId), aTask(userId = userId))
            coEvery { taskService.findAllNonArchived(any()) } returns tasks
            every { aiService.enqueueAll(tasks, any()) } returns tasks.size

            withTestApp(taskService = taskService, aiService = aiService) { client ->
                val response = client.post("/tasks/prioritize-all") {
                    header(HttpHeaders.Authorization, "Bearer ${testToken(userId)}")
                }
                response.status shouldBe HttpStatusCode.Accepted
            }
        }
    }

    // ── StatusPages — extra exception coverage ────────────────────────────────

    describe("Task route exception mapping") {
        it("should return 404 when TaskNotFoundException is thrown by service") {
            val userId = UUID.randomUUID()
            val taskId = UUID.randomUUID()
            val taskService = mockk<TaskService>()
            coEvery { taskService.getById(any(), any()) } throws TaskNotFoundException()

            withTestApp(taskService = taskService) { client ->
                val response = client.get("/tasks/$taskId") {
                    header(HttpHeaders.Authorization, "Bearer ${testToken(userId)}")
                }
                response.status shouldBe HttpStatusCode.NotFound
            }
        }

        it("should return 400 when invalid task status query param is provided") {
            val userId = UUID.randomUUID()
            withTestApp { client ->
                // Invalid enum value causes IllegalArgumentException → StatusPages → 400
                val response = client.get("/tasks?status=INVALID_STATUS") {
                    header(HttpHeaders.Authorization, "Bearer ${testToken(userId)}")
                }
                response.status shouldBe HttpStatusCode.BadRequest
            }
        }

        it("should return 400 when invalid task priority is in create request") {
            val userId = UUID.randomUUID()
            withTestApp { client ->
                val response = client.post("/tasks") {
                    header(HttpHeaders.Authorization, "Bearer ${testToken(userId)}")
                    contentType(ContentType.Application.Json)
                    setBody("""{"title":"Task","priority":"INVALID"}""")
                }
                response.status shouldBe HttpStatusCode.BadRequest
            }
        }
    }
})
