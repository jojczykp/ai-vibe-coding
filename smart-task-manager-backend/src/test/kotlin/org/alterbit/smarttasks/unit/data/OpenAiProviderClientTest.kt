package org.alterbit.smarttasks.unit.data

import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.shouldBe
import io.ktor.client.*
import io.ktor.client.engine.mock.*
import io.ktor.client.plugins.contentnegotiation.*
import io.ktor.http.*
import io.ktor.serialization.kotlinx.json.*
import io.ktor.utils.io.*
import kotlinx.serialization.json.Json
import org.alterbit.smarttasks.data.ai.OpenAiProviderClient
import org.alterbit.smarttasks.unit.TEST_APP_CONFIG
import org.alterbit.smarttasks.unit.aTask
import java.util.UUID

/**
 * Unit tests for [OpenAiProviderClient].
 *
 * Uses Ktor's [MockEngine] to simulate OpenAI API responses without any real HTTP calls.
 */
class OpenAiProviderClientTest : DescribeSpec({

    val userId = UUID.randomUUID()
    val aiConfig = TEST_APP_CONFIG.ai

    fun buildClient(handler: MockRequestHandler): HttpClient =
        HttpClient(MockEngine) {
            engine {
                addHandler(handler)
            }
            install(ContentNegotiation) {
                json(Json { ignoreUnknownKeys = true })
            }
        }

    // ── Happy path ────────────────────────────────────────────────────────────

    describe("score") {

        it("should return a scored result for a single task when API responds with valid JSON") {
            val task = aTask()
            val mockScore = 75.5
            val mockReasoning = "High priority task due soon."

            val client = buildClient { request ->
                val responseBody = """
                    {
                      "choices": [
                        {
                          "message": {
                            "content": "{\"score\": $mockScore, \"reasoning\": \"$mockReasoning\"}"
                          }
                        }
                      ]
                    }
                """.trimIndent()
                respond(
                    content = ByteReadChannel(responseBody),
                    status = HttpStatusCode.OK,
                    headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString()),
                )
            }

            val openAiClient = OpenAiProviderClient(client, aiConfig)
            val results = openAiClient.score(listOf(task), userId)

            results shouldHaveSize 1
            results[0].taskId shouldBe task.id
            results[0].score shouldBe mockScore
            results[0].reasoning shouldBe mockReasoning
        }

        it("should score multiple tasks and return results for each") {
            val tasks = listOf(aTask(), aTask(), aTask())

            val client = buildClient { request ->
                val responseBody = """
                    {
                      "choices": [
                        {
                          "message": {
                            "content": "{\"score\": 50.0, \"reasoning\": \"Medium priority.\"}"
                          }
                        }
                      ]
                    }
                """.trimIndent()
                respond(
                    content = ByteReadChannel(responseBody),
                    status = HttpStatusCode.OK,
                    headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString()),
                )
            }

            val openAiClient = OpenAiProviderClient(client, aiConfig)
            val results = openAiClient.score(tasks, userId)

            results shouldHaveSize 3
        }

        it("should return empty list when task list is empty") {
            val client = buildClient { _ ->
                error("Should not be called for empty task list")
            }

            val openAiClient = OpenAiProviderClient(client, aiConfig)
            val results = openAiClient.score(emptyList(), userId)

            results.shouldBeEmpty()
        }

        it("should skip a task when the AI API call fails with a 500 error") {
            val tasks = listOf(aTask())

            val client = buildClient { _ ->
                respond(
                    content = ByteReadChannel("Internal Server Error"),
                    status = HttpStatusCode.InternalServerError,
                    headers = headersOf(HttpHeaders.ContentType, ContentType.Text.Plain.toString()),
                )
            }

            val openAiClient = OpenAiProviderClient(client, aiConfig)
            val results = openAiClient.score(tasks, userId)

            // Exception caught internally → task is skipped (mapNotNull)
            results.shouldBeEmpty()
        }

        it("should skip a task when the AI API returns invalid JSON") {
            val tasks = listOf(aTask())

            val client = buildClient { _ ->
                respond(
                    content = ByteReadChannel("""{"choices":[{"message":{"content":"not-json"}}]}"""),
                    status = HttpStatusCode.OK,
                    headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString()),
                )
            }

            val openAiClient = OpenAiProviderClient(client, aiConfig)
            val results = openAiClient.score(tasks, userId)

            // Deserialization failure caught → task skipped
            results.shouldBeEmpty()
        }

        it("should include the correct API URL and Authorization header in the request") {
            val task = aTask()
            var capturedUrl: String? = null
            var capturedAuthHeader: String? = null

            val client = buildClient { request ->
                capturedUrl = request.url.toString()
                capturedAuthHeader = request.headers[HttpHeaders.Authorization]
                respond(
                    content = ByteReadChannel("""
                        {"choices":[{"message":{"content":"{\"score\":80.0,\"reasoning\":\"test\"}"}}]}
                    """.trimIndent()),
                    status = HttpStatusCode.OK,
                    headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString()),
                )
            }

            val openAiClient = OpenAiProviderClient(client, aiConfig)
            openAiClient.score(listOf(task), userId)

            capturedUrl shouldBe "${aiConfig.apiUrl}/chat/completions"
            capturedAuthHeader shouldBe "Bearer ${aiConfig.apiKey}"
        }

        it("should handle a task with a due date and compute daysUntilDue") {
            val task = aTask(dueDate = java.time.LocalDate.now().plusDays(5))

            val client = buildClient { _ ->
                respond(
                    content = ByteReadChannel("""
                        {"choices":[{"message":{"content":"{\"score\":60.0,\"reasoning\":\"due soon\"}"}}]}
                    """.trimIndent()),
                    status = HttpStatusCode.OK,
                    headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString()),
                )
            }

            val openAiClient = OpenAiProviderClient(client, aiConfig)
            val results = openAiClient.score(listOf(task), userId)

            results shouldHaveSize 1
            results[0].score shouldBe 60.0
        }
    }
})
