package org.alterbit.smarttasks.unit.routes

import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.shouldBe
import io.ktor.client.request.*
import io.ktor.http.*
import io.mockk.coEvery
import io.mockk.mockk
import org.alterbit.smarttasks.service.TaskService
import org.alterbit.smarttasks.unit.withTestApp

/**
 * Covers the StatusPages `exception<Throwable>` catch-all handler.
 * Any route that propagates an unexpected exception should return 500 with INTERNAL_ERROR.
 */
class StatusPagesTest : DescribeSpec({

    describe("StatusPages — Throwable catch-all handler") {

        it("should return 500 when a service throws an unexpected RuntimeException") {
            val taskService = mockk<TaskService>()
            // Simulate an unhandled exception in the task service
            coEvery { taskService.list(any(), any(), any(), any()) } throws RuntimeException("unexpected crash")

            withTestApp(taskService = taskService) { client ->
                val response = client.get("/tasks") {
                    header(
                        HttpHeaders.Authorization,
                        "Bearer ${org.alterbit.smarttasks.unit.testToken()}"
                    )
                }
                // RuntimeException is not an IllegalArgumentException / IllegalStateException /
                // domain exception, so it falls through to the Throwable handler → 500.
                response.status shouldBe HttpStatusCode.InternalServerError
            }
        }
    }
})
