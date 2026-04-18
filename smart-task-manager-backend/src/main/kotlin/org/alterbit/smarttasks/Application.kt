package org.alterbit.smarttasks

import io.ktor.server.application.*
import io.ktor.server.engine.*
import io.ktor.server.netty.*
import org.alterbit.smarttasks.plugins.*

fun main() {
    embeddedServer(Netty, port = System.getenv("PORT")?.toInt() ?: 8080, host = "0.0.0.0", module = Application::module)
        .start(wait = true)
}

fun Application.module() {
    configureDependencyInjection()
    configureDatabase()
    configureSerialization()
    configureAuthentication()
    configureStatusPages()
    configureRouting()
    configureOpenApi()
}

