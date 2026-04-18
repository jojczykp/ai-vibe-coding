package org.alterbit.smarttasks.routes

import io.ktor.http.*
import io.ktor.server.request.*
import io.ktor.server.response.*
import io.ktor.server.routing.*
import org.alterbit.smarttasks.domain.exception.CategoryNotFoundException
import org.alterbit.smarttasks.dto.*
import org.alterbit.smarttasks.plugins.userId
import org.alterbit.smarttasks.service.CategoryService
import org.koin.ktor.ext.inject
import java.util.UUID

fun Route.categoryRoutes() {
    val categoryService by application.inject<CategoryService>()

    route("/categories") {
        get {
            val categories = categoryService.listByUser(call.userId())
            call.respond(
                CategoryListResponse(
                    data = categories.map { it.toResponse() },
                    total = categories.size.toLong(),
                )
            )
        }

        post {
            val req = call.receive<CreateCategoryRequest>()
            val category = categoryService.create(call.userId(), req.name, req.colorHex)
            call.respond(HttpStatusCode.Created, category.toResponse())
        }

        route("/{id}") {
            get {
                val id = UUID.fromString(call.parameters["id"])
                val category = categoryService.getById(id, call.userId())
                    ?: throw CategoryNotFoundException()
                call.respond(category.toResponse())
            }

            put {
                val id = UUID.fromString(call.parameters["id"])
                val req = call.receive<UpdateCategoryRequest>()
                val category = categoryService.update(id, call.userId(), req.name, req.colorHex)
                    ?: throw CategoryNotFoundException()
                call.respond(category.toResponse())
            }

            delete {
                val id = UUID.fromString(call.parameters["id"])
                val deleted = categoryService.delete(id, call.userId())
                if (!deleted) throw CategoryNotFoundException()
                call.respond(HttpStatusCode.NoContent)
            }
        }
    }
}

private fun org.alterbit.smarttasks.domain.model.TaskCategory.toResponse() = CategoryResponse(
    id = id.toString(),
    name = name,
    colorHex = colorHex,
    createdAt = createdAt.toString(),
)

