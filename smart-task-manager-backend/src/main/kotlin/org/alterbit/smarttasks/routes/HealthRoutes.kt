package org.alterbit.smarttasks.routes

import io.ktor.http.*
import io.ktor.server.response.*
import io.ktor.server.routing.*
import org.alterbit.smarttasks.dto.HealthResponse
import org.alterbit.smarttasks.dto.ReadyResponse
import org.alterbit.smarttasks.service.HealthService
import org.koin.ktor.ext.inject

fun Routing.healthRoutes() {
    val healthService by application.inject<HealthService>()

    get("/health") {
        call.respond(HttpStatusCode.OK, HealthResponse(status = "UP"))
    }

    get("/ready") {
        val dbUp = healthService.isDatabaseReady()
        if (dbUp) {
            call.respond(HttpStatusCode.OK, ReadyResponse(status = "READY", database = "UP"))
        } else {
            call.respond(HttpStatusCode.ServiceUnavailable, ReadyResponse(status = "NOT_READY", database = "DOWN"))
        }
    }
}

