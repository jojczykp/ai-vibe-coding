package org.alterbit.smarttasks.unit.service

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import io.mockk.*
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.alterbit.smarttasks.config.AiConfig
import org.alterbit.smarttasks.domain.client.AiProviderClient
import org.alterbit.smarttasks.domain.client.AiScoreResult
import org.alterbit.smarttasks.domain.exception.RateLimitExceededException
import org.alterbit.smarttasks.domain.model.AiPrioritizationLog
import org.alterbit.smarttasks.domain.model.Task
import org.alterbit.smarttasks.domain.model.TaskPriority
import org.alterbit.smarttasks.domain.model.TaskStatus
import org.alterbit.smarttasks.domain.repository.AiLogRepository
import org.alterbit.smarttasks.domain.repository.TaskRepository
import org.alterbit.smarttasks.service.AiPrioritizationService
import org.alterbit.smarttasks.service.RATE_LIMIT_WINDOW_SECONDS
import java.time.Instant
import java.time.temporal.ChronoUnit
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

// ── Builders ──────────────────────────────────────────────────────────────────

private fun aTask(
    id: UUID = UUID.randomUUID(),
    userId: UUID = UUID.randomUUID(),
) = Task(
    id = id,
    userId = userId,
    categoryId = null,
    title = "Test Task",
    description = null,
    status = TaskStatus.TODO,
    priority = TaskPriority.MEDIUM,
    aiPriorityScore = null,
    dueDate = null,
    createdAt = Instant.now(),
    updatedAt = Instant.now(),
)

private fun anAiConfig(rateLimitPerMinute: Int = 10) = AiConfig(
    apiUrl = "https://api.openai.com",
    apiKey = "test-key",
    model = "gpt-4",
    rateLimitPerMinute = rateLimitPerMinute,
    timeoutSeconds = 30L,
)

// ── Helpers ───────────────────────────────────────────────────────────────────

/**
 * Access the private [rateLimitWindows] field via reflection so we can
 * pre-populate it with timestamps for window-expiry tests.
 */
@Suppress("UNCHECKED_CAST")
private fun rateLimitWindowsOf(
    service: AiPrioritizationService,
): ConcurrentHashMap<UUID, ArrayDeque<Instant>> =
    AiPrioritizationService::class.java
        .getDeclaredField("rateLimitWindows")
        .apply { isAccessible = true }
        .get(service) as ConcurrentHashMap<UUID, ArrayDeque<Instant>>

// ── Tests ─────────────────────────────────────────────────────────────────────

