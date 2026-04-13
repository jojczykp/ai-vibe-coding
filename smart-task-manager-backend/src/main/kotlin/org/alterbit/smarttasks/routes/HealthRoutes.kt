package org.alterbit.smarttasks.routes

import io.ktor.http.*
import io.ktor.server.response.*
import io.ktor.server.routing.*
import org.alterbit.smarttasks.dto.HealthResponse
import org.alterbit.smarttasks.dto.ReadyResponse
import org.jetbrains.exposed.sql.transactions.TransactionManager

fun Routing.healthRoutes() {
    get("/health") {
        call.respond(HttpStatusCode.OK, HealthResponse(status = "UP"))
    }

    get("/ready") {
        val dbUp = try {
            TransactionManager.current().connection
            true
        } catch (e: Exception) {
            false
        }
        if (dbUp) {
            call.respond(HttpStatusCode.OK, ReadyResponse(status = "READY", database = "UP"))
        } else {
            call.respond(HttpStatusCode.ServiceUnavailable, ReadyResponse(status = "NOT_READY", database = "DOWN"))
        }
    }
}

