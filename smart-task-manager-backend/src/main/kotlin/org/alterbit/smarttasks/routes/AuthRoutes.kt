package org.alterbit.smarttasks.routes

import com.auth0.jwt.JWT
import com.auth0.jwt.algorithms.Algorithm
import io.ktor.http.*
import io.ktor.server.request.*
import io.ktor.server.response.*
import io.ktor.server.routing.*
import org.alterbit.smarttasks.config.AppConfig
import org.alterbit.smarttasks.dto.LoginRequest
import org.alterbit.smarttasks.dto.LoginResponse
import org.alterbit.smarttasks.dto.RegisterRequest
import org.alterbit.smarttasks.dto.UserResponse
import org.alterbit.smarttasks.service.UserService
import org.koin.ktor.ext.inject
import java.time.Instant
import java.util.*

fun Routing.authRoutes() {
    val userService by application.inject<UserService>()
    val appConfig by application.inject<AppConfig>()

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
            ?: return@post call.respond(HttpStatusCode.Unauthorized, mapOf("error" to "Invalid credentials"))

        val jwtConfig = appConfig.jwt
        val expiresAt = Instant.now().plusSeconds(jwtConfig.expirySeconds)
        val token = JWT.create()
            .withIssuer(jwtConfig.issuer)
            .withAudience(jwtConfig.audience)
            .withClaim("userId", user.id.toString())
            .withExpiresAt(Date.from(expiresAt))
            .sign(Algorithm.HMAC256(jwtConfig.secret))

        call.respond(HttpStatusCode.OK, LoginResponse(token = token, expiresAt = expiresAt.toString()))
    }
}

