package org.alterbit.smarttasks.e2e

import com.typesafe.config.ConfigFactory
import io.kotest.core.spec.IsolationMode
import io.kotest.core.spec.Spec
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.shouldNotBe
import io.ktor.server.application.Application
import io.ktor.server.config.HoconApplicationConfig
import io.ktor.server.engine.EmbeddedServer
import io.ktor.server.engine.applicationEnvironment
import io.ktor.server.engine.connector
import io.ktor.server.engine.embeddedServer
import io.ktor.server.netty.Netty
import io.restassured.RestAssured
import io.restassured.http.ContentType
import io.restassured.module.kotlin.extensions.Extract
import io.restassured.module.kotlin.extensions.Given
import io.restassured.module.kotlin.extensions.Then
import io.restassured.module.kotlin.extensions.When
import org.alterbit.smarttasks.module
import org.hamcrest.Matchers.equalTo
import org.testcontainers.containers.PostgreSQLContainer

/**
 * End-to-end happy path test for the Smart Task Manager.
 *
 * Starts a real Ktor/Netty server on a random free port backed by a
 * Testcontainers PostgreSQL database.  REST Assured drives every step
 * over real HTTP so nothing is mocked.
 *
 * Design notes:
 * - The application starts via the **real** `Application::module` — identical to the
 *   production startup path.  The test knows nothing about Koin, AppConfig,
 *   DatabaseFactory, or any internal wiring.
 * - DB connection details are injected as JVM system properties before the server
 *   starts.  HOCON's `${?DB_URL}` / `${?DB_USER}` / `${?DB_PASSWORD}` substitutions
 *   are resolved from system properties by Typesafe Config, so the real
 *   `loadAppConfig()` transparently connects to the Testcontainers database.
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

        it("Step 1: should register Alice and return 201") {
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

        it("Step 2: should login with Alice's credentials and return a JWT token") {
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

        // 2. Build an application config that injects the Testcontainers DB
        //    coordinates directly as Ktor config keys, bypassing HOCON substitution.
        //
        //    Background: the simple embeddedServer(Netty, port=0, module=...) shorthand
        //    creates an ApplicationEnvironment with an empty MapApplicationConfig, so
        //    loadAppConfig() falls back to hardcoded localhost defaults.  Supplying an
        //    explicit environment fixes this.
        //
        //    We use Typesafe Config's withFallback to layer test-specific overrides on
        //    top of the full application.conf (JWT, AI, Swagger settings remain intact).
        //    ktor.application.modules is shadowed to [] to prevent Ktor from calling
        //    Application::module a second time via the config list (it is already called
        //    once via the explicit `module` lambda), which would throw
        //    DuplicatePluginException when Koin is installed the second time.
        val overrides = ConfigFactory.parseMap(
            mapOf(
                "database.url"             to postgres.jdbcUrl,
                "database.user"            to postgres.username,
                "database.password"        to postgres.password,
                "ktor.application.modules" to emptyList<String>(),
            )
        )
        val testConfig = HoconApplicationConfig(overrides.withFallback(ConfigFactory.load()))

        // 3. Start the REAL application — identical to production startup.
        //    No Koin modules, no AppConfig construction, no DatabaseFactory
        //    calls in this test; all wiring happens inside Application::module.
        val server = embeddedServer(
            factory     = Netty,
            environment = applicationEnvironment { config = testConfig },
            configure   = { connector { port = 0 } },
            module      = Application::module,
        )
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
}