class AiPrioritizationServiceTest : DescribeSpec({

    // Dispatchers.Unconfined causes launched coroutines to run eagerly in the
    // calling thread, so MockK stubs complete synchronously and we can use
    // coVerify immediately after enqueueTask / enqueueAll.
    val testScope = CoroutineScope(Dispatchers.Unconfined)

    val taskRepository = mockk<TaskRepository>()
    val aiLogRepository = mockk<AiLogRepository>()
    val aiClient = mockk<AiProviderClient>()

    beforeTest {
        clearMocks(taskRepository, aiLogRepository, aiClient)
    }

    // ── enqueueTask ───────────────────────────────────────────────────────────

    describe("enqueueTask") {

        it("should return immediately and schedule AI scoring for the task") {
            val userId = UUID.randomUUID()
            val taskId = UUID.randomUUID()
            val task = aTask(id = taskId, userId = userId)
            val aiConfig = anAiConfig()

            coEvery { taskRepository.findById(taskId, userId) } returns task
            coEvery { aiClient.score(listOf(task), userId) } returns
                listOf(AiScoreResult(taskId, 75.0, "High urgency"))
            coEvery { taskRepository.updateAiScore(taskId, userId, 75.0) } returns true
            coEvery { aiLogRepository.save(any()) } returnsArgument 0

            val service = AiPrioritizationService(taskRepository, aiLogRepository, aiClient, aiConfig, testScope)

            // must not throw; with Unconfined dispatcher the async work runs synchronously
            service.enqueueTask(taskId, userId)

            coVerify(exactly = 1) { taskRepository.findById(taskId, userId) }
            coVerify(exactly = 1) { aiClient.score(listOf(task), userId) }
            coVerify(exactly = 1) { taskRepository.updateAiScore(taskId, userId, 75.0) }
            coVerify(exactly = 1) { aiLogRepository.save(any()) }
        }

        it("should handle task not found gracefully without throwing") {
            val userId = UUID.randomUUID()
            val taskId = UUID.randomUUID()
            val aiConfig = anAiConfig()

            coEvery { taskRepository.findById(taskId, userId) } returns null

            val service = AiPrioritizationService(taskRepository, aiLogRepository, aiClient, aiConfig, testScope)

            // must not throw even though task is missing
            service.enqueueTask(taskId, userId)

            coVerify(exactly = 1) { taskRepository.findById(taskId, userId) }
            coVerify(exactly = 0) { aiClient.score(any(), any()) }
        }

        it("should clamp AI score to 100 when provider returns a score above the maximum") {
            val userId = UUID.randomUUID()
            val taskId = UUID.randomUUID()
            val task = aTask(id = taskId, userId = userId)
            val aiConfig = anAiConfig()

            coEvery { taskRepository.findById(taskId, userId) } returns task
            coEvery { aiClient.score(listOf(task), userId) } returns
                listOf(AiScoreResult(taskId, 150.0, null))
            coEvery { taskRepository.updateAiScore(taskId, userId, 100.0) } returns true
            coEvery { aiLogRepository.save(any()) } returnsArgument 0

            val service = AiPrioritizationService(taskRepository, aiLogRepository, aiClient, aiConfig, testScope)
            service.enqueueTask(taskId, userId)

            coVerify { taskRepository.updateAiScore(taskId, userId, 100.0) }
        }

        it("should clamp AI score to 0 when provider returns a negative score") {
            val userId = UUID.randomUUID()
            val taskId = UUID.randomUUID()
            val task = aTask(id = taskId, userId = userId)
            val aiConfig = anAiConfig()

            coEvery { taskRepository.findById(taskId, userId) } returns task
            coEvery { aiClient.score(listOf(task), userId) } returns
                listOf(AiScoreResult(taskId, -10.0, null))
            coEvery { taskRepository.updateAiScore(taskId, userId, 0.0) } returns true
            coEvery { aiLogRepository.save(any()) } returnsArgument 0

            val service = AiPrioritizationService(taskRepository, aiLogRepository, aiClient, aiConfig, testScope)
            service.enqueueTask(taskId, userId)

            coVerify { taskRepository.updateAiScore(taskId, userId, 0.0) }
        }
    }

    // ── enqueueAll ────────────────────────────────────────────────────────────

    describe("enqueueAll") {

        it("should return the count of tasks passed and schedule scoring for all of them") {
            val userId = UUID.randomUUID()
            val tasks = listOf(
                aTask(userId = userId),
                aTask(userId = userId),
                aTask(userId = userId),
            )
            val aiConfig = anAiConfig()
            val results = tasks.map { AiScoreResult(it.id, 50.0, null) }

            coEvery { aiClient.score(tasks, userId) } returns results
            coEvery { taskRepository.updateAiScore(any(), userId, 50.0) } returns true
            coEvery { aiLogRepository.save(any()) } returnsArgument 0

            val service = AiPrioritizationService(taskRepository, aiLogRepository, aiClient, aiConfig, testScope)

            val count = service.enqueueAll(tasks, userId)

            count shouldBe 3
            coVerify(exactly = 1) { aiClient.score(tasks, userId) }
        }

        it("should return 0 when task list is empty") {
            val userId = UUID.randomUUID()
            val aiConfig = anAiConfig()

            coEvery { aiClient.score(emptyList(), userId) } returns emptyList()

            val service = AiPrioritizationService(taskRepository, aiLogRepository, aiClient, aiConfig, testScope)

            val count = service.enqueueAll(emptyList(), userId)

            count shouldBe 0
        }
    }

    // ── rate limiting ─────────────────────────────────────────────────────────

    describe("rate limiting") {

        it("should allow calls up to the configured limit per minute") {
            val userId = UUID.randomUUID()
            val aiConfig = anAiConfig(rateLimitPerMinute = 3)
            val service = AiPrioritizationService(taskRepository, aiLogRepository, aiClient, aiConfig, testScope)

            coEvery { taskRepository.findById(any(), userId) } returns null

            // 3 calls should all succeed
            repeat(3) { service.enqueueTask(UUID.randomUUID(), userId) }
        }

        it("should throw RateLimitExceededException when limit is exceeded within the window") {
            val userId = UUID.randomUUID()
            val aiConfig = anAiConfig(rateLimitPerMinute = 2)
            val service = AiPrioritizationService(taskRepository, aiLogRepository, aiClient, aiConfig, testScope)

            coEvery { taskRepository.findById(any(), userId) } returns null

            service.enqueueTask(UUID.randomUUID(), userId)
            service.enqueueTask(UUID.randomUUID(), userId)

            shouldThrow<RateLimitExceededException> {
                service.enqueueTask(UUID.randomUUID(), userId)
            }
        }

        it("should track rate limits independently per user") {
            val userId1 = UUID.randomUUID()
            val userId2 = UUID.randomUUID()
            val aiConfig = anAiConfig(rateLimitPerMinute = 1)
            val service = AiPrioritizationService(taskRepository, aiLogRepository, aiClient, aiConfig, testScope)

            coEvery { taskRepository.findById(any(), any()) } returns null

            // first call for each user must not throw
            service.enqueueTask(UUID.randomUUID(), userId1)
            service.enqueueTask(UUID.randomUUID(), userId2)

            // second call for userId1 must throw but userId2 is independent
            shouldThrow<RateLimitExceededException> {
                service.enqueueTask(UUID.randomUUID(), userId1)
            }
        }

        it("should remove entries outside the 60-second window before checking the limit") {
            val userId = UUID.randomUUID()
            val aiConfig = anAiConfig(rateLimitPerMinute = 1)
            val service = AiPrioritizationService(taskRepository, aiLogRepository, aiClient, aiConfig, testScope)

            // Pre-populate the window with a timestamp older than the window duration
            val expired = Instant.now().minus(RATE_LIMIT_WINDOW_SECONDS + 1, ChronoUnit.SECONDS)
            rateLimitWindowsOf(service)[userId] = ArrayDeque(listOf(expired))

            coEvery { taskRepository.findById(any(), userId) } returns null

            // The expired entry must be pruned, so this call should succeed
            service.enqueueTask(UUID.randomUUID(), userId)
        }
    }
})
