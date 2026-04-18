package org.alterbit.smarttasks.e2e

import io.kotest.core.spec.IsolationMode
import io.kotest.core.spec.Spec
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.shouldNotBe
import io.ktor.client.HttpClient
import io.ktor.client.engine.cio.CIO
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.application.Application
import io.ktor.server.application.ApplicationStopped
import io.ktor.server.application.install
import io.ktor.server.engine.EmbeddedServer
import io.ktor.server.engine.embeddedServer
import io.ktor.server.netty.Netty
import io.restassured.RestAssured
import io.restassured.http.ContentType
import io.restassured.module.kotlin.extensions.Extract
import io.restassured.module.kotlin.extensions.Given
import io.restassured.module.kotlin.extensions.Then
import io.restassured.module.kotlin.extensions.When
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.serialization.json.Json
import org.alterbit.smarttasks.config.AiConfig
import org.alterbit.smarttasks.config.AppConfig
import org.alterbit.smarttasks.config.DatabaseConfig
import org.alterbit.smarttasks.config.DatabaseFactory
import org.alterbit.smarttasks.config.JwtConfig
import org.alterbit.smarttasks.data.ai.OpenAiProviderClient
import org.alterbit.smarttasks.data.repository.ExposedAiLogRepository
import org.alterbit.smarttasks.data.repository.ExposedCategoryRepository
import org.alterbit.smarttasks.data.repository.ExposedTaskRepository
import org.alterbit.smarttasks.data.repository.ExposedUserRepository
import org.alterbit.smarttasks.domain.client.AiProviderClient
import org.alterbit.smarttasks.domain.repository.AiLogRepository
import org.alterbit.smarttasks.domain.repository.CategoryRepository
import org.alterbit.smarttasks.domain.repository.TaskRepository
import org.alterbit.smarttasks.domain.repository.UserRepository
import org.alterbit.smarttasks.plugins.configureAuthentication
import org.alterbit.smarttasks.plugins.configureOpenApi
import org.alterbit.smarttasks.plugins.configureRouting
import org.alterbit.smarttasks.plugins.configureSerialization
import org.alterbit.smarttasks.plugins.configureStatusPages
import org.alterbit.smarttasks.service.AiPrioritizationService
import org.alterbit.smarttasks.service.AuthService
import org.alterbit.smarttasks.service.CategoryService
import org.alterbit.smarttasks.service.HealthService
import org.alterbit.smarttasks.service.TaskService
import org.alterbit.smarttasks.service.UserService
import org.hamcrest.Matchers.equalTo
import org.koin.dsl.module
import org.koin.ktor.plugin.Koin
import org.koin.logger.slf4jLogger
import org.testcontainers.containers.PostgreSQLContainer

/**
 * End-to-end happy path test for the Smart Task Manager.
 *
 * Starts a real Ktor/Netty server on a random free port backed by a
 * Testcontainers PostgreSQL database.  REST Assured drives every step
 * over real HTTP so nothing is mocked.
 *
 * Design notes:
 * - `AppConfig` is constructed directly from the container coordinates, bypassing
 *   HOCON / ConfigFactory entirely — no caching surprises across tests.
 * - `isolationMode = SingleInstance` is set in the `init` block so Kotest creates
 *   exactly one spec instance and runs all seven steps in order on the same server.
 * - Server startup and REST Assured wiring live in `beforeSpec`; teardown in `afterSpec`.
 *
 * Steps (executed in declaration order; state flows through mutable vars):
 *   1. Register alice
 *   2. Login → extract JWT token
 *   3. Create a "Work" category → extract categoryId
 *   4. Create "Write API docs" task → extract taskId
 *   5. List tasks → assert task appears
 *   6. Get task by id → assert fields
 *   7. Update task title → assert changed field
 */
