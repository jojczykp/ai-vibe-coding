package org.alterbit.smarttasks.service

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.alterbit.smarttasks.config.AiConfig
import org.alterbit.smarttasks.data.ai.OpenAiProviderClient
import org.alterbit.smarttasks.domain.client.AiProviderClient
import org.alterbit.smarttasks.domain.exception.RateLimitExceededException
import org.alterbit.smarttasks.domain.model.AiPrioritizationLog
import org.alterbit.smarttasks.domain.model.Task
import org.alterbit.smarttasks.domain.repository.AiLogRepository
import org.alterbit.smarttasks.domain.repository.TaskRepository
import org.slf4j.LoggerFactory
import java.time.Instant
import java.time.temporal.ChronoUnit
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/** Duration of the sliding window used for per-user AI call rate limiting, in seconds. */
const val RATE_LIMIT_WINDOW_SECONDS = 60L

class AiPrioritizationService(
    private val taskRepository: TaskRepository,
    private val aiLogRepository: AiLogRepository,
    private val aiClient: AiProviderClient,
    private val aiConfig: AiConfig,
    private val scope: CoroutineScope,
) {
    private val log = LoggerFactory.getLogger(AiPrioritizationService::class.java)
    private val rateLimitWindows = ConcurrentHashMap<UUID, ArrayDeque<Instant>>()

    /**
     * Enqueues AI prioritization for a single task in a fire-and-forget coroutine.
     *
     * The rate limit is checked synchronously before the coroutine is launched, so
     * [RateLimitExceededException] is thrown on the calling thread if the limit is exceeded.
     * If the rate limit is not exceeded, this function returns immediately — the AI provider call
     * and the subsequent [TaskRepository.updateAiScore] happen in a background coroutine on [scope].
     *
     * If the task is deleted between enqueueing and execution, or if the AI provider call fails,
     * the failure is logged and the task's [org.alterbit.smarttasks.domain.model.Task.aiPriorityScore]
     * is left unchanged.
     *
     * @param taskId The UUID of the task to score.
     * @param userId The authenticated user; used to scope the DB lookup and the rate-limit counter.
     * @throws RateLimitExceededException if the user has exceeded the configured AI call rate limit.
     */
    fun enqueueTask(taskId: UUID, userId: UUID) {
        checkRateLimit(userId)
        scope.launch {
            try {
                val task = taskRepository.findById(taskId, userId) ?: run {
                    log.warn("Task $taskId not found for AI prioritization")
                    return@launch
                }
                prioritize(listOf(task), userId)
            } catch (e: Exception) {
                log.error("AI prioritization failed for task $taskId", e)
            }
        }
    }

    /**
     * Enqueues AI prioritization for a batch of tasks in a fire-and-forget coroutine.
     *
     * The rate limit is checked synchronously before the coroutine is launched. If the limit is
     * not exceeded, this function returns immediately with the number of tasks that were passed in.
     * The return value reflects the number of tasks **enqueued**, not the number of tasks that will
     * ultimately be scored — scoring may fail for individual tasks without affecting others in the
     * batch.
     *
     * Failures during the batch execution are logged and silently dropped; no partial result is
     * reported back to the caller.
     *
     * @param tasks The list of tasks to score; typically all non-archived tasks for [userId].
     * @param userId The authenticated user; used to scope the rate-limit counter.
     * @return The number of tasks passed in (i.e. `tasks.size`), regardless of scoring outcome.
     * @throws RateLimitExceededException if the user has exceeded the configured AI call rate limit.
     */
    fun enqueueAll(tasks: List<Task>, userId: UUID): Int {
        checkRateLimit(userId)
        scope.launch {
            try {
                prioritize(tasks, userId)
            } catch (e: Exception) {
                log.error("AI prioritization failed for batch of ${tasks.size} tasks", e)
            }
        }
        return tasks.size
    }

    private suspend fun prioritize(tasks: List<Task>, userId: UUID) {
        val results = aiClient.score(tasks, userId)
        val taskMap = tasks.associateBy { it.id }

        for (result in results) {
            val task = taskMap[result.taskId] ?: continue
            val clampedScore = result.score.coerceIn(0.0, 100.0)
            taskRepository.updateAiScore(task.id, userId, clampedScore)
            aiLogRepository.save(
                AiPrioritizationLog(
                    id = UUID.randomUUID(),
                    taskId = task.id,
                    userId = userId,
                    inputSnapshot = buildInputSnapshotJson(task),
                    scoreOutput = clampedScore,
                    reasoning = result.reasoning,
                    modelVersion = aiConfig.model,
                    triggeredAt = Instant.now(),
                )
            )
            log.info("Task ${task.id} scored $clampedScore by AI")
        }
    }

    private fun buildInputSnapshotJson(task: Task): String {
        val snapshot = OpenAiProviderClient.AiInputSnapshot(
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
        return Json.encodeToString(snapshot)
    }

    private fun checkRateLimit(userId: UUID) {
        val now = Instant.now()
        val windowStart = now.minus(RATE_LIMIT_WINDOW_SECONDS, ChronoUnit.SECONDS)
        val calls = rateLimitWindows.getOrPut(userId) { ArrayDeque() }
        calls.removeIf { it.isBefore(windowStart) }
        if (calls.size >= aiConfig.rateLimitPerMinute) {
            throw RateLimitExceededException(
                "Rate limit exceeded: max ${aiConfig.rateLimitPerMinute} AI calls per minute"
            )
        }
        calls.addLast(now)
    }
}

