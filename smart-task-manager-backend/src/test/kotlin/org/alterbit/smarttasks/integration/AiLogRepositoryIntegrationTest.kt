package org.alterbit.smarttasks.integration

import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import org.alterbit.smarttasks.config.DatabaseConfig
import org.alterbit.smarttasks.config.DatabaseFactory
import org.alterbit.smarttasks.data.repository.ExposedAiLogRepository
import org.alterbit.smarttasks.data.repository.ExposedTaskRepository
import org.alterbit.smarttasks.data.repository.ExposedUserRepository
import org.alterbit.smarttasks.domain.model.AiPrioritizationLog
import org.alterbit.smarttasks.domain.model.TaskPriority
import java.time.Instant
import java.util.UUID

class AiLogRepositoryIntegrationTest : DescribeSpec({

    val container = PostgresTestContainer.container

    beforeSpec {
        DatabaseFactory.init(
            DatabaseConfig(
                url = container.jdbcUrl,
                user = container.username,
                password = container.password,
                poolMinSize = 1,
                poolMaxSize = 5,
            )
        )
    }

    val userRepository = ExposedUserRepository()
    val taskRepository = ExposedTaskRepository()
    val aiLogRepository = ExposedAiLogRepository()

    fun anAiLog(taskId: UUID, userId: UUID) = AiPrioritizationLog(
        id = UUID.randomUUID(),
        taskId = taskId,
        userId = userId,
        inputSnapshot = """{"title":"Test Task"}""",
        scoreOutput = 82.5,
        reasoning = "Looks important",
        modelVersion = "gpt-4",
        triggeredAt = Instant.now(),
    )

    // ── save ─────────────────────────────────────────────────────────────────

    describe("save") {
        it("should persist a log entry and return it unchanged") {
            val user = userRepository.create("${UUID.randomUUID()}@example.com", "hash", "Logger")
            val task = taskRepository.create(user.id, null, "Logged Task", null, TaskPriority.HIGH, null)
            val log = anAiLog(task.id, user.id)

            val saved = aiLogRepository.save(log)

            saved.id shouldBe log.id
            saved.taskId shouldBe task.id
            saved.scoreOutput shouldBe 82.5
            saved.reasoning shouldBe "Looks important"
        }
    }

    // ── findByTaskId ──────────────────────────────────────────────────────────

    describe("findByTaskId") {
        it("should return all logs for the given taskId") {
            val user = userRepository.create("${UUID.randomUUID()}@example.com", "hash", "Logger2")
            val task = taskRepository.create(user.id, null, "Multi-Log Task", null, TaskPriority.MEDIUM, null)

            aiLogRepository.save(anAiLog(task.id, user.id))
            aiLogRepository.save(anAiLog(task.id, user.id))

            val logs = aiLogRepository.findByTaskId(task.id)

            logs shouldHaveSize 2
            logs.all { it.taskId == task.id } shouldBe true
        }

        it("should return empty list for an unknown taskId") {
            val logs = aiLogRepository.findByTaskId(UUID.randomUUID())

            logs shouldBe emptyList()
        }

        it("should not return logs that belong to a different taskId") {
            val user = userRepository.create("${UUID.randomUUID()}@example.com", "hash", "Logger3")
            val taskA = taskRepository.create(user.id, null, "Task A", null, TaskPriority.LOW, null)
            val taskB = taskRepository.create(user.id, null, "Task B", null, TaskPriority.LOW, null)

            aiLogRepository.save(anAiLog(taskA.id, user.id))
            aiLogRepository.save(anAiLog(taskB.id, user.id))

            val logsForA = aiLogRepository.findByTaskId(taskA.id)

            logsForA shouldHaveSize 1
            logsForA.first().taskId shouldBe taskA.id
        }

        it("should return log entries with correct persisted field values") {
            val user = userRepository.create("${UUID.randomUUID()}@example.com", "hash", "Logger4")
            val task = taskRepository.create(user.id, null, "Field Check Task", null, TaskPriority.CRITICAL, null)
            val log = AiPrioritizationLog(
                id = UUID.randomUUID(),
                taskId = task.id,
                userId = user.id,
                inputSnapshot = """{"title":"Field Check Task"}""",
                scoreOutput = 99.0,
                reasoning = "Critical",
                modelVersion = "gpt-4-turbo",
                triggeredAt = Instant.now(),
            )

            aiLogRepository.save(log)
            val retrieved = aiLogRepository.findByTaskId(task.id)

            retrieved shouldHaveSize 1
            val found = retrieved.first()
            found.id shouldBe log.id
            found.scoreOutput shouldBe 99.0
            found.modelVersion shouldBe "gpt-4-turbo"
            found.reasoning shouldBe "Critical"
        }
    }
})
