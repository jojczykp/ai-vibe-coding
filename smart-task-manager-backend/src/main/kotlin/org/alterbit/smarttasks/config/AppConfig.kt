package org.alterbit.smarttasks.config

import io.ktor.server.application.*

/**
 * Application configuration loaded from HOCON (`application.conf`) with environment-variable
 * overrides via `${?VAR_NAME}` substitution.
 *
 * Construct via [loadAppConfig] — do not instantiate directly.
 *
 * **Required environment variables** (no default; application throws at startup if missing):
 * - `JWT_SECRET` — HMAC-256 signing secret
 * - `DB_USER` — PostgreSQL username
 * - `DB_PASSWORD` — PostgreSQL password
 * - `AI_API_KEY` — Bearer token for the AI provider
 *
 * **Optional environment variables** (fall back to the values in `application.conf`):
 * - `PORT` — server port (default `8080`)
 * - `JWT_ISSUER` — JWT `iss` claim (default `smart-task-manager`)
 * - `JWT_AUDIENCE` — JWT `aud` claim (default `smart-task-manager-users`)
 * - `JWT_EXPIRY_SECONDS` — token lifetime in seconds (default `86400`)
 * - `DB_URL` — JDBC connection string (default `jdbc:postgresql://localhost:5432/smart_tasks`)
 * - `AI_API_URL` — AI provider base URL (default `https://api.openai.com/v1`)
 * - `AI_MODEL` — model identifier (default `gpt-4o`)
 */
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

