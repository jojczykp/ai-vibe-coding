package org.alterbit.smarttasks.plugins

import com.auth0.jwt.JWT
import com.auth0.jwt.algorithms.Algorithm
import io.ktor.server.application.*
import io.ktor.server.auth.*
import io.ktor.server.auth.jwt.*
import org.alterbit.smarttasks.config.AppConfig
import org.alterbit.smarttasks.domain.exception.InvalidCredentialsException
import org.alterbit.smarttasks.util.JWT_AUTH_SCHEME
import org.koin.ktor.ext.inject
import java.util.UUID

fun Application.configureAuthentication() {
    val appConfig by inject<AppConfig>()
    val jwtConfig = appConfig.jwt

    install(Authentication) {
        jwt(JWT_AUTH_SCHEME) {
            realm = "smart-task-manager"
            verifier(
                JWT.require(Algorithm.HMAC256(jwtConfig.secret))
                    .withIssuer(jwtConfig.issuer)
                    .withAudience(jwtConfig.audience)
                    .build()
            )
            validate { credential ->
                if (credential.payload.getClaim("userId").asString() != null) {
                    JWTPrincipal(credential.payload)
                } else null
            }
        }
    }
}

/**
 * Extracts the authenticated user's [UUID] from the current call's JWT principal.
 * Throws [InvalidCredentialsException] instead of NPE when the principal is missing.
 */
fun ApplicationCall.userId(): UUID {
    val principal = principal<JWTPrincipal>()
        ?: throw InvalidCredentialsException("Authentication required")
    return UUID.fromString(principal.payload.getClaim("userId").asString())
}

