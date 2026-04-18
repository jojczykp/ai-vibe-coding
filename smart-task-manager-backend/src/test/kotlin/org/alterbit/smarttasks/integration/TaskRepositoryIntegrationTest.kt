package org.alterbit.smarttasks.integration

import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import org.alterbit.smarttasks.config.DatabaseConfig
import org.alterbit.smarttasks.config.DatabaseFactory
import org.alterbit.smarttasks.data.repository.ExposedTaskRepository
import org.alterbit.smarttasks.data.repository.ExposedUserRepository
import org.alterbit.smarttasks.domain.model.TaskPriority
import org.alterbit.smarttasks.domain.model.TaskStatus
import org.alterbit.smarttasks.domain.repository.PageRequest
import org.alterbit.smarttasks.domain.repository.TaskFilter
import org.alterbit.smarttasks.domain.repository.TaskSort
import org.alterbit.smarttasks.domain.repository.TaskSortField
import java.time.LocalDate
import java.util.UUID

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
            val otherUserId = UUID.randomUUID()
            val task = taskRepository.create(user.id, null, "Other Task", null, TaskPriority.LOW, null)

            val found = taskRepository.findById(task.id, otherUserId)

            found shouldBe null
        }
    }

    // ── findAll with pagination ───────────────────────────────────────────────

    describe("findAll with pagination") {
        it("returns paginated results") {
            val user = userRepository.create("task-page@example.com", "hash", "Page User")
            repeat(5) { i -> taskRepository.create(user.id, null, "Task $i", null, TaskPriority.MEDIUM, null) }

            val page = taskRepository.findAll(user.id, TaskFilter(), TaskSort(), PageRequest(page = 1, limit = 3))

            page.data.size shouldBe 3
            page.total shouldBe 5L
        }
    }

    // ── create (direct subject) ───────────────────────────────────────────────

    describe("create") {
        it("should persist task and return it with a generated id and TODO status") {
            val user = userRepository.create("create-direct@example.com", "hash", "Creator")

            val task = taskRepository.create(user.id, null, "Brand New Task", "A description", TaskPriority.HIGH, null)

            task.id shouldNotBe null
            task.userId shouldBe user.id
            task.title shouldBe "Brand New Task"
            task.description shouldBe "A description"
            task.priority shouldBe TaskPriority.HIGH
            task.status shouldBe TaskStatus.TODO
            task.aiPriorityScore shouldBe null
        }
    }

    // ── update ────────────────────────────────────────────────────────────────

    describe("update") {
        it("should update task fields and return the updated task") {
            val user = userRepository.create("update-task@example.com", "hash", "Updater")
            val task = taskRepository.create(user.id, null, "Original Title", null, TaskPriority.LOW, null)

            val updated = taskRepository.update(
                task.id, user.id, null, "Updated Title", "New desc",
                TaskStatus.IN_PROGRESS, TaskPriority.HIGH, null,
            )

            updated shouldNotBe null
            updated!!.title shouldBe "Updated Title"
            updated.description shouldBe "New desc"
            updated.status shouldBe TaskStatus.IN_PROGRESS
            updated.priority shouldBe TaskPriority.HIGH
        }

        it("should return null when userId does not match") {
            val owner = userRepository.create("update-owner@example.com", "hash", "Owner")
            val task = taskRepository.create(owner.id, null, "Owner Task", null, TaskPriority.MEDIUM, null)

            val result = taskRepository.update(
                task.id, UUID.randomUUID(), null, "Hacked Title", null, null, null, null,
            )

            result shouldBe null
            taskRepository.findById(task.id, owner.id)!!.title shouldBe "Owner Task"
        }
    }

    // ── delete ────────────────────────────────────────────────────────────────

    describe("delete") {
        it("removes task from database") {
            val user = userRepository.create("delete-task@example.com", "hash", "Delete User")
            val task = taskRepository.create(user.id, null, "Deletable", null, TaskPriority.LOW, null)

            taskRepository.delete(task.id, user.id) shouldBe true
            taskRepository.findById(task.id, user.id) shouldBe null
        }

        it("should return false when userId does not match") {
            val owner = userRepository.create("del-owner@example.com", "hash", "Del Owner")
            val task = taskRepository.create(owner.id, null, "Protected Task", null, TaskPriority.MEDIUM, null)

            taskRepository.delete(task.id, UUID.randomUUID()) shouldBe false
            taskRepository.findById(task.id, owner.id) shouldNotBe null
        }
    }

    // ── findAll with filters ──────────────────────────────────────────────────

    describe("findAll with filters") {
        it("should return only tasks matching the status filter") {
            val user = userRepository.create("filter-status@example.com", "hash", "Filter User")
            taskRepository.create(user.id, null, "Todo Task", null, TaskPriority.MEDIUM, null)
            val inProgress = taskRepository.create(user.id, null, "In Progress Task", null, TaskPriority.MEDIUM, null)
            taskRepository.update(inProgress.id, user.id, null, null, null, TaskStatus.IN_PROGRESS, null, null)

            val page = taskRepository.findAll(
                user.id,
                TaskFilter(status = TaskStatus.IN_PROGRESS),
                TaskSort(),
                PageRequest(page = 1, limit = 20),
            )

            page.data.all { it.status == TaskStatus.IN_PROGRESS } shouldBe true
            page.data.size shouldBe 1
        }

        it("should return only tasks with a due date on or before dueBefore") {
            val user = userRepository.create("filter-due@example.com", "hash", "Due User")
            val cutoff = LocalDate.now()
            taskRepository.create(user.id, null, "Past Task", null, TaskPriority.LOW, cutoff.minusDays(1))
            taskRepository.create(user.id, null, "Today Task", null, TaskPriority.LOW, cutoff)
            taskRepository.create(user.id, null, "Future Task", null, TaskPriority.LOW, cutoff.plusDays(1))

            val page = taskRepository.findAll(
                user.id,
                TaskFilter(dueBefore = cutoff),
                TaskSort(),
                PageRequest(page = 1, limit = 20),
            )

            page.data.all { it.dueDate != null && !it.dueDate!!.isAfter(cutoff) } shouldBe true
            page.data.size shouldBe 2
        }

        it("should return only tasks with a due date on or after dueAfter") {
            val user = userRepository.create("filter-after@example.com", "hash", "After User")
            val cutoff = LocalDate.now()
            taskRepository.create(user.id, null, "Past Task", null, TaskPriority.LOW, cutoff.minusDays(1))
            taskRepository.create(user.id, null, "Today Task", null, TaskPriority.LOW, cutoff)
            taskRepository.create(user.id, null, "Future Task", null, TaskPriority.LOW, cutoff.plusDays(1))

            val page = taskRepository.findAll(
                user.id,
                TaskFilter(dueAfter = cutoff),
                TaskSort(),
                PageRequest(page = 1, limit = 20),
            )

            page.data.all { it.dueDate != null && !it.dueDate!!.isBefore(cutoff) } shouldBe true
            page.data.size shouldBe 2
        }

        it("should return only tasks that have an AI score when hasAiScore = true") {
            val user = userRepository.create("filter-ai@example.com", "hash", "AI Filter User")
            val scored = taskRepository.create(user.id, null, "Scored Task", null, TaskPriority.HIGH, null)
            taskRepository.create(user.id, null, "Unscored Task", null, TaskPriority.HIGH, null)
            taskRepository.updateAiScore(scored.id, user.id, 88.0)

            val page = taskRepository.findAll(
                user.id,
                TaskFilter(hasAiScore = true),
                TaskSort(),
                PageRequest(page = 1, limit = 20),
            )

            page.data.all { it.aiPriorityScore != null } shouldBe true
            page.data.size shouldBe 1
        }

        it("should sort tasks by dueDate ascending") {
            val user = userRepository.create("sort-due@example.com", "hash", "Sort User")
            val today = LocalDate.now()
            taskRepository.create(user.id, null, "Later", null, TaskPriority.LOW, today.plusDays(2))
            taskRepository.create(user.id, null, "Earlier", null, TaskPriority.LOW, today.plusDays(1))

            val page = taskRepository.findAll(
                user.id,
                TaskFilter(),
                TaskSort(field = TaskSortField.DUE_DATE, ascending = true),
                PageRequest(page = 1, limit = 20),
            )

            val dueDates = page.data.mapNotNull { it.dueDate }
            for (i in 0 until dueDates.size - 1) {
                dueDates[i].isAfter(dueDates[i + 1]) shouldBe false
            }
        }
    }

    // ── findAllNonArchived ────────────────────────────────────────────────────

    describe("findAllNonArchived") {
        it("should exclude tasks with ARCHIVED status") {
            val user = userRepository.create("non-archived@example.com", "hash", "Arch User")
            val active = taskRepository.create(user.id, null, "Active Task", null, TaskPriority.MEDIUM, null)
            val archived = taskRepository.create(user.id, null, "Archived Task", null, TaskPriority.MEDIUM, null)
            taskRepository.update(archived.id, user.id, null, null, null, TaskStatus.ARCHIVED, null, null)

            val tasks = taskRepository.findAllNonArchived(user.id)

            tasks.none { it.status == TaskStatus.ARCHIVED } shouldBe true
            tasks.any { it.id == active.id } shouldBe true
            tasks.none { it.id == archived.id } shouldBe true
        }
    }

    // ── updateAiScore ─────────────────────────────────────────────────────────

    describe("updateAiScore") {
        it("updates ai_priority_score on the task") {
            val user = userRepository.create("ai-score@example.com", "hash", "AI User")
            val task = taskRepository.create(user.id, null, "AI Task", null, TaskPriority.HIGH, null)

            taskRepository.updateAiScore(task.id, user.id, 92.5)
            val updated = taskRepository.findById(task.id, user.id)

            updated!!.aiPriorityScore shouldBe 92.5
        }

        it("should return false when userId does not match (security isolation)") {
            val owner = userRepository.create("ai-owner@example.com", "hash", "AI Owner")
            val task = taskRepository.create(owner.id, null, "Owner AI Task", null, TaskPriority.MEDIUM, null)

            val result = taskRepository.updateAiScore(task.id, UUID.randomUUID(), 99.0)

            result shouldBe false
            taskRepository.findById(task.id, owner.id)!!.aiPriorityScore shouldBe null
        }
    }
})

