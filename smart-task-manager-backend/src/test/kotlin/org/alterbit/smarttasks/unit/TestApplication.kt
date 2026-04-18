package org.alterbit.smarttasks.unit

import com.auth0.jwt.JWT
import com.auth0.jwt.algorithms.Algorithm
import io.ktor.server.application.*
import io.ktor.server.config.*
import io.ktor.server.testing.*
import io.mockk.mockk
import org.alterbit.smarttasks.config.AiConfig
import org.alterbit.smarttasks.config.AppConfig
import org.alterbit.smarttasks.config.DatabaseConfig
import org.alterbit.smarttasks.config.JwtConfig
import org.alterbit.smarttasks.domain.model.Task
import org.alterbit.smarttasks.domain.model.TaskCategory
import org.alterbit.smarttasks.domain.model.TaskPriority
import org.alterbit.smarttasks.domain.model.TaskStatus
import org.alterbit.smarttasks.domain.model.User
import org.alterbit.smarttasks.domain.repository.Page
import org.alterbit.smarttasks.plugins.configureAuthentication
import org.alterbit.smarttasks.plugins.configureRouting
import org.alterbit.smarttasks.plugins.configureSerialization
import org.alterbit.smarttasks.plugins.configureStatusPages
import org.alterbit.smarttasks.service.AiPrioritizationService
import org.alterbit.smarttasks.service.AuthService
import org.alterbit.smarttasks.service.CategoryService
import org.alterbit.smarttasks.service.HealthService
import org.alterbit.smarttasks.service.TaskService
import org.alterbit.smarttasks.service.UserService
import org.koin.core.context.startKoin
import org.koin.core.context.stopKoin
import org.koin.dsl.module
import java.time.Instant
import java.util.Date
import java.util.UUID

// ── Test JWT / App configuration ──────────────────────────────────────────────

const val TEST_JWT_SECRET = "test-secret-key-that-is-sufficiently-long-for-hmac256"

val TEST_JWT_CONFIG = JwtConfig(
    secret = TEST_JWT_SECRET,
    issuer = "smart-task-manager",
    audience = "smart-task-manager-users",
    expirySeconds = 86400L,
)

val TEST_APP_CONFIG = AppConfig(
    jwt = TEST_JWT_CONFIG,
    database = DatabaseConfig(
        url = "jdbc:postgresql://localhost:5432/test",
        user = "test_user",
        password = "test_pass",
        poolMinSize = 1,
        poolMaxSize = 5,
    ),
    ai = AiConfig(
        apiUrl = "https://api.openai.com/v1",
        apiKey = "test-api-key",
        model = "gpt-4o",
        rateLimitPerMinute = 10,
        timeoutSeconds = 30L,
    ),
)

// ── Token factory ─────────────────────────────────────────────────────────────

/** Creates a signed JWT for the given [userId] that the test application will accept. */
fun testToken(userId: UUID = UUID.randomUUID()): String =
    JWT.create()
        .withIssuer(TEST_JWT_CONFIG.issuer)
        .withAudience(TEST_JWT_CONFIG.audience)
        .withClaim("userId", userId.toString())
        .withExpiresAt(Date.from(Instant.now().plusSeconds(86400)))
        .sign(Algorithm.HMAC256(TEST_JWT_SECRET))

// ── Domain model builders ─────────────────────────────────────────────────────

fun aUser(
    id: UUID = UUID.randomUUID(),
    email: String = "user@example.com",
    passwordHash: String = "hashed_password",
    displayName: String = "Test User",
    isActive: Boolean = true,
    createdAt: Instant = Instant.now(),
    updatedAt: Instant = Instant.now(),
) = User(
    id = id,
    email = email,
    passwordHash = passwordHash,
    displayName = displayName,
    isActive = isActive,
    createdAt = createdAt,
    updatedAt = updatedAt,
)

fun aTask(
    id: UUID = UUID.randomUUID(),
    userId: UUID = UUID.randomUUID(),
    title: String = "Test Task",
    description: String? = null,
    status: TaskStatus = TaskStatus.TODO,
    priority: TaskPriority = TaskPriority.MEDIUM,
    aiPriorityScore: Double? = null,
    categoryId: UUID? = null,
    dueDate: java.time.LocalDate? = null,
    createdAt: Instant = Instant.now(),
    updatedAt: Instant = Instant.now(),
) = Task(
    id = id,
    userId = userId,
    categoryId = categoryId,
    title = title,
    description = description,
    status = status,
    priority = priority,
    aiPriorityScore = aiPriorityScore,
    dueDate = dueDate,
    createdAt = createdAt,
    updatedAt = updatedAt,
)

fun aCategory(
    id: UUID = UUID.randomUUID(),
    userId: UUID = UUID.randomUUID(),
    name: String = "Test Category",
    colorHex: String? = "#3498DB",
    createdAt: Instant = Instant.now(),
) = TaskCategory(
    id = id,
    userId = userId,
    name = name,
    colorHex = colorHex,
    createdAt = createdAt,
)

fun <T> emptyPage(): Page<T> = Page(data = emptyList(), page = 1, limit = 20, total = 0L)

// ── Test application module ───────────────────────────────────────────────────

/**
 * Configures a Ktor [Application] for route-level unit tests.
 * Assumes that a Koin context has already been started globally by [withTestApp];
 * this function therefore only wires up plugins and routing — it does NOT call
 * `install(Koin)` (avoiding the GlobalContext lifecycle conflict between tests).
 */
fun Application.configureTestApp() {
    configureSerialization()
    configureAuthentication()   // reads JWT config via GlobalContext Koin
    configureStatusPages()
    configureRouting()          // reads services via GlobalContext Koin
}

// ── Convenience wrapper ────────────────────────────────────────────────────────

/**
 * Starts a fresh Koin context with the given mocked services, runs a
 * [testApplication] that calls [configureTestApp], invokes [block] with the
 * test [HttpClient], then stops Koin.
 *
 * Koin 4.x for Ktor resolves `Application.getKoin()` through [GlobalContext];
 * by managing the lifecycle here (outside the Ktor application) we avoid the
 * "KoinApplicationAlreadyStarted" deadlock that occurs when two consecutive
 * `install(Koin){}` calls race against the application-stop lifecycle hook.
 */
suspend fun withTestApp(
    taskService: TaskService = mockk(relaxed = true),
    categoryService: CategoryService = mockk(relaxed = true),
    userService: UserService = mockk(relaxed = true),
    authService: AuthService = mockk(relaxed = true),
    healthService: HealthService = mockk(relaxed = true),
    aiService: AiPrioritizationService = mockk(relaxed = true),
    block: suspend (io.ktor.client.HttpClient) -> Unit,
) {
    // Ensure any leftover Koin context from a previous test is removed first.
    runCatching { stopKoin() }

    startKoin {
        modules(
            module {
                single { TEST_APP_CONFIG }
                single<TaskService> { taskService }
                single<CategoryService> { categoryService }
                single<UserService> { userService }
                single<AuthService> { authService }
                single<HealthService> { healthService }
                single<AiPrioritizationService> { aiService }
            }
        )
    }

    try {
        testApplication {
            environment { config = MapApplicationConfig() }
            application { configureTestApp() }
            block(createClient { })
        }
    } finally {
        runCatching { stopKoin() }
    }
}
