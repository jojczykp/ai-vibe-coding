package org.alterbit.smarttasks.plugins

import io.ktor.http.*
import io.ktor.server.application.*
import io.ktor.server.plugins.BadRequestException
import io.ktor.server.plugins.statuspages.*
import io.ktor.server.response.*
import org.alterbit.smarttasks.domain.exception.*
import org.alterbit.smarttasks.dto.ErrorResponse
import org.alterbit.smarttasks.service.RATE_LIMIT_WINDOW_SECONDS
import java.time.Instant

fun Application.configureStatusPages() {
    install(StatusPages) {
        // ── Domain exceptions ──────────────────────────────────────────────────
        exception<TaskNotFoundException> { call, cause ->
            call.respond(HttpStatusCode.NotFound, error("NOT_FOUND", cause.message ?: "Task not found"))
        }
        exception<CategoryNotFoundException> { call, cause ->
            call.respond(HttpStatusCode.NotFound, error("NOT_FOUND", cause.message ?: "Category not found"))
        }
        exception<UserNotFoundException> { call, cause ->
            call.respond(HttpStatusCode.NotFound, error("NOT_FOUND", cause.message ?: "User not found"))
        }
        exception<CategoryNotOwnedException> { call, cause ->
            call.respond(HttpStatusCode.NotFound, error("NOT_FOUND", cause.message ?: "Category not found"))
        }
        exception<CategoryAlreadyExistsException> { call, cause ->
            call.respond(HttpStatusCode.Conflict, error("CONFLICT", cause.message ?: "Category already exists"))
        }
        exception<EmailAlreadyRegisteredException> { call, cause ->
            call.respond(HttpStatusCode.Conflict, error("CONFLICT", cause.message ?: "Email already registered"))
        }
        exception<InvalidCredentialsException> { call, cause ->
            call.respond(HttpStatusCode.Unauthorized, error("UNAUTHORIZED", cause.message ?: "Invalid credentials"))
        }
        exception<RateLimitExceededException> { call, cause ->
            call.response.headers.append("Retry-After", RATE_LIMIT_WINDOW_SECONDS.toString())
            call.respond(
                HttpStatusCode.TooManyRequests,
                error("RATE_LIMIT_EXCEEDED", cause.message ?: "Rate limit exceeded"),
            )
        }
        exception<InvalidInputException> { call, cause ->
            call.respond(HttpStatusCode.BadRequest, error("BAD_REQUEST", cause.message ?: "Bad request"))
        }

        // ── Fallback handlers ──────────────────────────────────────────────────
        exception<IllegalArgumentException> { call, cause ->
            call.respond(HttpStatusCode.BadRequest, error("BAD_REQUEST", cause.message ?: "Bad request"))
        }
        exception<IllegalStateException> { call, cause ->
            call.respond(HttpStatusCode.BadRequest, error("BAD_REQUEST", cause.message ?: "Bad request"))
        }
        // Ktor wraps JSON deserialization failures (e.g. missing required fields) in BadRequestException
        exception<BadRequestException> { call, cause ->
            call.respond(HttpStatusCode.BadRequest, error("BAD_REQUEST", cause.message ?: "Bad request"))
        }
        exception<Throwable> { call, cause ->
            call.application.log.error("Unhandled exception", cause)
            call.respond(
                HttpStatusCode.InternalServerError,
                error("INTERNAL_ERROR", "An unexpected error occurred"),
            )
        }
    }
}

private fun error(code: String, message: String) =
    ErrorResponse(error = code, message = message, timestamp = Instant.now().toString())

