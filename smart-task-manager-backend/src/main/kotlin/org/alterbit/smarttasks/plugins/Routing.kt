package org.alterbit.smarttasks.plugins

import io.ktor.server.application.*
import io.ktor.server.auth.*
import io.ktor.server.routing.*
import org.alterbit.smarttasks.routes.*
import org.alterbit.smarttasks.util.JWT_AUTH_SCHEME

fun Application.configureRouting() {
    routing {
        healthRoutes()
        authRoutes()
        authenticate(JWT_AUTH_SCHEME) {
            userRoutes()
            categoryRoutes()
            taskRoutes()
        }
    }
}

