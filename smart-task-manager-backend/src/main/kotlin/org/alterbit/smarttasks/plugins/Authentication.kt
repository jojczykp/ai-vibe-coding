package org.alterbit.smarttasks.plugins

import com.auth0.jwt.JWT
import com.auth0.jwt.algorithms.Algorithm
import io.ktor.server.application.*
import io.ktor.server.auth.*
import io.ktor.server.auth.jwt.*
import org.alterbit.smarttasks.config.AppConfig
import org.koin.ktor.ext.inject

fun Application.configureAuthentication() {
    val appConfig by inject<AppConfig>()
    val jwtConfig = appConfig.jwt

    install(Authentication) {
        jwt("jwt-auth") {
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

fun ApplicationCall.userId(): java.util.UUID =
    java.util.UUID.fromString(
        principal<JWTPrincipal>()!!.payload.getClaim("userId").asString()
    )

