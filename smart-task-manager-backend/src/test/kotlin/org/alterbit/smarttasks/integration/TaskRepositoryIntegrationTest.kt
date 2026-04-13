package org.alterbit.smarttasks.integration

import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import org.alterbit.smarttasks.config.DatabaseConfig
import org.alterbit.smarttasks.config.DatabaseFactory
import org.alterbit.smarttasks.data.repository.ExposedTaskRepository
import org.alterbit.smarttasks.data.repository.ExposedUserRepository
import org.alterbit.smarttasks.domain.model.TaskPriority
import org.alterbit.smarttasks.domain.repository.PageRequest
import org.alterbit.smarttasks.domain.repository.TaskFilter
import org.alterbit.smarttasks.domain.repository.TaskSort

class TaskRepositoryIntegrationTest : DescribeSpec({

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

    describe("findById") {
        it("returns task when it exists") {
            val user = userRepository.create("task-test@example.com", "hash", "Test User")
            val task = taskRepository.create(user.id, null, "My Task", null, TaskPriority.MEDIUM, null)

            val found = taskRepository.findById(task.id, user.id)

            found shouldNotBe null
            found!!.title shouldBe "My Task"
        }

        it("returns null when task does not exist for user") {
            val user = userRepository.create("task-test2@example.com", "hash", "Test User 2")
            val otherUserId = java.util.UUID.randomUUID()
            val task = taskRepository.create(user.id, null, "Other Task", null, TaskPriority.LOW, null)

            val found = taskRepository.findById(task.id, otherUserId)

            found shouldBe null
        }
    }

    describe("findAll with pagination") {
        it("returns paginated results") {
            val user = userRepository.create("task-page@example.com", "hash", "Page User")
            repeat(5) { i -> taskRepository.create(user.id, null, "Task $i", null, TaskPriority.MEDIUM, null) }

            val page = taskRepository.findAll(user.id, TaskFilter(), TaskSort(), PageRequest(page = 1, limit = 3))

            page.data.size shouldBe 3
            page.total shouldBe 5L
        }
    }

    describe("updateAiScore") {
        it("updates ai_priority_score on the task") {
            val user = userRepository.create("ai-score@example.com", "hash", "AI User")
            val task = taskRepository.create(user.id, null, "AI Task", null, TaskPriority.HIGH, null)

            taskRepository.updateAiScore(task.id, 92.5)
            val updated = taskRepository.findById(task.id, user.id)

            updated!!.aiPriorityScore shouldBe 92.5
        }
    }

    describe("delete") {
        it("removes task from database") {
            val user = userRepository.create("delete-task@example.com", "hash", "Delete User")
            val task = taskRepository.create(user.id, null, "Deletable", null, TaskPriority.LOW, null)

            taskRepository.delete(task.id, user.id) shouldBe true
            taskRepository.findById(task.id, user.id) shouldBe null
        }
    }
})

