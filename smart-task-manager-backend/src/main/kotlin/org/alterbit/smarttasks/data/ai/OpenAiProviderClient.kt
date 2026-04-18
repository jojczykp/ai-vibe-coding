package org.alterbit.smarttasks.data.ai

import io.ktor.client.*
import io.ktor.client.call.*
import io.ktor.client.request.*
import io.ktor.http.*
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import org.alterbit.smarttasks.config.AiConfig
import org.alterbit.smarttasks.domain.client.AiProviderClient
import org.alterbit.smarttasks.domain.client.AiScoreResult
import org.alterbit.smarttasks.domain.model.Task
import org.slf4j.LoggerFactory
import java.time.Instant
import java.time.temporal.ChronoUnit
import java.util.UUID

/**
 * OpenAI-compatible implementation of [AiProviderClient].
 * All HTTP communication is contained here; the service layer sees only the domain interface.
 */
class OpenAiProviderClient(
    private val httpClient: HttpClient,
    private val aiConfig: AiConfig,
) : AiProviderClient {

    private val log = LoggerFactory.getLogger(OpenAiProviderClient::class.java)

    override suspend fun score(tasks: List<Task>, userId: UUID): List<AiScoreResult> =
        tasks.mapNotNull { task ->
            val input = buildInputSnapshot(task)
            val result = callAiProvider(input)
            result?.let {
                AiScoreResult(
                    taskId = task.id,
                    score = it.score,
                    reasoning = it.reasoning,
                )
            }
        }

    private suspend fun callAiProvider(input: AiInputSnapshot): RawAiScoreResult? {
        return try {
            val systemPrompt = """
                You are a task prioritization assistant. Given a task's details, respond ONLY with a JSON object:
                {"score": <float 0.0-100.0>, "reasoning": "<one sentence>"}
                Higher score means higher priority.
            """.trimIndent()

            val userMessage = "Task: ${Json.encodeToString(input)}"

            val response = httpClient.post("${aiConfig.apiUrl}/chat/completions") {
                header(HttpHeaders.Authorization, "Bearer ${aiConfig.apiKey}")
                contentType(ContentType.Application.Json)
                setBody(
                    buildJsonObject {
                        put("model", aiConfig.model)
                        putJsonArray("messages") {
                            add(buildJsonObject {
                                put("role", "system")
                                put("content", systemPrompt)
                            })
                            add(buildJsonObject {
                                put("role", "user")
                                put("content", userMessage)
                            })
                        }
                        putJsonObject("response_format") {
                            put("type", "json_object")
                        }
                    }
                )
            }

            val raw = response.body<JsonObject>()
            val content = raw["choices"]!!
                .jsonArray
                .first()
                .jsonObject["message"]!!
                .jsonObject["content"]!!
                .jsonPrimitive.content
            Json.decodeFromString<RawAiScoreResult>(content)
        } catch (e: Exception) {
            log.warn("AI provider call failed: ${e.message}")
            null
        }
    }

    private fun buildInputSnapshot(task: Task): AiInputSnapshot = AiInputSnapshot(
        title = task.title,
        description = task.description,
        priority = task.priority.name,
        status = task.status.name,
        daysUntilDue = task.dueDate?.let {
            ChronoUnit.DAYS.between(
                Instant.now().atZone(java.time.ZoneOffset.UTC).toLocalDate(),
                it,
            ).toInt()
        },
        taskAgeInDays = ChronoUnit.DAYS.between(task.createdAt, Instant.now()).toInt(),
    )

    @Serializable
    data class AiInputSnapshot(
        val title: String,
        val description: String?,
        val priority: String,
        val status: String,
        val daysUntilDue: Int?,
        val taskAgeInDays: Int,
    )

    /** Raw deserialization target for the AI provider JSON response. */
    @Serializable
    data class RawAiScoreResult(val score: Double, val reasoning: String?)
}
