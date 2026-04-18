package org.alterbit.smarttasks.routes

import io.ktor.http.*
import io.ktor.server.request.*
import io.ktor.server.response.*
import io.ktor.server.routing.*
import org.alterbit.smarttasks.domain.exception.TaskNotFoundException
import org.alterbit.smarttasks.domain.model.Task
import org.alterbit.smarttasks.domain.model.TaskPriority
import org.alterbit.smarttasks.domain.model.TaskStatus
import org.alterbit.smarttasks.domain.repository.*
import org.alterbit.smarttasks.dto.*
import org.alterbit.smarttasks.plugins.userId
import org.alterbit.smarttasks.service.AiPrioritizationService
import org.alterbit.smarttasks.service.TaskService
import org.alterbit.smarttasks.util.DEFAULT_PAGE_LIMIT
import org.alterbit.smarttasks.util.MAX_PAGE_LIMIT
import org.alterbit.smarttasks.util.MIN_PAGE
import org.koin.ktor.ext.inject
import java.time.LocalDate
import java.util.UUID

fun Route.taskRoutes() {
    val taskService by application.inject<TaskService>()
    val aiService by application.inject<AiPrioritizationService>()

    route("/tasks") {

        // POST /tasks/prioritize-all — must come before /{id} to avoid routing conflict
        post("/prioritize-all") {
            val userId = call.userId()
            val tasks = taskService.findAllNonArchived(userId)
            val count = aiService.enqueueAll(tasks, userId)
            call.respond(HttpStatusCode.Accepted, PrioritizeAllResponse("Prioritization queued for $count tasks", count))
        }

        get {
            val userId = call.userId()
            val filter = TaskFilter(
                status = call.parameters["status"]?.let { TaskStatus.valueOf(it) },
                categoryId = call.parameters["categoryId"]?.let { UUID.fromString(it) },
                dueBefore = call.parameters["dueBefore"]?.let { LocalDate.parse(it) },
                dueAfter = call.parameters["dueAfter"]?.let { LocalDate.parse(it) },
                hasAiScore = call.parameters["hasAiScore"]?.toBoolean(),
            )
            val sort = TaskSort(
                field = call.parameters["sortBy"]
                    ?.let { TaskSortField.valueOf(it.uppercase()) } ?: TaskSortField.CREATED_AT,
                ascending = call.parameters["order"]?.lowercase() == "asc",
            )
            val page = call.parameters["page"]?.toIntOrNull()?.coerceAtLeast(MIN_PAGE) ?: MIN_PAGE
            val limit = call.parameters["limit"]?.toIntOrNull()?.coerceIn(1, MAX_PAGE_LIMIT) ?: DEFAULT_PAGE_LIMIT

            val result = taskService.list(userId, filter, sort, PageRequest(page, limit))
            call.respond(
                TaskListResponse(
                    data = result.data.map { it.toResponse() },
                    page = result.page,
                    limit = result.limit,
                    total = result.total,
                )
            )
        }

        post {
            val req = call.receive<CreateTaskRequest>()
            val task = taskService.create(
                userId = call.userId(),
                title = req.title,
                description = req.description,
                priority = TaskPriority.valueOf(req.priority),
                categoryId = req.categoryId?.let { UUID.fromString(it) },
                dueDate = req.dueDate?.let { LocalDate.parse(it) },
            )
            call.respond(HttpStatusCode.Created, task.toResponse())
        }

        route("/{id}") {
            get {
                val id = UUID.fromString(call.parameters["id"])
                val task = taskService.getById(id, call.userId()) ?: throw TaskNotFoundException()
                call.respond(task.toResponse())
            }

            put {
                val id = UUID.fromString(call.parameters["id"])
                val req = call.receive<UpdateTaskRequest>()
                val task = taskService.update(
                    id = id,
                    userId = call.userId(),
                    title = req.title,
                    description = req.description,
                    status = req.status?.let { TaskStatus.valueOf(it) },
                    priority = req.priority?.let { TaskPriority.valueOf(it) },
                    categoryId = req.categoryId?.let { UUID.fromString(it) },
                    dueDate = req.dueDate?.let { LocalDate.parse(it) },
                ) ?: throw TaskNotFoundException()
                call.respond(task.toResponse())
            }

            delete {
                val id = UUID.fromString(call.parameters["id"])
                val deleted = taskService.delete(id, call.userId())
                if (!deleted) throw TaskNotFoundException()
                call.respond(HttpStatusCode.NoContent)
            }

            post("/prioritize") {
                val id = UUID.fromString(call.parameters["id"])
                val userId = call.userId()
                taskService.getById(id, userId) ?: throw TaskNotFoundException()
                aiService.enqueueTask(id, userId)
                call.respond(
                    HttpStatusCode.Accepted,
                    PrioritizeResponse("Prioritization queued for task '$id'", id.toString()),
                )
            }
        }
    }
}

private fun Task.toResponse() = TaskResponse(
    id = id.toString(),
    title = title,
    description = description,
    status = status.name,
    priority = priority.name,
    aiPriorityScore = aiPriorityScore,
    categoryId = categoryId?.toString(),
    dueDate = dueDate?.toString(),
    createdAt = createdAt.toString(),
    updatedAt = updatedAt.toString(),
)

