package org.alterbit.smarttasks.plugins

import io.ktor.server.application.*
import io.ktor.server.auth.*
import io.ktor.server.routing.*
import org.alterbit.smarttasks.routes.*

fun Application.configureRouting() {
    routing {
        healthRoutes()
        authRoutes()
        authenticate("jwt-auth") {
            userRoutes()
            categoryRoutes()
            taskRoutes()
        }
    }
}