class HappyPathE2ETest : DescribeSpec({

    // ── Mutable state shared across ordered steps ─────────────────────────────
    var token      = ""
    var categoryId = ""
    var taskId     = ""

    // ─────────────────────────────────────────────────────────────────────────
    describe("Happy path demo scenario") {

        it("Step 1: should register alice and return 201") {
            Given {
                contentType(ContentType.JSON)
                body("""{"email":"alice@example.com","password":"s3cr3tpass","displayName":"Alice"}""")
            } When {
                post("/auth/register")
            } Then {
                statusCode(201)
                body("email",       equalTo("alice@example.com"))
                body("displayName", equalTo("Alice"))
                body("isActive",    equalTo(true))
            }
        }

        it("Step 2: should login with alice's credentials and return a JWT token") {
            token = Given {
                contentType(ContentType.JSON)
                body("""{"email":"alice@example.com","password":"s3cr3tpass"}""")
            } When {
                post("/auth/login")
            } Then {
                statusCode(200)
            } Extract {
                path("token")
            }

            token shouldNotBe ""
        }

        it("Step 3: should create a Work category and return 201 with an id") {
            categoryId = Given {
                contentType(ContentType.JSON)
                header("Authorization", "Bearer $token")
                body("""{"name":"Work","colorHex":"#FF5733"}""")
            } When {
                post("/categories")
            } Then {
                statusCode(201)
                body("name",     equalTo("Work"))
                body("colorHex", equalTo("#FF5733"))
            } Extract {
                path("id")
            }

            categoryId shouldNotBe ""
        }

        it("Step 4: should create task 'Write API docs' under the Work category and return 201") {
            taskId = Given {
                contentType(ContentType.JSON)
                header("Authorization", "Bearer $token")
                body(
                    """
                    {
                      "title":       "Write API docs",
                      "description": "Document all endpoints",
                      "priority":    "HIGH",
                      "categoryId":  "$categoryId",
                      "dueDate":     "2026-04-20"
                    }
                    """.trimIndent()
                )
            } When {
                post("/tasks")
            } Then {
                statusCode(201)
                body("title",      equalTo("Write API docs"))
                body("priority",   equalTo("HIGH"))
                body("status",     equalTo("TODO"))
                body("dueDate",    equalTo("2026-04-20"))
                body("categoryId", equalTo(categoryId))
            } Extract {
                path("id")
            }

            taskId shouldNotBe ""
        }

        it("Step 5: should list tasks and include the newly created task") {
            val titles: List<String> = Given {
                header("Authorization", "Bearer $token")
            } When {
                get("/tasks")
            } Then {
                statusCode(200)
            } Extract {
                path("data.title")
            }

            titles shouldContain "Write API docs"
        }

        it("Step 6: should get the task by id and return correct fields") {
            Given {
                header("Authorization", "Bearer $token")
            } When {
                get("/tasks/$taskId")
            } Then {
                statusCode(200)
                body("id",          equalTo(taskId))
                body("title",       equalTo("Write API docs"))
                body("description", equalTo("Document all endpoints"))
                body("priority",    equalTo("HIGH"))
                body("status",      equalTo("TODO"))
                body("dueDate",     equalTo("2026-04-20"))
                body("categoryId",  equalTo(categoryId))
            }
        }

        it("Step 7: should update the task title and return 200 with the revised title") {
            Given {
                contentType(ContentType.JSON)
                header("Authorization", "Bearer $token")
                body("""{"title":"Write API docs (revised)"}""")
            } When {
                put("/tasks/$taskId")
            } Then {
                statusCode(200)
                body("id",    equalTo(taskId))
                body("title", equalTo("Write API docs (revised)"))
                // other fields must be preserved
                body("priority",   equalTo("HIGH"))
                body("status",     equalTo("TODO"))
                body("categoryId", equalTo(categoryId))
            }
        }
    }

}) {
    // ── One instance for all seven steps ──────────────────────────────────────
    //
    // Kotest 6 defaults to InstancePerLeaf for DescribeSpec: a fresh class
    // instance (and therefore fresh state variables) would be created for every
    // `it` block, so Step 2 would never see the token written by Step 1, etc.
    // Assigning SingleInstance here tells the runner to keep a single instance
    // alive for the whole spec, letting the steps share `token`, `categoryId`,
    // and `taskId` through the closure.
    init {
        isolationMode = IsolationMode.SingleInstance
    }

    // ── Private infra state ───────────────────────────────────────────────────

    private lateinit var postgres: PostgreSQLContainer<Nothing>
    private var embeddedServerRef: EmbeddedServer<*, *>? = null

    // ── beforeSpec: start container + server, wire REST Assured ──────────────

    override suspend fun beforeSpec(spec: Spec) {

        // 1. Fresh PostgreSQL container for this spec run
        postgres = PostgreSQLContainer<Nothing>("postgres:16").apply {
            withDatabaseName("smart_tasks_e2e")
            withUsername("e2e_user")
            withPassword("e2e_pass")
            start()
        }

        // 2. Build AppConfig directly from container coordinates.
        //    This completely bypasses HOCON / ConfigFactory.load(), eliminating
        //    any risk of reading a stale cached config from earlier specs.
        val appConfig = AppConfig(
            jwt = JwtConfig(
                secret       = "test-secret-key-that-is-sufficiently-long-for-hmac256",
                issuer       = "smart-task-manager",
                audience     = "smart-task-manager-users",
                expirySeconds = 86400L,
            ),
            database = DatabaseConfig(
                url         = postgres.jdbcUrl,
                user        = postgres.username,
                password    = postgres.password,
                poolMinSize = 1,
                poolMaxSize = 5,
            ),
            ai = AiConfig(
                apiUrl             = "https://api.openai.com/v1",
                apiKey             = "",
                model              = "gpt-4o",
                rateLimitPerMinute = 10,
                timeoutSeconds     = 30L,
            ),
        )

        // 3. Start Ktor on a random free port, wiring Koin with the test config
        //    instead of going through loadAppConfig() / application.conf.
        val server = embeddedServer(Netty, port = 0) {
            configureE2eApp(appConfig)
        }
        server.start(wait = false)

        // 4. resolvedConnectors() is suspend — beforeSpec is too, so no runBlocking needed
        val port = server.engine.resolvedConnectors().first().port

        // 5. Wire REST Assured
        RestAssured.baseURI = "http://localhost"
        RestAssured.port    = port
        RestAssured.enableLoggingOfRequestAndResponseIfValidationFails()

        embeddedServerRef = server
    }

    // ── afterSpec: stop server + container, clean up ─────────────────────────

    override suspend fun afterSpec(spec: Spec) {
        runCatching { embeddedServerRef?.stop(gracePeriodMillis = 0, timeoutMillis = 0) }
        runCatching { if (::postgres.isInitialized) postgres.stop() }
    }

    // ── Full application wiring with injected config ──────────────────────────

    private fun Application.configureE2eApp(appConfig: AppConfig) {
        val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        monitor.subscribe(ApplicationStopped) { applicationScope.cancel() }

        install(Koin) {
            slf4jLogger()
            modules(
                module {
                    single { appConfig }
                    single { applicationScope }
                    single<UserRepository>     { ExposedUserRepository() }
                    single<CategoryRepository> { ExposedCategoryRepository() }
                    single<TaskRepository>     { ExposedTaskRepository() }
                    single<AiLogRepository>    { ExposedAiLogRepository() }
                    single {
                        HttpClient(CIO) {
                            install(ContentNegotiation) {
                                json(Json { ignoreUnknownKeys = true })
                            }
                            engine { requestTimeout = appConfig.ai.timeoutSeconds * 1000 }
                        }
                    }
                    single<AiProviderClient> { OpenAiProviderClient(get(), appConfig.ai) }
                    single { AuthService(appConfig.jwt) }
                    single { UserService(get()) }
                    single { CategoryService(get()) }
                    single { TaskService(get(), get()) }
                    single { AiPrioritizationService(get(), get(), get(), appConfig.ai, get()) }
                    single { HealthService() }
                }
            )
        }

        DatabaseFactory.init(appConfig.database)   // Flyway migrations + Exposed connect
        configureSerialization()
        configureAuthentication()
        configureStatusPages()
        configureRouting()
        configureOpenApi()
    }
}
