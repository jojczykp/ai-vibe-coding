package org.alterbit.smarttasks.routes

import io.ktor.http.*
import io.ktor.server.request.*
import io.ktor.server.response.*
import io.ktor.server.routing.*
import org.alterbit.smarttasks.domain.exception.InvalidCredentialsException
import org.alterbit.smarttasks.dto.LoginRequest
import org.alterbit.smarttasks.dto.LoginResponse
import org.alterbit.smarttasks.dto.RegisterRequest
import org.alterbit.smarttasks.dto.UserResponse
import org.alterbit.smarttasks.service.AuthService
import org.alterbit.smarttasks.service.UserService
import org.koin.ktor.ext.inject

fun Routing.authRoutes() {
    val userService by application.inject<UserService>()
    val authService by application.inject<AuthService>()

    post("/auth/register") {
        val req = call.receive<RegisterRequest>()
        val user = userService.register(req.email, req.password, req.displayName)
        call.respond(
            HttpStatusCode.Created,
            UserResponse(
                id = user.id.toString(),
                email = user.email,
                displayName = user.displayName,
                isActive = user.isActive,
                createdAt = user.createdAt.toString(),
                updatedAt = user.updatedAt.toString(),
            )
        )
    }

    post("/auth/login") {
        val req = call.receive<LoginRequest>()
        val user = userService.authenticate(req.email, req.password)
            ?: throw InvalidCredentialsException()

        val token = authService.createToken(user)
        val expiresAt = authService.tokenExpiresAt()
        call.respond(HttpStatusCode.OK, LoginResponse(token = token, expiresAt = expiresAt.toString()))
    }
}

