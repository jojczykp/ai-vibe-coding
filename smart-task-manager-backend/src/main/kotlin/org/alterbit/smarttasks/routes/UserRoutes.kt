package org.alterbit.smarttasks.routes

import io.ktor.http.*
import io.ktor.server.request.*
import io.ktor.server.response.*
import io.ktor.server.routing.*
import org.alterbit.smarttasks.dto.UpdateUserRequest
import org.alterbit.smarttasks.dto.UserResponse
import org.alterbit.smarttasks.plugins.NotFoundException
import org.alterbit.smarttasks.plugins.userId
import org.alterbit.smarttasks.service.UserService
import org.koin.ktor.ext.inject

fun Route.userRoutes() {
    val userService by application.inject<UserService>()

    route("/users/me") {
        get {
            val user = userService.getById(call.userId())
                ?: throw NotFoundException("User not found")
            call.respond(
                UserResponse(
                    id = user.id.toString(),
                    email = user.email,
                    displayName = user.displayName,
                    isActive = user.isActive,
                    createdAt = user.createdAt.toString(),
                    updatedAt = user.updatedAt.toString(),
                )
            )
        }

        put {
            val req = call.receive<UpdateUserRequest>()
            val user = userService.update(call.userId(), req.displayName)
                ?: throw NotFoundException("User not found")
            call.respond(
                UserResponse(
                    id = user.id.toString(),
                    email = user.email,
                    displayName = user.displayName,
                    isActive = user.isActive,
                    createdAt = user.createdAt.toString(),
                    updatedAt = user.updatedAt.toString(),
                )
            )
        }

        delete {
            userService.delete(call.userId())
            call.respond(HttpStatusCode.NoContent)
        }
    }
}

