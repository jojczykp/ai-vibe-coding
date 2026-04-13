package org.alterbit.smarttasks.service

import io.ktor.client.*
import io.ktor.client.call.*
import io.ktor.client.request.*
import io.ktor.http.*
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.alterbit.smarttasks.config.AiConfig
import org.alterbit.smarttasks.domain.model.AiPrioritizationLog
import org.alterbit.smarttasks.domain.model.Task
import org.alterbit.smarttasks.domain.repository.AiLogRepository
import org.alterbit.smarttasks.domain.repository.TaskRepository
import org.slf4j.LoggerFactory
import java.time.Instant
import java.time.temporal.ChronoUnit
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

class AiPrioritizationService(
    private val taskRepository: TaskRepository,
    private val aiLogRepository: AiLogRepository,
    private val httpClient: HttpClient,
    private val aiConfig: AiConfig,
) {
    private val log = LoggerFactory.getLogger(AiPrioritizationService::class.java)
    private val rateLimitWindows = ConcurrentHashMap<UUID, ArrayDeque<Instant>>()
    private val scope = CoroutineScope(Dispatchers.IO)

    fun enqueueTask(taskId: UUID, userId: UUID) {
        checkRateLimit(userId)
        scope.launch {
            try {
                val task = taskRepository.findById(taskId, userId) ?: run {
                    log.warn("Task $taskId not found for AI prioritization")
                    return@launch
                }
                prioritize(task, userId)
            } catch (e: Exception) {
                log.error("AI prioritization failed for task $taskId", e)
            }
        }
    }

    fun enqueueAll(tasks: List<Task>, userId: UUID): Int {
        checkRateLimit(userId)
        tasks.forEach { task ->
            scope.launch {
                try {
                    prioritize(task, userId)
                } catch (e: Exception) {
                    log.error("AI prioritization failed for task ${task.id}", e)
                }
            }
        }
        return tasks.size
    }

    private suspend fun prioritize(task: Task, userId: UUID) {
        val inputSnapshot = buildInputSnapshot(task)
        val result = callAiProvider(inputSnapshot) ?: return

        val clampedScore = result.score.coerceIn(0.0, 100.0)
        taskRepository.updateAiScore(task.id, clampedScore)
        aiLogRepository.save(
            AiPrioritizationLog(
                id = UUID.randomUUID(),
                taskId = task.id,
                userId = userId,
                inputSnapshot = Json.encodeToString(inputSnapshot),
                scoreOutput = clampedScore,
                reasoning = result.reasoning,
                modelVersion = aiConfig.model,
                triggeredAt = Instant.now(),
            )
        )
        log.info("Task ${task.id} scored $clampedScore by AI")
    }

    private suspend fun callAiProvider(input: AiInputSnapshot): AiScoreResult? {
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
                    mapOf(
                        "model" to aiConfig.model,
                        "messages" to listOf(
                            mapOf("role" to "system", "content" to systemPrompt),
                            mapOf("role" to "user", "content" to userMessage),
                        ),
                        "response_format" to mapOf("type" to "json_object"),
                    )
                )
            }

            val raw = response.body<Map<String, Any>>()
            @Suppress("UNCHECKED_CAST")
            val content = ((raw["choices"] as List<Map<String, Any>>)
                .first()["message"] as Map<String, Any>)["content"] as String
            Json.decodeFromString<AiScoreResult>(content)
        } catch (e: Exception) {
            log.warn("AI provider call failed: ${e.message}")
            null
        }
    }

    private fun checkRateLimit(userId: UUID) {
        val now = Instant.now()
        val windowStart = now.minus(60, ChronoUnit.SECONDS)
        val calls = rateLimitWindows.getOrPut(userId) { ArrayDeque() }
        calls.removeIf { it.isBefore(windowStart) }
        check(calls.size < aiConfig.rateLimitPerMinute) {
            "Rate limit exceeded: max ${aiConfig.rateLimitPerMinute} AI calls per minute"
        }
        calls.addLast(now)
    }

    private fun buildInputSnapshot(task: Task) = AiInputSnapshot(
        title = task.title,
        description = task.description,
        priority = task.priority.name,
        status = task.status.name,
        daysUntilDue = task.dueDate?.let {
            ChronoUnit.DAYS.between(Instant.now().atZone(java.time.ZoneOffset.UTC).toLocalDate(), it).toInt()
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

    @Serializable
    data class AiScoreResult(val score: Double, val reasoning: String)
}

