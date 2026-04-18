package org.alterbit.smarttasks.unit.routes

import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.shouldBe
import io.ktor.client.*
import io.ktor.client.request.*
import io.ktor.http.*
import io.mockk.coEvery
import io.mockk.mockk
import org.alterbit.smarttasks.service.HealthService
import org.alterbit.smarttasks.unit.withTestApp

class HealthRoutesTest : DescribeSpec({

    // ── GET /health ───────────────────────────────────────────────────────────

    describe("GET /health") {
        it("should return 200 with UP status") {
            withTestApp { client ->
                val response = client.get("/health")
                response.status shouldBe HttpStatusCode.OK
            }
        }
    }

    // ── GET /ready ────────────────────────────────────────────────────────────

    describe("GET /ready") {
        it("should return 200 when database is ready") {
            val healthService = mockk<HealthService>()
            coEvery { healthService.isDatabaseReady() } returns true

            withTestApp(healthService = healthService) { client ->
                val response = client.get("/ready")
                response.status shouldBe HttpStatusCode.OK
            }
        }

        it("should return 503 when database is not ready") {
            val healthService = mockk<HealthService>()
            coEvery { healthService.isDatabaseReady() } returns false

            withTestApp(healthService = healthService) { client ->
                val response = client.get("/ready")
                response.status shouldBe HttpStatusCode.ServiceUnavailable
            }
        }
    }
})
