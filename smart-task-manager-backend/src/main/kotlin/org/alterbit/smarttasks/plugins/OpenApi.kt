package org.alterbit.smarttasks.plugins

import io.ktor.server.application.*
import io.ktor.server.plugins.swagger.*
import io.ktor.server.routing.*

fun Application.configureOpenApi() {
    val enabled = environment.config.propertyOrNull("swagger.enabled")?.getString()?.toBoolean() ?: true
    if (!enabled) return

    routing {
        swaggerUI(path = "swagger", swaggerFile = "openapi/documentation.yaml")
    }
}
