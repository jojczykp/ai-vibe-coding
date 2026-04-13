package org.alterbit.smarttasks.unit.service

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import io.mockk.*
import org.alterbit.smarttasks.domain.model.TaskPriority
import org.alterbit.smarttasks.domain.model.TaskStatus
import org.alterbit.smarttasks.domain.repository.*
import org.alterbit.smarttasks.service.TaskService
import java.time.Instant
import java.util.UUID

class TaskServiceTest : DescribeSpec({

    val taskRepository = mockk<TaskRepository>()
    val categoryRepository = mockk<CategoryRepository>()
    val service = TaskService(taskRepository, categoryRepository)

    val userId = UUID.randomUUID()
    val taskId = UUID.randomUUID()

    fun fakeTask(id: UUID = taskId) = org.alterbit.smarttasks.domain.model.Task(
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

    describe("createTask") {
        it("returns created task with TODO status") {
            coEvery { categoryRepository.findById(any(), any()) } returns null
            coEvery { taskRepository.create(any(), any(), any(), any(), any(), any()) } returns fakeTask()

            val result = service.create(userId, "Test Task", null, TaskPriority.MEDIUM, null, null)

            result.status shouldBe TaskStatus.TODO
            result.title shouldBe "Test Task"
        }

        it("throws IllegalArgumentException when title is blank") {
            shouldThrow<IllegalArgumentException> {
                service.create(userId, "  ", null, TaskPriority.MEDIUM, null, null)
            }
        }

        it("throws IllegalStateException when categoryId does not exist") {
            val catId = UUID.randomUUID()
            coEvery { categoryRepository.findById(catId, userId) } returns null

            shouldThrow<IllegalStateException> {
                service.create(userId, "Task", null, TaskPriority.MEDIUM, catId, null)
            }
        }
    }

    describe("getById") {
        it("returns task when it exists") {
            coEvery { taskRepository.findById(taskId, userId) } returns fakeTask()

            val result = service.getById(taskId, userId)

            result shouldNotBe null
            result!!.id shouldBe taskId
        }

        it("returns null when task does not exist") {
            coEvery { taskRepository.findById(taskId, userId) } returns null

            service.getById(taskId, userId) shouldBe null
        }
    }

    describe("delete") {
        it("returns true when task is deleted") {
            coEvery { taskRepository.delete(taskId, userId) } returns true

            service.delete(taskId, userId) shouldBe true
        }

        it("returns false when task does not exist") {
            coEvery { taskRepository.delete(taskId, userId) } returns false

            service.delete(taskId, userId) shouldBe false
        }
    }
})

