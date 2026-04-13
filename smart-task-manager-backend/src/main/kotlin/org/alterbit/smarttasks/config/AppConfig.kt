package org.alterbit.smarttasks.config

import io.ktor.server.application.*

data class AppConfig(
    val jwt: JwtConfig,
    val database: DatabaseConfig,
    val ai: AiConfig,
)

data class JwtConfig(
    val secret: String,
    val issuer: String,
    val audience: String,
    val expirySeconds: Long,
)

data class DatabaseConfig(
    val url: String,
    val user: String,
    val password: String,
    val poolMinSize: Int,
    val poolMaxSize: Int,
)

data class AiConfig(
    val apiUrl: String,
    val apiKey: String,
    val model: String,
    val rateLimitPerMinute: Int,
    val timeoutSeconds: Long,
)

fun Application.loadAppConfig(): AppConfig {
    val config = environment.config
    return AppConfig(
        jwt = JwtConfig(
            secret = config.property("jwt.secret").getString(),
            issuer = config.property("jwt.issuer").getString(),
            audience = config.property("jwt.audience").getString(),
            expirySeconds = config.property("jwt.expirySeconds").getString().toLong(),
        ),
        database = DatabaseConfig(
            url = config.property("database.url").getString(),
            user = config.property("database.user").getString(),
            password = config.property("database.password").getString(),
            poolMinSize = config.property("database.poolMinSize").getString().toInt(),
            poolMaxSize = config.property("database.poolMaxSize").getString().toInt(),
        ),
        ai = AiConfig(
            apiUrl = config.property("ai.apiUrl").getString(),
            apiKey = config.property("ai.apiKey").getString(),
            model = config.property("ai.model").getString(),
            rateLimitPerMinute = config.property("ai.rateLimitPerMinute").getString().toInt(),
            timeoutSeconds = config.property("ai.timeoutSeconds").getString().toLong(),
        ),
    )
}

