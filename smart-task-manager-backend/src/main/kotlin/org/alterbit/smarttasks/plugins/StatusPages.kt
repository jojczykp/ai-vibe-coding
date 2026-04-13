package org.alterbit.smarttasks.plugins

import io.ktor.http.*
import io.ktor.server.application.*
import io.ktor.server.plugins.statuspages.*
import io.ktor.server.response.*
import org.alterbit.smarttasks.dto.ErrorResponse
import java.time.Instant

class NotFoundException(message: String) : Exception(message)
class ConflictException(message: String) : Exception(message)
class RateLimitException(message: String) : Exception(message)

fun Application.configureStatusPages() {
    install(StatusPages) {
        exception<NotFoundException> { call, cause ->
            call.respond(HttpStatusCode.NotFound, error("NOT_FOUND", cause.message ?: "Not found"))
        }
        exception<ConflictException> { call, cause ->
            call.respond(HttpStatusCode.Conflict, error("CONFLICT", cause.message ?: "Conflict"))
        }
        exception<RateLimitException> { call, cause ->
            call.response.headers.append("Retry-After", "60")
            call.respond(HttpStatusCode.TooManyRequests, error("RATE_LIMIT_EXCEEDED", cause.message ?: "Rate limit exceeded"))
        }
        exception<IllegalArgumentException> { call, cause ->
            call.respond(HttpStatusCode.BadRequest, error("BAD_REQUEST", cause.message ?: "Bad request"))
        }
        exception<IllegalStateException> { call, cause ->
            call.respond(HttpStatusCode.BadRequest, error("BAD_REQUEST", cause.message ?: "Bad request"))
        }
        exception<Throwable> { call, cause ->
            call.application.log.error("Unhandled exception", cause)
            call.respond(HttpStatusCode.InternalServerError, error("INTERNAL_ERROR", "An unexpected error occurred"))
        }
    }
}

private fun error(code: String, message: String) =
    ErrorResponse(error = code, message = message, timestamp = Instant.now().toString())

