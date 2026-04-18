package org.alterbit.smarttasks.config

import io.ktor.server.application.*

/**
 * Application configuration loaded from HOCON (`application.conf`) with optional
 * environment-variable substitution via `${?VAR_NAME}` syntax.
 *
 * Construct via [loadAppConfig] — do not instantiate directly.
 *
 * All properties have safe development defaults. Override for production by setting
 * the corresponding environment variables or editing `application.conf`:
 * - `JWT_SECRET` → `jwt.secret` — HMAC-256 signing secret
 * - `DB_USER` → `database.user` — PostgreSQL username (default: `postgres`)
 * - `DB_PASSWORD` → `database.password` — PostgreSQL password (default: `postgres`)
 * - `AI_API_KEY` → `ai.apiKey` — AI provider token (default: empty — AI features disabled)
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
            secret = config.propertyOrNull("jwt.secret")?.getString()
                ?.takeIf { it.isNotBlank() }
                ?: "dev-only-secret-do-not-use-in-production-min-32-chars!!",
            issuer = config.propertyOrNull("jwt.issuer")?.getString()
                ?.takeIf { it.isNotBlank() }
                ?: "smart-task-manager",
            audience = config.propertyOrNull("jwt.audience")?.getString()
                ?.takeIf { it.isNotBlank() }
                ?: "smart-task-manager-users",
            expirySeconds = config.propertyOrNull("jwt.expirySeconds")?.getString()
                ?.toLongOrNull() ?: 86400L,
        ),
        database = DatabaseConfig(
            url = config.propertyOrNull("database.url")?.getString()
                ?.takeIf { it.isNotBlank() }
                ?: "jdbc:postgresql://localhost:5432/smart_tasks",
            user = config.propertyOrNull("database.user")?.getString()
                ?.takeIf { it.isNotBlank() }
                ?: "postgres",
            password = config.propertyOrNull("database.password")?.getString()
                ?.takeIf { it.isNotBlank() }
                ?: "postgres",
            poolMinSize = config.propertyOrNull("database.poolMinSize")?.getString()
                ?.toIntOrNull() ?: 5,
            poolMaxSize = config.propertyOrNull("database.poolMaxSize")?.getString()
                ?.toIntOrNull() ?: 20,
        ),
        ai = AiConfig(
            apiUrl = config.propertyOrNull("ai.apiUrl")?.getString()
                ?.takeIf { it.isNotBlank() }
                ?: "https://api.openai.com/v1",
            apiKey = config.propertyOrNull("ai.apiKey")?.getString() ?: "",
            model = config.propertyOrNull("ai.model")?.getString()
                ?.takeIf { it.isNotBlank() }
                ?: "gpt-4o",
            rateLimitPerMinute = config.propertyOrNull("ai.rateLimitPerMinute")?.getString()
                ?.toIntOrNull() ?: 10,
            timeoutSeconds = config.propertyOrNull("ai.timeoutSeconds")?.getString()
                ?.toLongOrNull() ?: 30L,
        ),
    )
}

